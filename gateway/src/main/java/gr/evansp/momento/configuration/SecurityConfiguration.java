package gr.evansp.momento.configuration;

import static gr.evansp.momento.constant.ExceptionConstants.ACCESS_DENIED;
import static gr.evansp.momento.constant.ExceptionConstants.UNAUTHORIZED;

import gr.evansp.momento.security.ErrorResponseWriter;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.ReactiveAuthenticationManager;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtIssuerReactiveAuthenticationManagerResolver;
import org.springframework.security.oauth2.server.resource.authentication.JwtReactiveAuthenticationManager;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.ServerAuthenticationEntryPoint;
import org.springframework.security.web.server.authorization.ServerAccessDeniedHandler;
import org.springframework.security.web.server.context.NoOpServerSecurityContextRepository;
import org.springframework.security.web.server.savedrequest.NoOpServerRequestCache;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsConfigurationSource;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;
import reactor.core.publisher.Mono;

/**
 * Token validation at the edge.
 *
 * <p>Tokens from several issuers are accepted. The {@code iss} claim picks the issuer, and the
 * token is then checked against that issuer's own signing keys (JWKS, cached by Nimbus), issuer,
 * audience and expiry. A token from any other issuer is rejected.
 *
 * <p>Endpoints the services document as public (reading users, posts, comments and media) are open
 * to anonymous callers. A token sent to them is still validated, so the caller's identity reaches
 * the service. Every other route needs a valid token.
 */
@Slf4j
@Configuration
@EnableWebFluxSecurity
public class SecurityConfiguration {

  /** Endpoints of the logged-in user: they look like public ones, so they're matched first. */
  private static final String[] OWN_PROFILE_ENDPOINTS = {
    "/users/v1/", "/users/v1/followers", "/users/v1/follows"
  };

  /** Endpoints that need no authentication (GET only). */
  private static final String[] PUBLIC_GET_ENDPOINTS = {
    "/users/v1/{userId}",
    "/users/v1/{userId}/followers",
    "/users/v1/{userId}/follows",
    "/posts/v1/{postId}",
    "/posts/v1/user/{userId}",
    "/posts/v1/{postId}/comments",
    "/cdn/v1/assets/{fileName}"
  };

  @Bean
  SecurityWebFilterChain securityWebFilterChain(
      ServerHttpSecurity http,
      GatewayProperties properties,
      ErrorResponseWriter errorResponseWriter) {

    ServerAuthenticationEntryPoint entryPoint =
        (exchange, ex) -> {
          exchange.getResponse().getHeaders().set(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
          return errorResponseWriter.write(exchange, HttpStatus.UNAUTHORIZED, UNAUTHORIZED);
        };
    ServerAccessDeniedHandler accessDeniedHandler =
        (exchange, ex) -> errorResponseWriter.write(exchange, HttpStatus.FORBIDDEN, ACCESS_DENIED);

    return http
        // Stateless API: no sessions, no cookies, so no CSRF and no login pages.
        .csrf(ServerHttpSecurity.CsrfSpec::disable)
        .httpBasic(ServerHttpSecurity.HttpBasicSpec::disable)
        .formLogin(ServerHttpSecurity.FormLoginSpec::disable)
        .logout(ServerHttpSecurity.LogoutSpec::disable)
        .requestCache(cache -> cache.requestCache(NoOpServerRequestCache.getInstance()))
        .securityContextRepository(NoOpServerSecurityContextRepository.getInstance())
        .cors(cors -> cors.configurationSource(corsConfigurationSource(properties.cors())))
        // Caching is the services' decision (e.g. immutable media), not overridden here.
        .headers(headers -> headers.cache(ServerHttpSecurity.HeaderSpec.CacheSpec::disable))
        .authorizeExchange(
            exchanges ->
                exchanges
                    // Only reachable on the management port: the application port has no route
                    // for it. Health checks and Prometheus scrapes carry no token.
                    .pathMatchers("/actuator/**")
                    .permitAll()
                    .pathMatchers(HttpMethod.OPTIONS)
                    .permitAll()
                    .pathMatchers(HttpMethod.GET, OWN_PROFILE_ENDPOINTS)
                    .authenticated()
                    .pathMatchers(HttpMethod.GET, PUBLIC_GET_ENDPOINTS)
                    .permitAll()
                    .anyExchange()
                    .authenticated())
        .oauth2ResourceServer(
            oauth2 ->
                oauth2
                    .authenticationManagerResolver(authenticationManagerResolver(properties))
                    .authenticationEntryPoint(entryPoint)
                    .accessDeniedHandler(accessDeniedHandler))
        .exceptionHandling(
            exceptions ->
                exceptions
                    .authenticationEntryPoint(entryPoint)
                    .accessDeniedHandler(accessDeniedHandler))
        .build();
  }

  /**
   * One authentication manager per enabled issuer, chosen by the token's {@code iss} claim. The
   * claim is read before the signature is checked, but only to pick the keys: a token claiming a
   * trusted issuer still has to be signed by that issuer's keys.
   */
  private static JwtIssuerReactiveAuthenticationManagerResolver authenticationManagerResolver(
      GatewayProperties properties) {
    Map<String, ReactiveAuthenticationManager> managers =
        properties.enabledIssuers().stream()
            .collect(
                Collectors.toUnmodifiableMap(
                    GatewayProperties.Issuer::issuerUri,
                    SecurityConfiguration::authenticationManager));
    properties
        .enabledIssuers()
        .forEach(issuer -> log.info("Accepting tokens from issuer '{}'", issuer.name()));
    return new JwtIssuerReactiveAuthenticationManagerResolver(
        issuerUri -> Mono.justOrEmpty(managers.get(issuerUri)));
  }

  private static ReactiveAuthenticationManager authenticationManager(
      GatewayProperties.Issuer issuer) {
    NimbusReactiveJwtDecoder decoder =
        NimbusReactiveJwtDecoder.withJwkSetUri(issuer.jwkSetUri()).build();
    decoder.setJwtValidator(tokenValidator(issuer));
    return new JwtReactiveAuthenticationManager(decoder);
  }

  /** Expiry and not-before (with the default 60 s clock skew), issuer, audience, subject. */
  static OAuth2TokenValidator<Jwt> tokenValidator(GatewayProperties.Issuer issuer) {
    List<String> audiences = issuer.audiences();
    OAuth2TokenValidator<Jwt> audience =
        new JwtClaimValidator<List<String>>(
            JwtClaimNames.AUD, aud -> aud != null && aud.stream().anyMatch(audiences::contains));
    OAuth2TokenValidator<Jwt> subject =
        new JwtClaimValidator<String>(JwtClaimNames.SUB, sub -> sub != null && !sub.isBlank());
    return new DelegatingOAuth2TokenValidator<>(
        JwtValidators.createDefaultWithIssuer(issuer.issuerUri()), audience, subject);
  }

  private static CorsConfigurationSource corsConfigurationSource(GatewayProperties.Cors cors) {
    CorsConfiguration configuration = new CorsConfiguration();
    configuration.setAllowedOrigins(cors.allowedOrigins());
    configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
    configuration.setAllowedHeaders(
        List.of(
            HttpHeaders.AUTHORIZATION,
            HttpHeaders.CONTENT_TYPE,
            HttpHeaders.ACCEPT_LANGUAGE,
            "X-Request-Id"));
    configuration.setExposedHeaders(
        List.of(
            "X-Request-Id",
            "X-RateLimit-Remaining",
            "X-RateLimit-Replenish-Rate",
            "X-RateLimit-Burst-Capacity"));
    // Bearer tokens, not cookies: credentials mode is never needed.
    configuration.setAllowCredentials(false);
    configuration.setMaxAge(cors.maxAge());
    UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
    source.registerCorsConfiguration("/**", configuration);
    return source;
  }
}
