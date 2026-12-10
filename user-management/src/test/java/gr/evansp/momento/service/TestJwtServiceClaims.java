package gr.evansp.momento.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.auth0.jwt.JWT;
import com.auth0.jwt.JWTCreator;
import com.auth0.jwt.algorithms.Algorithm;
import gr.evansp.momento.beans.JwtTokenInfo;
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

  private static JWTCreator.Builder token() {
    return JWT.create()
        .withSubject("provider-id")
        .withClaim("given_name", "Vangelis")
        .withClaim("family_name", "Poulakis")
        .withClaim("email", "user@example.com");
  }
}
