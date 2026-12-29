package gr.evansp.momento;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.EntityExchangeResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Routing, request limits, correlation ids and CORS (Architecture.md §8). */
class TestEdge extends AbstractIntegrationTest {

  private static final JsonMapper MAPPER = JsonMapper.builder().build();

  private static final String POST_ID = UUID.randomUUID().toString();

  // ---- Routing ------------------------------------------------------------------------------

  @ParameterizedTest
  @ValueSource(
      strings = {
        "/users/v1/00000000-0000-0000-0000-000000000001",
        "/posts/v1/00000000-0000-0000-0000-000000000001",
        "/cdn/v1/assets/file.png"
      })
  void routes_forwardPathUnchanged(String path) {
    JsonNode echo = echo(client.get().uri(path).exchange());

    assertEquals(path, echo.path("path").asString());
    assertEquals("GET", echo.path("method").asString());
  }

  @Test
  void internalEndpoints_areNotRouted() {
    client
        .get()
        .uri("/internal/v1/users/resolve?issuer=x&subject=y")
        .headers(h -> h.setBearerAuth(tokenWithUserId()))
        .exchange()
        .expectStatus()
        .isNotFound();
    assertEquals(0, STUB.lookupCount());
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "/users/../internal/v1/users/resolve",
        "/users/%2e%2e/internal/v1/users/resolve",
        "/users/v1/%2F..%2Finternal",
        "/users/v1;x=y/1"
      })
  void pathTricks_areRejectedBeforeRouting(String path) {
    int status =
        client
            .get()
            .uri(java.net.URI.create("http://localhost:" + port + path))
            .headers(h -> h.setBearerAuth(tokenWithUserId()))
            .exchange()
            .returnResult(String.class)
            .getStatus()
            .value();

    assertTrue(status == 400 || status == 404, "status was " + status);
    assertEquals(0, STUB.lookupCount());
  }

  @Test
  void actuator_isNotServedOnTheApplicationPort() {
    client.get().uri("/actuator/health").exchange().expectStatus().isNotFound();
  }

  @Test
  void unknownPath_needsAuthentication() {
    client.get().uri("/somewhere-else").exchange().expectStatus().isUnauthorized();
  }

  // ---- Request size -------------------------------------------------------------------------

  @Test
  void write_bodyOverLimit_413() {
    client
        .post()
        .uri("/posts/v1/" + POST_ID + "/comments")
        .headers(h -> h.setBearerAuth(KEYCLOAK.token("subject")))
        .contentType(MediaType.APPLICATION_JSON)
        .bodyValue(new byte[1024 * 1024 + 1])
        .exchange()
        .expectStatus()
        .isEqualTo(HttpStatus.CONTENT_TOO_LARGE);
  }

  @Test
  void write_bodyUnderLimit_forwarded() {
    JsonNode echo =
        echo(
            client
                .post()
                .uri("/posts/v1/" + POST_ID + "/comments")
                .headers(h -> h.setBearerAuth(KEYCLOAK.token("subject")))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(new byte[1024])
                .exchange());

    assertEquals(1024, echo.path("bodySize").asLong());
  }

  @Test
  void upload_allowsLargerBodies() {
    JsonNode echo =
        echo(
            client
                .post()
                .uri("/posts/v1/upload")
                .headers(h -> h.setBearerAuth(KEYCLOAK.token("subject")))
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .bodyValue(new byte[2 * 1024 * 1024])
                .exchange());

    assertEquals(2 * 1024 * 1024, echo.path("bodySize").asLong());
  }

  @Test
  void upload_bodyOverLimit_413() {
    client
        .post()
        .uri("/cdn/v1/assets/upload")
        .headers(h -> h.setBearerAuth(KEYCLOAK.token("subject")))
        .contentType(MediaType.APPLICATION_OCTET_STREAM)
        .bodyValue(new byte[5 * 1024 * 1024 + 1])
        .exchange()
        .expectStatus()
        .isEqualTo(HttpStatus.CONTENT_TOO_LARGE);
  }

  // ---- Rate limiting ------------------------------------------------------------------------

  @Test
  void uploads_areRateLimitedPerUser() {
    String token = KEYCLOAK.token("busy-user");
    int limited = 0;
    for (int i = 0; i < 12; i++) {
      HttpStatus status =
          HttpStatus.valueOf(
              client
                  .post()
                  .uri("/cdn/v1/assets/upload")
                  .headers(h -> h.setBearerAuth(token))
                  .exchange()
                  .returnResult(String.class)
                  .getStatus()
                  .value());
      if (status == HttpStatus.TOO_MANY_REQUESTS) {
        limited++;
      }
    }
    assertTrue(limited > 0, "expected some uploads to be rate limited");

    // Another user has their own bucket.
    client
        .post()
        .uri("/cdn/v1/assets/upload")
        .headers(h -> h.setBearerAuth(KEYCLOAK.token("other-user")))
        .exchange()
        .expectStatus()
        .isOk();
  }

  @Test
  void responses_carryRateLimitHeaders() {
    client
        .get()
        .uri("/posts/v1/" + POST_ID)
        .exchange()
        .expectStatus()
        .isOk()
        .expectHeader()
        .exists("X-RateLimit-Remaining");
  }

  // ---- Request id ---------------------------------------------------------------------------

  @Test
  void requestId_generatedWhenAbsent_andForwarded() {
    EntityExchangeResult<String> result =
        client
            .get()
            .uri("/posts/v1/" + POST_ID)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult();

    String requestId = result.getResponseHeaders().getFirst("X-Request-Id");
    assertNotNull(requestId);
    UUID.fromString(requestId);
    assertEquals(
        requestId,
        MAPPER.readTree(result.getResponseBody()).path("headers").path("x-request-id").asString());
  }

  @Test
  void requestId_keptWhenValid() {
    client
        .get()
        .uri("/posts/v1/" + POST_ID)
        .header("X-Request-Id", "client-id-123")
        .exchange()
        .expectHeader()
        .valueEquals("X-Request-Id", "client-id-123");
  }

  @Test
  void requestId_replacedWhenInvalid() {
    String invalid = "x".repeat(200);
    String requestId =
        client
            .get()
            .uri("/posts/v1/" + POST_ID)
            .header("X-Request-Id", invalid)
            .exchange()
            .returnResult(String.class)
            .getResponseHeaders()
            .getFirst("X-Request-Id");

    assertNotEquals(invalid, requestId);
  }

  @Test
  void requestId_presentOnGatewayErrors() {
    client
        .post()
        .uri("/posts/v1/" + POST_ID + "/like")
        .exchange()
        .expectStatus()
        .isUnauthorized()
        .expectHeader()
        .exists("X-Request-Id");
  }

  // ---- CORS ---------------------------------------------------------------------------------

  @Test
  void cors_preflightFromAllowedOrigin() {
    client
        .options()
        .uri("/posts/v1/" + POST_ID + "/like")
        .header(HttpHeaders.ORIGIN, "https://app.test")
        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, HttpMethod.POST.name())
        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, HttpHeaders.AUTHORIZATION)
        .exchange()
        .expectStatus()
        .isOk()
        .expectHeader()
        .valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "https://app.test");
  }

  @Test
  void cors_preflightFromOtherOrigin_rejected() {
    client
        .options()
        .uri("/posts/v1/" + POST_ID + "/like")
        .header(HttpHeaders.ORIGIN, "https://evil.test")
        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, HttpMethod.POST.name())
        .exchange()
        .expectStatus()
        .isForbidden();
  }

  /** A token whose user id needs no lookup, so lookups only count requests reaching /internal. */
  private static String tokenWithUserId() {
    return KEYCLOAK.token("subject", c -> c.claim("momento_user_id", UUID.randomUUID().toString()));
  }

  private static JsonNode echo(
      org.springframework.test.web.reactive.server.WebTestClient.ResponseSpec response) {
    String body =
        response.expectStatus().isOk().expectBody(String.class).returnResult().getResponseBody();
    return MAPPER.readTree(body);
  }
}
