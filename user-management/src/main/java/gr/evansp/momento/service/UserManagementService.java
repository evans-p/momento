package gr.evansp.momento.service;

import gr.evansp.momento.annotation.ValidPage;
import gr.evansp.momento.annotation.ValidPaging;
import gr.evansp.momento.annotation.ValidUpdateUserProfileDto;
import gr.evansp.momento.annotation.ValidUserId;
import gr.evansp.momento.dto.UpdateUserProfileDto;
import gr.evansp.momento.model.UserFollow;
import gr.evansp.momento.model.UserProfile;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** {@link Service} for managing users */
public interface UserManagementService {
  /**
   * Registers new user. Requires a jwt token as input to get the initial profile data from it, like
   * first name, last name, email, etc. First validates the given token. Then checks that the
   * token's auth provider does not already exist, and then creates and stores a new user.
   *
   * @param jwtToken jwtToken
   */
  UserProfile register(String jwtToken);

  /**
   * Gets {@link UserProfile} by user ID. Throws Exception if the userId is not valid, meaning does
   * not follow the UUID pattern, or the user is not found.
   *
   * @param userId userId
   * @return {@link UserProfile}
   */
  UserProfile getUser(@ValidUserId String userId);

  /**
   * Fetches the currently logged-in user. Said user is identified by the JWT token provided. Throw
   * an exception if he is non found.
   *
   * @param jwtToken jwtToken
   * @return {@link UserProfile}
   */
  UserProfile getLoggedInUser(String jwtToken);

  /**
   * Finds the internal id of the user registered with this identity. Used by the gateway to tell
   * the services who the caller is. Throws {@link
   * gr.evansp.momento.exception.ResourceNotFoundException} if no such user is registered.
   *
   * @param issuer the token's {@code iss}
   * @param subject the token's {@code sub}
   * @return the user id
   */
  UUID resolveUserId(String issuer, String subject);

  /**
   * Gets the {@link List} of users that the currently logged-in user follows.
   *
   * @param jwtToken jwtToken
   * @return {@link UserProfile}
   */
  List<UserFollow> getLoggedInUserFollows(
      String jwtToken, @ValidPage int page, @ValidPaging int pageSize);

  /**
   * Gets the {@link List} of users that the currently logged-in user is followed.
   *
   * @param jwtToken jwtToken
   * @return {@link UserProfile}
   */
  List<UserFollow> getLoggedInUserFollowed(
      String jwtToken, @ValidPage int page, @ValidPaging int pageSize);

  /**
   * Gets the {@link List} of users that the given user follows.
   *
   * @param userId userId
   * @param page page
   * @param pageSize pageSize
   * @return {@link List}
   */
  List<UserFollow> getFollows(
      @ValidUserId String userId, @ValidPage int page, @ValidPaging int pageSize);

  /**
   * Gets the {@link List} of users that follow the given user.
   *
   * @param userId userId
   * @param page page
   * @param pageSize pageSize
   * @return {@link List}
   */
  List<UserFollow> getFollowed(
      @ValidUserId String userId, @ValidPage int page, @ValidPaging int pageSize);

  /**
   * The currently loggedIn user follows the given user.
   *
   * @param jwtToken jwtToken
   * @param userId userId
   */
  UserFollow follow(String jwtToken, @ValidUserId String userId);

  /**
   * The currently loggedIn user unfollows the given user.
   *
   * @param jwtToken jwtToken
   * @param userId userId
   */
  void unfollow(String jwtToken, @ValidUserId String userId);

  /**
   * Updates the profile of the currently logged-in user.
   *
   * @param jwtToken jwtToken
   * @param profileDto {@link UpdateUserProfileDto}.
   * @return {@link UserProfile}
   */
  UserProfile updateProfile(
      String jwtToken, @ValidUpdateUserProfileDto UpdateUserProfileDto profileDto);
}
