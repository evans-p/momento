package gr.evansp.momento.service;

import gr.evansp.momento.client.UserManagementClient;
import gr.evansp.momento.configuration.GatewayProperties;
import gr.evansp.momento.security.IdentityKeys;
import java.time.Duration;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/**
 * Resolves user ids through user-management and caches them in Redis.
 *
 * <p>An (issuer, subject) pair always maps to the same user, so a resolved id is cached for {@code
 * momento.gateway.identity.cache-ttl}. A user that isn't registered yet is not cached, so the id
 * appears as soon as they register. Redis and user-management errors are logged and the request
 * goes on without the id: the services then fall back to resolving the token themselves.
 */
@Slf4j
@Service
public class UserIdResolverServiceImpl implements UserIdResolverService {

  static final String CACHE_KEY_PREFIX = "momento:gateway:user-id:";

  private final ReactiveStringRedisTemplate redisTemplate;
  private final UserManagementClient userManagementClient;
  private final Duration lookupTimeout;
  private final Duration cacheTtl;

  public UserIdResolverServiceImpl(
      ReactiveStringRedisTemplate redisTemplate,
      UserManagementClient userManagementClient,
      GatewayProperties properties) {
    this.redisTemplate = redisTemplate;
    this.userManagementClient = userManagementClient;
    this.lookupTimeout = properties.identity().lookupTimeout();
    this.cacheTtl = properties.identity().cacheTtl();
  }

  @Override
  public Mono<UUID> resolve(String issuer, String subject) {
    String key = CACHE_KEY_PREFIX + IdentityKeys.of(issuer, subject);
    return fromCache(key)
        .switchIfEmpty(
            Mono.defer(
                () ->
                    lookup(issuer, subject)
                        .flatMap(userId -> toCache(key, userId).thenReturn(userId))));
  }

  private Mono<UUID> fromCache(String key) {
    return redisTemplate
        .opsForValue()
        .get(key)
        .map(UUID::fromString)
        .onErrorResume(
            e -> {
              log.warn("User id cache read failed: {}", e.toString());
              return Mono.empty();
            });
  }

  private Mono<UUID> lookup(String issuer, String subject) {
    return userManagementClient
        .resolveUserId(issuer, subject)
        .timeout(lookupTimeout)
        .onErrorResume(
            e -> {
              log.warn("User id lookup in user-management failed: {}", e.toString());
              return Mono.empty();
            });
  }

  private Mono<Boolean> toCache(String key, UUID userId) {
    return redisTemplate
        .opsForValue()
        .set(key, userId.toString(), cacheTtl)
        .onErrorResume(
            e -> {
              log.warn("User id cache write failed: {}", e.toString());
              return Mono.just(false);
            });
  }
}
