package gr.evansp.momento.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import gr.evansp.momento.beans.JwtTokenInfo;
import gr.evansp.momento.dto.UpdateUserProfileDto;
import gr.evansp.momento.exception.LogicException;
import gr.evansp.momento.exception.ResourceNotFoundException;
import gr.evansp.momento.model.UserFollow;
import gr.evansp.momento.model.UserProfile;
import gr.evansp.momento.repository.UserFollowRepository;
import gr.evansp.momento.repository.UserProfileRepository;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link UserManagementServiceImpl}, with mocked collaborators. They cover paths
 * that are hard to reach in the integration tests.
 */
class TestUserManagementServiceUnit {

  private static final String TOKEN = "token";

  private static final JwtTokenInfo TOKEN_INFO =
      new JwtTokenInfo(
          "https://issuer.test", "provider-id", "Vangelis", "Poulakis", "user@example.com", null);

  private JwtService jwtService;

  private UserProfileRepository repository;

  private UserFollowRepository userFollowRepository;

  private FollowProducerService followProducerService;

  private UserManagementServiceImpl service;

  private UserProfile currentUser;

  @BeforeEach
  void setUp() {
    jwtService = mock(JwtService.class);
    repository = mock(UserProfileRepository.class);
    userFollowRepository = mock(UserFollowRepository.class);
    followProducerService = mock(FollowProducerService.class);
    service =
        new UserManagementServiceImpl(
            jwtService, repository, userFollowRepository, followProducerService);

    currentUser = profile();
    when(jwtService.extractUserProfileInfo(TOKEN)).thenReturn(TOKEN_INFO);
    when(repository.findByIssuerAndAuthenticationProviderId(
            TOKEN_INFO.issuer(), TOKEN_INFO.authenticationProviderId()))
        .thenReturn(Optional.of(currentUser));
  }

  @Test
  void testRegister_emailAlreadyRegistered() {
    when(repository.findByIssuerAndAuthenticationProviderId(
            TOKEN_INFO.issuer(), TOKEN_INFO.authenticationProviderId()))
        .thenReturn(Optional.empty());
    when(repository.findByEmail(TOKEN_INFO.email())).thenReturn(Optional.of(profile()));

    LogicException exception = assertThrows(LogicException.class, () -> service.register(TOKEN));

    assertEquals("email.already.registered", exception.getMessage());
    assertArrayEquals(new Object[] {TOKEN_INFO.email()}, exception.getArgs());
    verify(repository, never()).save(any());
  }

  @Test
  void testFollow_userNotFound() {
    String userId = UUID.randomUUID().toString();
    when(repository.findById(UUID.fromString(userId))).thenReturn(Optional.empty());

    ResourceNotFoundException exception =
        assertThrows(ResourceNotFoundException.class, () -> service.follow(TOKEN, userId));

    assertEquals("user.not.found", exception.getMessage());
    assertArrayEquals(new Object[] {userId}, exception.getArgs());
  }

  @Test
  void testFollow_alreadyFollowing_returnsExistingFollow() {
    UserProfile followed = profile();
    UserFollow existing = new UserFollow();
    when(repository.findById(followed.getId())).thenReturn(Optional.of(followed));
    when(userFollowRepository.findByFollowsAndFollowed(currentUser, followed))
        .thenReturn(Optional.of(existing));

    assertSame(existing, service.follow(TOKEN, followed.getId().toString()));
    verify(followProducerService, never()).sendMessage(any());
  }

  @Test
  void testFollow_newFollow_publishesEvent() {
    UserProfile followed = profile();
    UserFollow saved = new UserFollow();
    when(repository.findById(followed.getId())).thenReturn(Optional.of(followed));
    when(userFollowRepository.findByFollowsAndFollowed(currentUser, followed))
        .thenReturn(Optional.empty());
    when(userFollowRepository.save(any(UserFollow.class))).thenReturn(saved);

    assertSame(saved, service.follow(TOKEN, followed.getId().toString()));
    verify(followProducerService).sendMessage(saved);
  }

  @Test
  void testUnfollow_userNotFound() {
    String userId = UUID.randomUUID().toString();
    when(repository.findById(UUID.fromString(userId))).thenReturn(Optional.empty());

    ResourceNotFoundException exception =
        assertThrows(ResourceNotFoundException.class, () -> service.unfollow(TOKEN, userId));

    assertEquals("user.not.found", exception.getMessage());
    assertArrayEquals(new Object[] {userId}, exception.getArgs());
  }

  @Test
  void testUpdateProfile_updatesAllFields() {
    OffsetDateTime before = OffsetDateTime.now().minusDays(1);
    currentUser.setUpdatedAt(before);
    when(repository.save(currentUser)).thenReturn(currentUser);

    UserProfile result =
        service.updateProfile(
            TOKEN, new UpdateUserProfileDto("New", "Name", "https://example.com/p.png"));

    assertEquals("New", result.getFirstName());
    assertEquals("Name", result.getLastName());
    assertEquals("https://example.com/p.png", result.getProfilePictureUrl());
    assertTrue(result.getUpdatedAt().isAfter(before));
  }

  @Test
  void testResolveUserId_registered() {
    assertEquals(
        currentUser.getId(),
        service.resolveUserId(TOKEN_INFO.issuer(), TOKEN_INFO.authenticationProviderId()));
  }

  @Test
  void testResolveUserId_sameSubjectOtherIssuer_notFound() {
    when(repository.findByIssuerAndAuthenticationProviderId(
            "https://other.test", TOKEN_INFO.authenticationProviderId()))
        .thenReturn(Optional.empty());

    ResourceNotFoundException exception =
        assertThrows(
            ResourceNotFoundException.class,
            () ->
                service.resolveUserId("https://other.test", TOKEN_INFO.authenticationProviderId()));

    assertEquals("user.not.found", exception.getMessage());
  }

  @Test
  void testRegister_storesIssuer() {
    when(repository.findByIssuerAndAuthenticationProviderId(
            TOKEN_INFO.issuer(), TOKEN_INFO.authenticationProviderId()))
        .thenReturn(Optional.empty());
    when(repository.findByEmail(TOKEN_INFO.email())).thenReturn(Optional.empty());
    when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

    UserProfile registered = service.register(TOKEN);

    assertEquals(TOKEN_INFO.issuer(), registered.getIssuer());
    assertEquals(TOKEN_INFO.authenticationProviderId(), registered.getAuthenticationProviderId());
  }

  private static UserProfile profile() {
    UserProfile profile = new UserProfile();
    profile.setId(UUID.randomUUID());
    return profile;
  }
}
