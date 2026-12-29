package gr.evansp.momento.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.auth0.jwt.JWT;
import com.auth0.jwt.JWTCreator;
import com.auth0.jwt.algorithms.Algorithm;
import gr.evansp.momento.beans.JwtTokenInfo;
import gr.evansp.momento.exception.LogicException;
import org.junit.jupiter.api.Test;

/** Unit tests for the optional claims handled by {@link JwtServiceImpl}. */
class TestJwtServiceClaims {

  private final JwtService service = new JwtServiceImpl();

  @Test
  void testExtractUserProfileInfo_withoutPicture() {
    JwtTokenInfo info = service.extractUserProfileInfo(token().sign(Algorithm.none()));

    assertNull(info.profilePictureUrl());
  }

  @Test
  void testExtractUserProfileInfo_withPicture() {
    JwtTokenInfo info =
        service.extractUserProfileInfo(
            token().withClaim("picture", "https://example.com/p.png").sign(Algorithm.none()));

    assertEquals("https://example.com/p.png", info.profilePictureUrl());
  }

  @Test
  void testExtractUserProfileInfo_issuer() {
    JwtTokenInfo info = service.extractUserProfileInfo(token().sign(Algorithm.none()));

    assertEquals("https://issuer.test", info.issuer());
  }

  @Test
  void testExtractUserProfileInfo_withoutIssuer_invalidToken() {
    String token =
        JWT.create()
            .withSubject("provider-id")
            .withClaim("given_name", "Vangelis")
            .withClaim("family_name", "Poulakis")
            .withClaim("email", "user@example.com")
            .sign(Algorithm.none());

    LogicException exception =
        assertThrows(LogicException.class, () -> service.extractUserProfileInfo(token));

    assertEquals("invalid.token", exception.getMessage());
  }

  private static JWTCreator.Builder token() {
    return JWT.create()
        .withIssuer("https://issuer.test")
        .withSubject("provider-id")
        .withClaim("given_name", "Vangelis")
        .withClaim("family_name", "Poulakis")
        .withClaim("email", "user@example.com");
  }
}
