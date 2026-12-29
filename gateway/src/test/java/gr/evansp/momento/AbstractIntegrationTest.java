package gr.evansp.momento;

import com.redis.testcontainers.RedisContainer;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.utility.DockerImageName;

/**
 * Starts the gateway against a real Redis (Testcontainers) and a {@link StubServer} that plays both
 * identity providers and every backend service. Started once per JVM.
 *
 * <ul>
 *   <li>{@link #KEYCLOAK}: an issuer Momento controls, trusted for the {@code momento_user_id}
 *       claim.
 *   <li>{@link #GOOGLE}: a public issuer, never trusted for that claim.
 * </ul>
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public abstract class AbstractIntegrationTest {

  protected static final TestIssuer KEYCLOAK =
      new TestIssuer("https://keycloak.test/realms/momento", "momento-api");

  protected static final TestIssuer GOOGLE =
      new TestIssuer("https://google.test", "google-client-id");

  protected static final StubServer STUB = new StubServer();

  private static final RedisContainer REDIS =
      new RedisContainer(DockerImageName.parse("redis:7.4-alpine"));

  static {
    REDIS.start();
    STUB.publishJwks("keycloak", KEYCLOAK.jwkSetJson());
    STUB.publishJwks("google", GOOGLE.jwkSetJson());
  }

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("spring.data.redis.host", REDIS::getRedisHost);
    registry.add("spring.data.redis.port", REDIS::getRedisPort);

    registry.add("USER_MANAGEMENT_URL", STUB::baseUrl);
    registry.add("POSTS_URL", STUB::baseUrl);
    registry.add("CDN_URL", STUB::baseUrl);
    registry.add("GATEWAY_CORS_ALLOWED_ORIGINS", () -> "https://app.test");

    // Lists are replaced as a whole, so both issuers are defined here.
    registry.add("momento.gateway.issuers[0].name", () -> "keycloak");
    registry.add("momento.gateway.issuers[0].enabled", () -> "true");
    registry.add("momento.gateway.issuers[0].issuer-uri", KEYCLOAK::issuerUri);
    registry.add("momento.gateway.issuers[0].jwk-set-uri", () -> STUB.baseUrl() + "/jwks/keycloak");
    registry.add("momento.gateway.issuers[0].audiences", KEYCLOAK::audience);
    registry.add("momento.gateway.issuers[0].trust-user-id-claim", () -> "true");
    registry.add("momento.gateway.issuers[1].name", () -> "google");
    registry.add("momento.gateway.issuers[1].enabled", () -> "true");
    registry.add("momento.gateway.issuers[1].issuer-uri", GOOGLE::issuerUri);
    registry.add("momento.gateway.issuers[1].jwk-set-uri", () -> STUB.baseUrl() + "/jwks/google");
    registry.add("momento.gateway.issuers[1].audiences", GOOGLE::audience);
    registry.add("momento.gateway.issuers[1].trust-user-id-claim", () -> "false");
  }

  @Value("${local.server.port}")
  protected int port;

  @Autowired protected ReactiveStringRedisTemplate redisTemplate;

  protected WebTestClient client;

  @BeforeEach
  void setUpClient() {
    STUB.reset();
    // Fresh rate limit buckets and user id cache for every test.
    redisTemplate.execute(connection -> connection.serverCommands().flushAll()).blockLast();
    client = WebTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
  }
}
