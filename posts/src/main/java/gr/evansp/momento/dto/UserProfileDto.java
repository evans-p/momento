package gr.evansp.momento.dto;

/**
 * User profile returned by the user-management service. Only the fields the Posts service needs are
 * mapped; the rest are ignored.
 *
 * @param id user id
 * @param firstName first name
 * @param lastName last name
 * @param profilePictureUrl profile picture URL
 */
public record UserProfileDto(
    String id, String firstName, String lastName, String profilePictureUrl) {}
