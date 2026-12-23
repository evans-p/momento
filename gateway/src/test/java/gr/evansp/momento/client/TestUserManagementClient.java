package gr.evansp.momento.client;

import gr.evansp.momento.StubServer;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.test.StepVerifier;

/** Unit tests for {@link UserManagementClient} against a stubbed user-management. */
class TestUserManagementClient {

  private static final StubServer STUB = new StubServer();

  private UserManagementClient client;

  @BeforeEach
  void setUp() {
    client = new UserManagementClient(WebClient.create(STUB.baseUrl()));
  }

  @AfterEach
  void reset() {
    STUB.reset();
  }

  @Test
  void registered_returnsId() {
    UUID userId = UUID.randomUUID();
    // Characters that must be encoded in a query parameter.
    STUB.registerUser("https://issuer.test/realms/a b", "sub&x=1", userId);

    StepVerifier.create(client.resolveUserId("https://issuer.test/realms/a b", "sub&x=1"))
        .expectNext(userId)
        .verifyComplete();
  }

  @Test
  void unregistered_emptyNotError() {
    StepVerifier.create(client.resolveUserId("https://issuer.test", "nobody")).verifyComplete();
  }

  @Test
  void serverError_isAnError() {
    STUB.setLookupStatus(500);

    StepVerifier.create(client.resolveUserId("https://issuer.test", "subject"))
        .verifyError(WebClientResponseException.InternalServerError.class);
  }
}
