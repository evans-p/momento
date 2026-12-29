package gr.evansp.momento.dto;

/**
 * Result of the gateway's identity lookup.
 *
 * @param id the internal user id
 */
public record ResolvedUserDto(String id) {}
