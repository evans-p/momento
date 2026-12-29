package gr.evansp.momento.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gr.evansp.momento.AbstractIntegrationTest;
import gr.evansp.momento.model.UserProfile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.junit.jupiter.SpringExtension;

/** Integration tests for {@link UserProfileRepository}. */
@ExtendWith(SpringExtension.class)
@SpringBootTest
class TestUserProfileRepository extends AbstractIntegrationTest {

  @Autowired UserProfileRepository repository;

  /** Test for {@link UserProfileRepository#save(Object)} */
  @Test
  public void testStore() {
    UserProfile userProfile = getSampleUserProfile();
    UserProfile profile = repository.save(userProfile);

    assertNotNull(profile.getId());
    assertEquals(userProfile.getFirstName(), profile.getFirstName());
    assertEquals(userProfile.getEmail(), profile.getEmail());
    assertEquals(userProfile.getLastName(), profile.getLastName());
    assertEquals(userProfile.getAuthenticationProviderId(), profile.getAuthenticationProviderId());
  }

  /** Test for {@link UserProfileRepository#save(Object)} */
  @Test
  public void testFindByAuthenticationProviderId() {
    UserProfile userProfile = getSampleUserProfile();
    UserProfile profile = repository.save(userProfile);

    assertTrue(
        repository
            .findByIssuerAndAuthenticationProviderId(
                profile.getIssuer(), profile.getAuthenticationProviderId())
            .isPresent());
  }

  /** A subject is only unique within its issuer: the same subject from two issuers is two users. */
  @Test
  public void testSameSubject_differentIssuers_areDifferentUsers() {
    UserProfile first = repository.save(getSampleUserProfile());
    UserProfile second = getSampleUserProfile();
    second.setIssuer("https://other-issuer.test");
    second.setEmail("other@test.com");
    second = repository.save(second);

    assertEquals(
        first.getId(),
        repository
            .findByIssuerAndAuthenticationProviderId(
                first.getIssuer(), first.getAuthenticationProviderId())
            .orElseThrow()
            .getId());
    assertEquals(
        second.getId(),
        repository
            .findByIssuerAndAuthenticationProviderId(
                second.getIssuer(), second.getAuthenticationProviderId())
            .orElseThrow()
            .getId());
  }

  @Test
  public void testSameIssuerAndSubject_rejected() {
    repository.saveAndFlush(getSampleUserProfile());
    UserProfile duplicate = getSampleUserProfile();
    duplicate.setEmail("other@test.com");

    assertThrows(
        org.springframework.dao.DataIntegrityViolationException.class,
        () -> repository.saveAndFlush(duplicate));
  }

  private UserProfile getSampleUserProfile() {
    UserProfile profile = new UserProfile();
    profile.setEmail("test@test.com");
    profile.setFirstName("Evans");
    profile.setLastName("Poulakis");
    profile.setIssuer("https://issuer.test");
    profile.setAuthenticationProviderId("authenticationProviderId");

    return profile;
  }
}
