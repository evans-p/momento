package gr.evansp.momento;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import gr.evansp.momento.client.CdnClient;
import gr.evansp.momento.client.UserManagementClient;
import gr.evansp.momento.dto.AssetDto;
import gr.evansp.momento.dto.UserProfileDto;
import gr.evansp.momento.repository.CommentLikeRepository;
import gr.evansp.momento.repository.CommentRepository;
import gr.evansp.momento.repository.LikeRepository;
import gr.evansp.momento.repository.PostRepository;
import java.time.LocalDateTime;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.wait.strategy.Wait;

/**
 * Base class for integration tests. Starts a Postgres container and replaces the user-management
 * and CDN clients with mocks: by default {@link #AUTHORIZATION} resolves to {@link #USER_ID},
 * {@link #OTHER_AUTHORIZATION} to {@link #OTHER_USER_ID}, and every upload succeeds.
 */
public abstract class AbstractIntegrationTest extends AbstractUnitTest {

  private static final PostgreSQLContainer<?> postgres =
      new PostgreSQLContainer<>("postgres:14")
          .withDatabaseName("posts")
          .withUsername("postgres")
          .withPassword("postgres")
          .withExposedPorts(5432)
          .withInitScript("sql/ddl.sql")
          .waitingFor(Wait.forLogMessage(".*database system is ready to accept connections.*", 2));

  static {
    postgres.start();
  }

  @MockitoBean protected UserManagementClient userManagementClient;

  @MockitoBean protected CdnClient cdnClient;

  @Autowired protected PostRepository postRepository;

  @Autowired protected LikeRepository likeRepository;

  @Autowired protected CommentRepository commentRepository;

  @Autowired protected CommentLikeRepository commentLikeRepository;

  @DynamicPropertySource
  private static void registerPgProperties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", postgres::getJdbcUrl);
    registry.add("spring.datasource.username", postgres::getUsername);
    registry.add("spring.datasource.password", postgres::getPassword);
  }

  @BeforeEach
  void stubClients() {
    when(userManagementClient.getLoggedInUser(AUTHORIZATION))
        .thenReturn(new UserProfileDto(USER_ID.toString(), "John", "Doe", null));
    when(userManagementClient.getLoggedInUser(OTHER_AUTHORIZATION))
        .thenReturn(new UserProfileDto(OTHER_USER_ID.toString(), "Jane", "Doe", null));
    when(cdnClient.upload(any()))
        .thenReturn(new AssetDto(ASSET_FILE_NAME, "image/png", 100L, LocalDateTime.now()));
  }

  @BeforeEach
  @AfterEach
  void cleanup() {
    commentLikeRepository.deleteAll();
    likeRepository.deleteAll();
    commentRepository.deleteAll();
    postRepository.deleteAll();
  }
}
