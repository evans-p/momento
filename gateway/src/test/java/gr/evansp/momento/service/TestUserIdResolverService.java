package gr.evansp.momento.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import gr.evansp.momento.client.UserManagementClient;
import gr.evansp.momento.configuration.GatewayProperties;
import gr.evansp.momento.security.IdentityKeys;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.ReactiveValueOperations;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

/** Unit tests for {@link UserIdResolverServiceImpl}: caching and failure handling. */
class TestUserIdResolverService {

  private static final String ISSUER = "https://issuer.test";
  private static final String SUBJECT = "subject";
  private static final String KEY =
      UserIdResolverServiceImpl.CACHE_KEY_PREFIX + IdentityKeys.of(ISSUER, SUBJECT);
  private static final Duration TTL = Duration.ofMinutes(30);
  private static final UUID USER_ID = UUID.randomUUID();

  private ReactiveValueOperations<String, String> values;
  private UserManagementClient client;
  private UserIdResolverService service;

  @BeforeEach
  @SuppressWarnings("unchecked")
  void setUp() {
    ReactiveStringRedisTemplate redis = mock(ReactiveStringRedisTemplate.class);
    values = mock(ReactiveValueOperations.class);
    when(redis.opsForValue()).thenReturn(values);
    client = mock(UserManagementClient.class);

    GatewayProperties properties =
        new GatewayProperties(
            List.of(
                new GatewayProperties.Issuer(
                    "test", true, ISSUER, "http://keys.test", List.of("aud"), false)),
            new GatewayProperties.Identity(
                "momento_user_id", "http://um.test", Duration.ofMillis(200), TTL),
            new GatewayProperties.Cors(List.of(), Duration.ofHours(1)));
    service = new UserIdResolverServiceImpl(redis, client, properties);
  }

  @Test
  void cached_noLookup() {
    when(values.get(KEY)).thenReturn(Mono.just(USER_ID.toString()));

    StepVerifier.create(service.resolve(ISSUER, SUBJECT)).expectNext(USER_ID).verifyComplete();
    verify(client, never()).resolveUserId(anyString(), anyString());
  }

  @Test
  void notCached_lookedUpAndCachedWithTtl() {
    when(values.get(KEY)).thenReturn(Mono.empty());
    when(client.resolveUserId(ISSUER, SUBJECT)).thenReturn(Mono.just(USER_ID));
    when(values.set(KEY, USER_ID.toString(), TTL)).thenReturn(Mono.just(true));

    StepVerifier.create(service.resolve(ISSUER, SUBJECT)).expectNext(USER_ID).verifyComplete();
    verify(values).set(KEY, USER_ID.toString(), TTL);
  }

  @Test
  void unregistered_emptyAndNotCached() {
    when(values.get(KEY)).thenReturn(Mono.empty());
    when(client.resolveUserId(ISSUER, SUBJECT)).thenReturn(Mono.empty());

    StepVerifier.create(service.resolve(ISSUER, SUBJECT)).verifyComplete();
    verify(values, never()).set(anyString(), anyString(), any(Duration.class));
  }

  @Test
  void redisReadFails_fallsBackToLookup() {
    when(values.get(KEY)).thenReturn(Mono.error(new RedisConnectionFailureException("down")));
    when(client.resolveUserId(ISSUER, SUBJECT)).thenReturn(Mono.just(USER_ID));
    when(values.set(eq(KEY), anyString(), any(Duration.class))).thenReturn(Mono.just(true));

    StepVerifier.create(service.resolve(ISSUER, SUBJECT)).expectNext(USER_ID).verifyComplete();
  }

  @Test
  void redisWriteFails_idStillReturned() {
    when(values.get(KEY)).thenReturn(Mono.empty());
    when(client.resolveUserId(ISSUER, SUBJECT)).thenReturn(Mono.just(USER_ID));
    when(values.set(eq(KEY), anyString(), any(Duration.class)))
        .thenReturn(Mono.error(new RedisConnectionFailureException("down")));

    StepVerifier.create(service.resolve(ISSUER, SUBJECT)).expectNext(USER_ID).verifyComplete();
  }

  @Test
  void lookupFails_empty() {
    when(values.get(KEY)).thenReturn(Mono.empty());
    when(client.resolveUserId(ISSUER, SUBJECT))
        .thenReturn(Mono.error(new IllegalStateException("500 from user-management")));

    StepVerifier.create(service.resolve(ISSUER, SUBJECT)).verifyComplete();
  }

  @Test
  void lookupTooSlow_empty() {
    when(values.get(KEY)).thenReturn(Mono.empty());
    when(client.resolveUserId(ISSUER, SUBJECT)).thenReturn(Mono.never());

    StepVerifier.create(service.resolve(ISSUER, SUBJECT)).verifyComplete();
  }
}
