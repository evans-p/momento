package gr.evansp.momento.configuration;

import gr.evansp.momento.security.IdentityKeys;
import java.net.InetSocketAddress;
import java.util.Optional;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Rate limiting (Architecture.md §8). The limits themselves are per route, in application.yml:
 * Spring Cloud Gateway's Redis token-bucket limiter, with stricter limits for uploads and writes.
 * If Redis is unavailable the limiter lets requests through rather than failing them.
 */
@Configuration
public class RateLimitConfiguration {

  /**
   * Buckets per user, falling back to per client IP for anonymous requests. The client IP is the
   * TCP peer: when the gateway runs behind a load balancer, configure trusted proxies before
   * relying on {@code X-Forwarded-For}.
   */
  @Bean
  KeyResolver userOrIpKeyResolver() {
    return exchange ->
        exchange
            .getPrincipal()
            .filter(JwtAuthenticationToken.class::isInstance)
            .cast(JwtAuthenticationToken.class)
            .map(
                authentication ->
                    "user:"
                        + IdentityKeys.of(
                            authentication.getToken().getClaimAsString(JwtClaimNames.ISS),
                            authentication.getToken().getSubject()))
            .switchIfEmpty(Mono.fromSupplier(() -> "ip:" + clientIp(exchange)));
  }

  private static String clientIp(ServerWebExchange exchange) {
    return Optional.ofNullable(exchange.getRequest().getRemoteAddress())
        .map(InetSocketAddress::getAddress)
        .map(address -> address.getHostAddress())
        .orElse("unknown");
  }
}
