package gr.evansp.momento.configuration;

import java.time.Duration;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.cache.Cache;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.serializer.GenericJacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.datatype.hibernate7.Hibernate7Module;

@Slf4j
@Configuration
public class RedisConfiguration implements CachingConfigurer {

  @Bean
  @Override
  public CacheErrorHandler errorHandler() {
    return new CacheErrorHandler() {

      @Override
      public void handleCacheGetError(
          @NonNull RuntimeException exception, @NonNull Cache cache, @NonNull Object key) {
        log.error("Cache GET error for key: {} in cache: {}", key, cache.getName(), exception);
      }

      @Override
      public void handleCachePutError(
          @NonNull RuntimeException exception,
          @NonNull Cache cache,
          @NonNull Object key,
          Object value) {
        log.error("Cache PUT error for key: {} in cache: {}", key, cache.getName(), exception);
      }

      @Override
      public void handleCacheEvictError(
          @NonNull RuntimeException exception, @NonNull Cache cache, @NonNull Object key) {
        log.error("Cache EVICT error for key: {} in cache: {}", key, cache.getName(), exception);
      }

      @Override
      public void handleCacheClearError(@NonNull RuntimeException exception, @NonNull Cache cache) {
        log.error("Cache CLEAR error in cache: {}", cache.getName(), exception);
      }
    };
  }

  @Bean
  public RedisCacheConfiguration cacheConfiguration() {
    // Jackson 3 supports java.time out of the box (no JavaTimeModule needed).
    Hibernate7Module hibernate7Module = new Hibernate7Module();
    hibernate7Module.configure(Hibernate7Module.Feature.FORCE_LAZY_LOADING, false);

    JsonMapper objectMapper =
        JsonMapper.builder()
            .disable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
            .addModule(hibernate7Module)
            .build();

    GenericJacksonJsonRedisSerializer serializer =
        new GenericJacksonJsonRedisSerializer(objectMapper);

    return RedisCacheConfiguration.defaultCacheConfig()
        .entryTtl(Duration.ofMinutes(60))
        .disableCachingNullValues()
        .serializeValuesWith(
            RedisSerializationContext.SerializationPair.fromSerializer(serializer));
  }
}
