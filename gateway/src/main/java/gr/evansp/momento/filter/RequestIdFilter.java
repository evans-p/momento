package gr.evansp.momento.filter;

import static gr.evansp.momento.constant.GatewayHeaders.REQUEST_ID;

import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Gives every request an {@code X-Request-Id} (Architecture.md §8): the client's own, when it is a
 * reasonable value, or a new UUID. It is forwarded to the service and returned to the client, also
 * on errors the gateway answers itself. Distributed tracing ({@code traceparent}) is handled
 * separately by Micrometer Tracing.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestIdFilter implements WebFilter {

  /** Accepted client values: short, and safe to log and to put in a header. */
  private static final Pattern VALID_REQUEST_ID = Pattern.compile("^[A-Za-z0-9._-]{1,128}$");

  @Override
  public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
    String requestId = exchange.getRequest().getHeaders().getFirst(REQUEST_ID);
    if (requestId == null || !VALID_REQUEST_ID.matcher(requestId).matches()) {
      requestId = UUID.randomUUID().toString();
    }
    String id = requestId;
    exchange.getResponse().getHeaders().set(REQUEST_ID, id);
    return chain.filter(
        exchange
            .mutate()
            .request(request -> request.headers(headers -> headers.set(REQUEST_ID, id)))
            .build());
  }
}
