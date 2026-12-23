package gr.evansp.momento.client;

import gr.evansp.momento.dto.ResolvedUserDto;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;

/** Client for user-management's internal identity lookup. */
@Component
public class UserManagementClient {

  static final String RESOLVE_PATH = "/internal/v1/users/resolve";

  private final WebClient userManagementWebClient;

  public UserManagementClient(WebClient userManagementWebClient) {
    this.userManagementWebClient = userManagementWebClient;
  }

  /**
   * Looks up the internal id of the user registered with this issuer and subject.
   *
   * @param issuer the token's {@code iss}
   * @param subject the token's {@code sub}
   * @return the user id, empty if no such user is registered; an error for any other failure
   */
  public Mono<UUID> resolveUserId(String issuer, String subject) {
    return userManagementWebClient
        .get()
        // Template variables, so both values are encoded as query parameters.
        .uri(
            builder ->
                builder
                    .path(RESOLVE_PATH)
                    .queryParam("issuer", "{issuer}")
                    .queryParam("subject", "{subject}")
                    .build(issuer, subject))
        .retrieve()
        .bodyToMono(ResolvedUserDto.class)
        .map(user -> UUID.fromString(user.id()))
        .onErrorResume(WebClientResponseException.NotFound.class, e -> Mono.empty());
  }
}
