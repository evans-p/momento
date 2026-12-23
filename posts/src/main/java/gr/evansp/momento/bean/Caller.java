package gr.evansp.momento.bean;

/**
 * Who is calling, as received from the gateway.
 *
 * @param userId the {@code X-User-Id} header: the caller's internal user id, set by the gateway
 *     after validating the token. Absent when the gateway couldn't resolve it
 * @param authorization the {@code Authorization} header, used to resolve the user through
 *     user-management when {@code userId} is absent
 */
public record Caller(String userId, String authorization) {}
