package gr.evansp.momento.filter;

import static gr.evansp.momento.constant.GatewayHeaders.IDENTITY_HEADERS;
import static gr.evansp.momento.constant.GatewayHeaders.USER_ID;
import static gr.evansp.momento.constant.GatewayHeaders.USER_ISSUER;
import static gr.evansp.momento.constant.GatewayHeaders.USER_SUB;

import gr.evansp.momento.configuration.GatewayProperties;
import gr.evansp.momento.service.UserIdResolverService;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Tells the services who the caller is (Architecture.md §6.1, §8).
 *
 * <ol>
 *   <li>Removes {@code X-User-Id}, {@code X-User-Sub} and {@code X-User-Issuer} from every request,
 *       so a client can never set its own identity.
 *   <li>For a request with a validated token, sets {@code X-User-Sub} and {@code X-User-Issuer}
 *       from it, and {@code X-User-Id} to the caller's internal user id: taken from the token on an
 *       issuer trusted for it, looked up otherwise. A caller who hasn't registered yet has no id.
 * </ol>
 *
 * <p>The {@code Authorization} header is forwarded unchanged: user-management still reads the
 * profile claims from it at registration.
 */
@Component
public class IdentityPropagationFilter implements GlobalFilter, Ordered {

  /** Early, before the rate limiter and the routing filter. */
  static final int ORDER = Ordered.HIGHEST_PRECEDENCE + 100;

  private final UserIdResolverService userIdResolverService;
  private final String userIdClaim;

  /** Issuers whose tokens may carry the internal user id claim. */
  private final Set<String> issuersTrustedForUserIdClaim;

  public IdentityPropagationFilter(
      UserIdResolverService userIdResolverService, GatewayProperties properties) {
    this.userIdResolverService = userIdResolverService;
    this.userIdClaim = properties.identity().userIdClaim();
    this.issuersTrustedForUserIdClaim =
        properties.enabledIssuers().stream()
            .filter(GatewayProperties.Issuer::trustUserIdClaim)
            .map(GatewayProperties.Issuer::issuerUri)
            .collect(Collectors.toUnmodifiableSet());
  }

  @Override
  public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
    ServerWebExchange stripped =
        exchange
            .mutate()
            .request(
                request -> request.headers(headers -> IDENTITY_HEADERS.forEach(headers::remove)))
            .build();

    return stripped
        .getPrincipal()
        .filter(JwtAuthenticationToken.class::isInstance)
        .cast(JwtAuthenticationToken.class)
        .flatMap(authentication -> withIdentity(stripped, authentication.getToken()))
        .defaultIfEmpty(stripped)
        .flatMap(chain::filter);
  }

  private Mono<ServerWebExchange> withIdentity(ServerWebExchange exchange, Jwt jwt) {
    String issuer = jwt.getClaimAsString(JwtClaimNames.ISS);
    String subject = jwt.getSubject();

    return userId(jwt, issuer, subject)
        .map(Optional::of)
        .defaultIfEmpty(Optional.empty())
        .map(
            userId ->
                exchange
                    .mutate()
                    .request(
                        request ->
                            request.headers(
                                headers -> {
                                  headers.set(USER_SUB, subject);
                                  headers.set(USER_ISSUER, issuer);
                                  userId.ifPresent(id -> headers.set(USER_ID, id.toString()));
                                }))
                    .build());
  }

  /** The id from the token's claim on a trusted issuer, otherwise from the lookup. */
  private Mono<UUID> userId(Jwt jwt, String issuer, String subject) {
    if (issuersTrustedForUserIdClaim.contains(issuer)) {
      Optional<UUID> fromClaim = parseUuid(jwt.getClaimAsString(userIdClaim));
      if (fromClaim.isPresent()) {
        return Mono.just(fromClaim.get());
      }
    }
    return userIdResolverService.resolve(issuer, subject);
  }

  private static Optional<UUID> parseUuid(String value) {
    if (value == null) {
      return Optional.empty();
    }
    try {
      return Optional.of(UUID.fromString(value));
    } catch (IllegalArgumentException e) {
      return Optional.empty();
    }
  }

  @Override
  public int getOrder() {
    return ORDER;
  }
}
