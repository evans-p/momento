package gr.evansp.momento.service;

import java.util.UUID;
import reactor.core.publisher.Mono;

/** Finds the internal user id behind a validated token. */
public interface UserIdResolverService {

  /**
   * Resolves the internal user id of the user registered with this issuer and subject. Never fails:
   * when the user isn't registered yet, or the lookup is not possible right now, the result is
   * empty and the request goes on without an {@code X-User-Id}.
   *
   * @param issuer the token's {@code iss}
   * @param subject the token's {@code sub}
   * @return the user id, or empty
   */
  Mono<UUID> resolve(String issuer, String subject);
}
