package gr.evansp.momento;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The identity headers the services receive (Architecture.md §6.1). */
class TestIdentityPropagation extends AbstractIntegrationTest {

  private static final JsonMapper MAPPER = JsonMapper.builder().build();

  private static final String POST_ID = UUID.randomUUID().toString();

  private static final Map<String, String> SPOOFED =
      Map.of(
          "X-User-Id", "11111111-1111-1111-1111-111111111111",
          "X-User-Sub", "spoofed-subject",
          "X-User-Issuer", "https://spoofed.test");

  @Test
  void anonymousRequest_spoofedIdentityHeadersAreRemoved() {
    JsonNode headers = forwardedHeaders(null, SPOOFED, "/posts/v1/" + POST_ID);

    assertFalse(headers.has("x-user-id"));
    assertFalse(headers.has("x-user-sub"));
    assertFalse(headers.has("x-user-issuer"));
  }

  @Test
  void trustedIssuer_userIdTakenFromClaim_withoutLookup() {
    UUID userId = UUID.randomUUID();
    String token = KEYCLOAK.token("kc-subject", c -> c.claim("momento_user_id", userId.toString()));

    JsonNode headers = forwardedHeaders(token, SPOOFED, "/posts/v1/" + POST_ID + "/like");

    assertEquals(userId.toString(), headers.path("x-user-id").asString());
    assertEquals("kc-subject", headers.path("x-user-sub").asString());
    assertEquals(KEYCLOAK.issuerUri(), headers.path("x-user-issuer").asString());
    assertEquals("Bearer " + token, headers.path("authorization").asString());
    assertEquals(0, STUB.lookupCount());
  }

  @Test
  void trustedIssuer_withoutClaim_fallsBackToLookup() {
    UUID userId = UUID.randomUUID();
    STUB.registerUser(KEYCLOAK.issuerUri(), "kc-subject", userId);

    JsonNode headers = forwardedHeaders(KEYCLOAK.token("kc-subject"), Map.of(), likePath());

    assertEquals(userId.toString(), headers.path("x-user-id").asString());
    assertEquals(1, STUB.lookupCount());
  }

  @Test
  void trustedIssuer_malformedClaim_fallsBackToLookup() {
    UUID userId = UUID.randomUUID();
    STUB.registerUser(KEYCLOAK.issuerUri(), "kc-subject", userId);
    String token = KEYCLOAK.token("kc-subject", c -> c.claim("momento_user_id", "not-a-uuid"));

    JsonNode headers = forwardedHeaders(token, Map.of(), likePath());

    assertEquals(userId.toString(), headers.path("x-user-id").asString());
  }

  @Test
  void publicIssuer_userIdClaimIsIgnored() {
    UUID registered = UUID.randomUUID();
    STUB.registerUser(GOOGLE.issuerUri(), "g-subject", registered);
    String token =
        GOOGLE.token("g-subject", c -> c.claim("momento_user_id", UUID.randomUUID().toString()));

    JsonNode headers = forwardedHeaders(token, Map.of(), likePath());

    assertEquals(registered.toString(), headers.path("x-user-id").asString());
    assertEquals(GOOGLE.issuerUri(), headers.path("x-user-issuer").asString());
  }

  @Test
  void lookup_isCachedInRedis() {
    UUID userId = UUID.randomUUID();
    STUB.registerUser(GOOGLE.issuerUri(), "g-subject", userId);
    String token = GOOGLE.token("g-subject");

    forwardedHeaders(token, Map.of(), likePath());
    JsonNode second = forwardedHeaders(token, Map.of(), likePath());

    assertEquals(userId.toString(), second.path("x-user-id").asString());
    assertEquals(1, STUB.lookupCount());
  }

  @Test
  void sameSubject_differentIssuers_areDifferentUsers() {
    UUID keycloakUser = UUID.randomUUID();
    UUID googleUser = UUID.randomUUID();
    STUB.registerUser(KEYCLOAK.issuerUri(), "shared-subject", keycloakUser);
    STUB.registerUser(GOOGLE.issuerUri(), "shared-subject", googleUser);

    JsonNode fromKeycloak =
        forwardedHeaders(KEYCLOAK.token("shared-subject"), Map.of(), likePath());
    JsonNode fromGoogle = forwardedHeaders(GOOGLE.token("shared-subject"), Map.of(), likePath());

    assertEquals(keycloakUser.toString(), fromKeycloak.path("x-user-id").asString());
    assertEquals(googleUser.toString(), fromGoogle.path("x-user-id").asString());
  }

  @Test
  void unregisteredUser_forwardedWithoutUserId_andNotCached() {
    JsonNode headers =
        forwardedHeaders(GOOGLE.token("new-user"), SPOOFED, "/users/v1/register", true);

    assertFalse(headers.has("x-user-id"), "a spoofed id must not survive either");
    assertEquals("new-user", headers.path("x-user-sub").asString());

    // Registers, then calls again: the id appears without waiting for a cache entry to expire.
    UUID userId = UUID.randomUUID();
    STUB.registerUser(GOOGLE.issuerUri(), "new-user", userId);
    JsonNode after = forwardedHeaders(GOOGLE.token("new-user"), Map.of(), likePath());
    assertEquals(userId.toString(), after.path("x-user-id").asString());
  }

  @Test
  void userManagementFailing_requestStillForwarded_withoutUserId() {
    STUB.setLookupStatus(500);

    JsonNode headers = forwardedHeaders(GOOGLE.token("g-subject"), SPOOFED, likePath());

    assertFalse(headers.has("x-user-id"));
    assertEquals("g-subject", headers.path("x-user-sub").asString());
  }

  @Test
  void publicEndpoint_withValidToken_carriesIdentity() {
    UUID userId = UUID.randomUUID();
    String token = KEYCLOAK.token("kc-subject", c -> c.claim("momento_user_id", userId.toString()));

    JsonNode headers = forwardedHeaders(token, Map.of(), "/posts/v1/" + POST_ID);

    assertEquals(userId.toString(), headers.path("x-user-id").asString());
  }

  private static String likePath() {
    return "/posts/v1/" + POST_ID + "/like";
  }

  private JsonNode forwardedHeaders(String token, Map<String, String> extra, String path) {
    return forwardedHeaders(token, extra, path, !path.equals("/posts/v1/" + POST_ID));
  }

  /** Sends the request through the gateway and returns the headers the echo backend received. */
  private JsonNode forwardedHeaders(
      String token, Map<String, String> extra, String path, boolean post) {
    var spec = post ? client.post().uri(path) : client.get().uri(path);
    String body =
        spec.headers(
                h -> {
                  extra.forEach(h::set);
                  if (token != null) {
                    h.set(HttpHeaders.AUTHORIZATION, "Bearer " + token);
                  }
                })
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult()
            .getResponseBody();
    return MAPPER.readTree(body).path("headers");
  }
}
