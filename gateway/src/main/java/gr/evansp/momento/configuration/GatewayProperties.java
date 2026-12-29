package gr.evansp.momento.configuration;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Gateway settings ({@code momento.gateway.*}). Validated on startup, so a misconfigured issuer
 * stops the gateway instead of silently accepting or rejecting every token.
 *
 * @param issuers the identity providers whose tokens are accepted
 * @param identity how the caller's internal user id is found
 * @param cors cross-origin settings, applied once here instead of in every service
 */
@Validated
@ConfigurationProperties("momento.gateway")
public record GatewayProperties(
    @NotEmpty List<@Valid Issuer> issuers,
    @NotNull @Valid Identity identity,
    @NotNull @Valid Cors cors) {

  public GatewayProperties {
    issuers = List.copyOf(issuers);
  }

  /** The issuers whose {@link Issuer#enabled()} flag is set. */
  public List<Issuer> enabledIssuers() {
    return issuers.stream().filter(Issuer::enabled).toList();
  }

  /**
   * A trusted token issuer.
   *
   * @param name short name, used in logs only
   * @param enabled whether tokens from this issuer are accepted
   * @param issuerUri the exact {@code iss} claim of its tokens
   * @param jwkSetUri where its signing keys are published. Separate from the issuer so that the
   *     gateway can reach an issuer on an internal address (e.g. Keycloak in docker-compose)
   * @param audiences accepted {@code aud} values; a token must carry at least one of them
   * @param trustUserIdClaim whether this issuer's tokens may carry the internal user id claim. Only
   *     enable it for an issuer Momento controls (Keycloak), never for a public one
   */
  public record Issuer(
      @NotBlank String name,
      boolean enabled,
      @NotBlank String issuerUri,
      @NotBlank String jwkSetUri,
      @NotEmpty List<@NotBlank String> audiences,
      boolean trustUserIdClaim) {

    public Issuer {
      audiences = List.copyOf(audiences);
    }
  }

  /**
   * Resolution of the caller's internal user id.
   *
   * @param userIdClaim the claim holding the internal user id, on issuers that are trusted for it
   * @param userManagementUrl base URL of user-management, used for the (issuer, subject) lookup
   * @param lookupTimeout how long a lookup may take before the request goes on without the id
   * @param cacheTtl how long a resolved id is kept in Redis
   */
  public record Identity(
      @NotBlank String userIdClaim,
      @NotBlank String userManagementUrl,
      @NotNull Duration lookupTimeout,
      @NotNull Duration cacheTtl) {}

  /**
   * CORS settings.
   *
   * @param allowedOrigins origins allowed to call the API from a browser (empty: none)
   * @param maxAge how long browsers may cache a preflight response
   */
  public record Cors(List<String> allowedOrigins, @NotNull Duration maxAge) {

    public Cors {
      allowedOrigins = List.copyOf(Objects.requireNonNullElse(allowedOrigins, List.of()));
    }
  }
}
