package gr.evansp.momento.controller;

import gr.evansp.momento.dto.ResolvedUserDto;
import gr.evansp.momento.service.UserService;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints for other Momento components, not for clients. The gateway routes only {@code
 * /users/**} to this service, so {@code /internal/**} is reachable from the internal network only,
 * and it is left out of the public OpenAPI description.
 */
@Hidden
@RestController
@RequestMapping("internal/v1/users/")
public class InternalUserController {

  private final UserService service;

  public InternalUserController(UserService service) {
    this.service = service;
  }

  /**
   * Finds the internal id of the user registered with a token's issuer and subject. Called by the
   * gateway, after it has validated the token, to set {@code X-User-Id}.
   *
   * @param issuer the token's {@code iss}
   * @param subject the token's {@code sub}
   * @return 200 with the id, or 404 {@code user.not.found} if no such user is registered
   */
  @GetMapping("resolve")
  public ResponseEntity<ResolvedUserDto> resolve(
      @RequestParam String issuer, @RequestParam String subject) {
    return ResponseEntity.ok(service.resolveUserId(issuer, subject));
  }
}
