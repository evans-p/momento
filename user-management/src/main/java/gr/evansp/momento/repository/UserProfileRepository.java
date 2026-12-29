package gr.evansp.momento.repository;

import gr.evansp.momento.model.UserProfile;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface UserProfileRepository extends JpaRepository<UserProfile, UUID> {

  /**
   * Finds the user registered with this identity. A subject is only unique within its issuer, so
   * both identify the user.
   *
   * @param issuer the token's {@code iss}
   * @param authenticationProviderId the token's {@code sub}
   * @return the user, if registered
   */
  Optional<UserProfile> findByIssuerAndAuthenticationProviderId(
      String issuer, String authenticationProviderId);

  Optional<UserProfile> findByEmail(String email);
}
