package gr.evansp.momento.dto;

/**
 * Response of user-management's internal identity lookup.
 *
 * @param id the internal user id
 */
public record ResolvedUserDto(String id) {}
