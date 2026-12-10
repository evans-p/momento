package gr.evansp.momento.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import gr.evansp.momento.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** Unit tests for {@link UserManagementController}, with a mocked {@link UserService}. */
class TestUserManagementControllerUnit {

  private static final String USER_ID = "3f2b8c1e-6a4d-4e7b-9c2a-1d5e8f7a9b30";

  private UserService service;

  private UserManagementController controller;

  @BeforeEach
  void setUp() {
    service = mock(UserService.class);
    controller = new UserManagementController(service);
  }

  @Test
  void testBearerTokenIsExtracted() {
    controller.getLoggedInUser("Bearer abc.def.ghi");

    verify(service).getLoggedInUser("abc.def.ghi");
  }

  @Test
  void testNonBearerHeaderGivesNullToken() {
    controller.getLoggedInUser("Basic abc");

    verify(service).getLoggedInUser(null);
  }

  @Test
  void testMissingHeaderGivesNullToken() {
    controller.getLoggedInUser(null);

    verify(service).getLoggedInUser(null);
  }

  @Test
  void testUnfollow() {
    ResponseEntity<Void> response = controller.unfollow(USER_ID, "Bearer abc");

    assertEquals(HttpStatus.OK, response.getStatusCode());
    verify(service).unfollow("abc", USER_ID);
  }
}
