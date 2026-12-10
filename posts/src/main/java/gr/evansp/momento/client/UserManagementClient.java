package gr.evansp.momento.client;

import gr.evansp.momento.dto.UserProfileDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;

/** Client for the user-management service. */
@FeignClient(name = "user-management", url = "${posts.clients.user-management.url}")
public interface UserManagementClient {

  /**
   * Resolves the user who owns the token. Fails with 400 for an invalid token and 404 for an
   * unregistered user.
   *
   * @param authorization the {@code Authorization} header, {@code Bearer <jwt>}
   * @return the logged-in user's profile
   */
  @GetMapping("/users/v1/")
  UserProfileDto getLoggedInUser(@RequestHeader(HttpHeaders.AUTHORIZATION) String authorization);
}
