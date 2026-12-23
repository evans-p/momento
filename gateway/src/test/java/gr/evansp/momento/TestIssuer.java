package gr.evansp.momento;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import java.util.function.UnaryOperator;

/** A test identity provider: an RSA key pair, an issuer URI and an audience. */
public final class TestIssuer {

  private final String issuerUri;
  private final String audience;
  private final RSAKey key;

  public TestIssuer(String issuerUri, String audience) {
    this.issuerUri = issuerUri;
    this.audience = audience;
    try {
      this.key = new RSAKeyGenerator(2048).keyID(UUID.randomUUID().toString()).generate();
    } catch (JOSEException e) {
      throw new IllegalStateException(e);
    }
  }

  public String issuerUri() {
    return issuerUri;
  }

  public String audience() {
    return audience;
  }

  /** The public keys, as served by the issuer's JWKS endpoint. */
  public String jwkSetJson() {
    return new JWKSet(key.toPublicJWK()).toString();
  }

  /** A valid token for this subject. */
  public String token(String subject) {
    return token(subject, claims -> claims);
  }

  /** A token for this subject, with the claims adjusted by {@code customizer}. */
  public String token(String subject, UnaryOperator<JWTClaimsSet.Builder> customizer) {
    Instant now = Instant.now();
    JWTClaimsSet.Builder claims =
        new JWTClaimsSet.Builder()
            .issuer(issuerUri)
            .audience(audience)
            .subject(subject)
            .issueTime(Date.from(now))
            .expirationTime(Date.from(now.plusSeconds(300)))
            .claim("given_name", "Test")
            .claim("family_name", "User")
            .claim("email", subject + "@example.com");
    return sign(customizer.apply(claims).build());
  }

  private String sign(JWTClaimsSet claims) {
    try {
      SignedJWT jwt =
          new SignedJWT(
              new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(), claims);
      jwt.sign(new RSASSASigner(key));
      return jwt.serialize();
    } catch (JOSEException e) {
      throw new IllegalStateException(e);
    }
  }
}
