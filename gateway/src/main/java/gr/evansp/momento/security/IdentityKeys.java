package gr.evansp.momento.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Stable, opaque keys for a token's identity: a SHA-256 of issuer and subject. Used for Redis keys
 * (rate limit buckets, user id cache), so they never contain raw identifiers and stay short.
 */
public final class IdentityKeys {

  private IdentityKeys() {}

  /**
   * Hashes an (issuer, subject) pair. A subject is only unique within its issuer, so both are part
   * of the key.
   *
   * @param issuer the token's {@code iss}
   * @param subject the token's {@code sub}
   * @return lower-case hex SHA-256
   */
  public static String of(String issuer, String subject) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      digest.update(issuer.getBytes(StandardCharsets.UTF_8));
      // Separator that can't appear in either value, so ("ab", "c") and ("a", "bc") differ.
      digest.update((byte) 0);
      digest.update(subject.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest.digest());
    } catch (NoSuchAlgorithmException e) {
      // Every JVM is required to provide SHA-256.
      throw new IllegalStateException("SHA-256 not available", e);
    }
  }
}
