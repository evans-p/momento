package gr.evansp.momento.controller;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import gr.evansp.momento.AbstractIntegrationTest;
import gr.evansp.momento.model.UserProfile;
import gr.evansp.momento.repository.UserProfileRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Integration tests for {@link InternalUserController}, the gateway's identity lookup. */
@SpringBootTest
@AutoConfigureMockMvc
class TestInternalUserController extends AbstractIntegrationTest {

  private static final String RESOLVE_URI = "/internal/v1/users/resolve";

  @Autowired MockMvc mockMvc;

  @Autowired UserProfileRepository repository;

  @Test
  void testResolve_registeredUser() throws Exception {
    UserProfile user = repository.save(profile("https://accounts.google.com", "sub-1", "a@x.com"));

    mockMvc
        .perform(
            MockMvcRequestBuilders.get(RESOLVE_URI)
                .param("issuer", "https://accounts.google.com")
                .param("subject", "sub-1"))
        .andExpect(status().isOk())
        .andExpect(content().contentType(MediaType.APPLICATION_JSON))
        .andExpect(jsonPath("$.id").value(user.getId().toString()));
  }

  @Test
  void testResolve_sameSubjectOfAnotherIssuer_notFound() throws Exception {
    repository.save(profile("https://accounts.google.com", "sub-1", "a@x.com"));

    mockMvc
        .perform(
            MockMvcRequestBuilders.get(RESOLVE_URI)
                .param("issuer", "http://localhost:8180/realms/momento")
                .param("subject", "sub-1"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.messages['user.not.found']").exists());
  }

  @Test
  void testResolve_unregisteredUser_notFound() throws Exception {
    mockMvc
        .perform(
            MockMvcRequestBuilders.get(RESOLVE_URI)
                .param("issuer", "https://accounts.google.com")
                .param("subject", "nobody"))
        .andExpect(status().isNotFound());
  }

  private static UserProfile profile(String issuer, String subject, String email) {
    UserProfile profile = new UserProfile();
    profile.setIssuer(issuer);
    profile.setAuthenticationProviderId(subject);
    profile.setEmail(email);
    profile.setFirstName("First");
    profile.setLastName("Last");
    return profile;
  }
}
