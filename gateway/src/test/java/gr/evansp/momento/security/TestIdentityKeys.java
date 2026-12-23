package gr.evansp.momento.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Unit tests for {@link IdentityKeys}. */
class TestIdentityKeys {

  @Test
  void stable() {
    assertEquals(IdentityKeys.of("iss", "sub"), IdentityKeys.of("iss", "sub"));
  }

  @Test
  void hexSha256() {
    assertTrue(IdentityKeys.of("iss", "sub").matches("^[0-9a-f]{64}$"));
  }

  @Test
  void sameSubject_differentIssuers_differ() {
    assertNotEquals(IdentityKeys.of("issuer-a", "sub"), IdentityKeys.of("issuer-b", "sub"));
  }

  @Test
  void boundaryBetweenIssuerAndSubject_matters() {
    // Without a separator, ("ab", "c") and ("a", "bc") would hash the same bytes.
    assertNotEquals(IdentityKeys.of("ab", "c"), IdentityKeys.of("a", "bc"));
  }
}
