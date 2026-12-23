package gr.evansp.momento;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.nimbusds.jwt.JWTClaimsSet;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;

/** Token validation and the public/protected split of the routes. */
class TestAuthentication extends AbstractIntegrationTest {

  private static final String POST_ID = UUID.randomUUID().toString();

  @Test
  void protectedRoute_noToken_401InServiceErrorFormat() {
    client
        .post()
        .uri("/posts/v1/" + POST_ID + "/like")
        .exchange()
        .expectStatus()
        .isUnauthorized()
        .expectHeader()
        .valueEquals(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
        .expectBody()
        .jsonPath("$.messages.unauthorized")
        .isEqualTo("Authentication is required, or the token is invalid or expired.");
  }

  @Test
  void protectedRoute_noToken_localizedInGreek() {
    client
        .post()
        .uri("/posts/v1/" + POST_ID + "/like")
        .header(HttpHeaders.ACCEPT_LANGUAGE, "el")
        .exchange()
        .expectStatus()
        .isUnauthorized()
        .expectBody()
        .jsonPath("$.messages.unauthorized")
        .isEqualTo("Απαιτείται ταυτοποίηση, ή το διακριτικό είναι άκυρο ή έχει λήξει.");
  }

  @Test
  void protectedRoute_unsupportedLanguage_fallsBackToEnglish() {
    client
        .post()
        .uri("/posts/v1/" + POST_ID + "/like")
        .header(HttpHeaders.ACCEPT_LANGUAGE, "fr")
        .exchange()
        .expectStatus()
        .isUnauthorized()
        .expectBody()
        .jsonPath("$.messages.unauthorized")
        .isEqualTo("Authentication is required, or the token is invalid or expired.");
  }

  @Test
  void validToken_fromEachTrustedIssuer_isAccepted() {
    for (TestIssuer issuer : new TestIssuer[] {KEYCLOAK, GOOGLE}) {
      client
          .post()
          .uri("/posts/v1/" + POST_ID + "/like")
          .headers(h -> h.setBearerAuth(issuer.token("subject")))
          .exchange()
          .expectStatus()
          .isOk();
    }
  }

  @Test
  void tokenSignedWithAnotherKey_isRejected() {
    // Claims Keycloak's issuer, but is signed by a different key.
    TestIssuer forger = new TestIssuer(KEYCLOAK.issuerUri(), KEYCLOAK.audience());

    assertUnauthorized(forger.token("subject"));
  }

  @Test
  void tokenFromUnknownIssuer_isRejected() {
    TestIssuer unknown = new TestIssuer("https://unknown.test", KEYCLOAK.audience());

    assertUnauthorized(unknown.token("subject"));
  }

  @Test
  void expiredToken_isRejected() {
    Instant past = Instant.now().minusSeconds(600);

    assertUnauthorized(
        KEYCLOAK.token(
            "subject",
            claims ->
                claims
                    .issueTime(Date.from(past.minusSeconds(300)))
                    .expirationTime(Date.from(past))));
  }

  @Test
  void tokenForAnotherAudience_isRejected() {
    assertUnauthorized(KEYCLOAK.token("subject", claims -> claims.audience("someone-else")));
  }

  @Test
  void tokenOfOneIssuerWithTheAudienceOfAnother_isRejected() {
    assertUnauthorized(KEYCLOAK.token("subject", claims -> claims.audience(GOOGLE.audience())));
  }

  @Test
  void tokenWithoutSubject_isRejected() {
    UnaryOperator<JWTClaimsSet.Builder> noSubject = claims -> claims.subject(null);

    assertUnauthorized(KEYCLOAK.token("subject", noSubject));
  }

  @ParameterizedTest
  @ValueSource(strings = {"not-a-jwt", "a.b.c", ""})
  void malformedToken_isRejected(String token) {
    client
        .post()
        .uri("/posts/v1/" + POST_ID + "/like")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
        .exchange()
        .expectStatus()
        .isUnauthorized();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "/users/v1/00000000-0000-0000-0000-000000000001",
        "/users/v1/00000000-0000-0000-0000-000000000001/followers",
        "/users/v1/00000000-0000-0000-0000-000000000001/follows",
        "/posts/v1/00000000-0000-0000-0000-000000000001",
        "/posts/v1/user/00000000-0000-0000-0000-000000000001",
        "/posts/v1/00000000-0000-0000-0000-000000000001/comments",
        "/cdn/v1/assets/file.png"
      })
  void publicEndpoints_allowAnonymousGet(String path) {
    client.get().uri(path).exchange().expectStatus().isOk();
  }

  @ParameterizedTest
  @ValueSource(strings = {"/users/v1/", "/users/v1/followers", "/users/v1/follows"})
  void ownProfileEndpoints_needToken(String path) {
    client.get().uri(path).exchange().expectStatus().isUnauthorized();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "POST /users/v1/register",
        "PUT /users/v1/",
        "POST /users/v1/00000000-0000-0000-0000-000000000001/follow",
        "POST /posts/v1/upload",
        "POST /posts/v1/00000000-0000-0000-0000-000000000001/comments",
        "POST /cdn/v1/assets/upload"
      })
  void writes_needToken(String request) {
    String[] parts = request.split(" ");
    client
        .method(org.springframework.http.HttpMethod.valueOf(parts[0]))
        .uri(parts[1])
        .exchange()
        .expectStatus()
        .isUnauthorized();
  }

  @Test
  void publicEndpoint_withInvalidToken_isRejected() {
    // A token that is sent is always validated, also where none is required.
    client
        .get()
        .uri("/posts/v1/" + POST_ID)
        .header(HttpHeaders.AUTHORIZATION, "Bearer not-a-jwt")
        .exchange()
        .expectStatus()
        .isUnauthorized();
  }

  @Test
  void jwksIsFetchedFromTheIssuersKeyEndpoint() {
    // Sanity check of the test setup itself: the keys are served where the gateway looks for them.
    String body =
        client
            .mutate()
            .baseUrl(STUB.baseUrl())
            .build()
            .get()
            .uri("/jwks/keycloak")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult()
            .getResponseBody();

    assertEquals(KEYCLOAK.jwkSetJson(), body);
  }

  private void assertUnauthorized(String token) {
    client
        .post()
        .uri("/posts/v1/" + POST_ID + "/like")
        .headers(h -> h.setBearerAuth(token))
        .exchange()
        .expectStatus()
        .isUnauthorized()
        .expectBody()
        .jsonPath("$.messages.unauthorized")
        .exists();
  }
}
