package gr.evansp.momento;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import tools.jackson.databind.json.JsonMapper;

/**
 * Stands in for everything behind the gateway, on one local port:
 *
 * <ul>
 *   <li>{@code /jwks/{name}}: the signing keys of the test issuers.
 *   <li>{@code /internal/v1/users/resolve}: user-management's identity lookup, answering from
 *       {@link #registerUser}.
 *   <li>Anything else: an echo backend that returns the method, path, headers and body size it
 *       received, so tests can see exactly what the gateway forwarded.
 * </ul>
 */
public final class StubServer {

  private static final JsonMapper MAPPER = JsonMapper.builder().build();

  private final HttpServer server;
  private final Map<String, String> jwks = new ConcurrentHashMap<>();
  private final Map<String, UUID> users = new ConcurrentHashMap<>();
  private final AtomicInteger lookups = new AtomicInteger();
  private volatile int lookupStatus = 200;

  public StubServer() {
    try {
      server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
    server.createContext("/jwks/", this::jwks);
    server.createContext("/internal/v1/users/resolve", this::resolve);
    server.createContext("/", this::echo);
    server.start();
  }

  public String baseUrl() {
    return "http://localhost:" + server.getAddress().getPort();
  }

  public void publishJwks(String name, String jwkSetJson) {
    jwks.put(name, jwkSetJson);
  }

  public void registerUser(String issuer, String subject, UUID userId) {
    users.put(issuer + "|" + subject, userId);
  }

  /** Makes the lookup endpoint answer with this status (200 restores normal behaviour). */
  public void setLookupStatus(int status) {
    this.lookupStatus = status;
  }

  public int lookupCount() {
    return lookups.get();
  }

  public void reset() {
    users.clear();
    lookups.set(0);
    lookupStatus = 200;
  }

  private void jwks(HttpExchange exchange) throws IOException {
    String name = exchange.getRequestURI().getPath().substring("/jwks/".length());
    String body = jwks.get(name);
    if (body == null) {
      respond(exchange, 404, "{}");
    } else {
      respond(exchange, 200, body);
    }
  }

  private void resolve(HttpExchange exchange) throws IOException {
    lookups.incrementAndGet();
    if (lookupStatus != 200) {
      respond(exchange, lookupStatus, "{}");
      return;
    }
    Map<String, String> query = query(exchange.getRequestURI().getRawQuery());
    UUID userId = users.get(query.get("issuer") + "|" + query.get("subject"));
    if (userId == null) {
      respond(exchange, 404, "{\"messages\":{\"user.not.found\":\"not found\"}}");
    } else {
      respond(exchange, 200, MAPPER.writeValueAsString(Map.of("id", userId.toString())));
    }
  }

  private void echo(HttpExchange exchange) throws IOException {
    long bodySize;
    try (InputStream body = exchange.getRequestBody()) {
      bodySize = body.transferTo(OutputStream.nullOutputStream());
    }
    Map<String, String> headers = new HashMap<>();
    exchange
        .getRequestHeaders()
        .forEach((name, values) -> headers.put(name.toLowerCase(), String.join(",", values)));
    Map<String, Object> echo =
        Map.of(
            "method",
            exchange.getRequestMethod(),
            "path",
            exchange.getRequestURI().getRawPath(),
            "headers",
            headers,
            "bodySize",
            bodySize);
    respond(exchange, 200, MAPPER.writeValueAsString(echo));
  }

  private static Map<String, String> query(String rawQuery) {
    Map<String, String> result = new HashMap<>();
    if (rawQuery == null) {
      return result;
    }
    for (String pair : rawQuery.split("&")) {
      int eq = pair.indexOf('=');
      if (eq > 0) {
        result.put(
            URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8),
            URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8));
      }
    }
    return result;
  }

  private static void respond(HttpExchange exchange, int status, String body) throws IOException {
    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().set("Content-Type", "application/json");
    exchange.sendResponseHeaders(status, bytes.length);
    try (OutputStream out = exchange.getResponseBody()) {
      out.write(bytes);
    }
  }
}
