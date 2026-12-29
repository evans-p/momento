package gr.evansp.momento.beans;

import com.auth0.jwt.JWT;

/**
 * The extracted info from a {@link JWT} token.
 *
 * @param issuer the token's issuer ({@code iss}); together with the subject it identifies the user
 * @param authenticationProviderId the token's subject ({@code sub})
 * @param firstName firstName
 * @param lastName lastName
 * @param email email
 * @param profilePictureUrl profilePictureUrl
 */
public record JwtTokenInfo(
    String issuer,
    String authenticationProviderId,
    String firstName,
    String lastName,
    String email,
    String profilePictureUrl) {}
