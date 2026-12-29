package gr.evansp.momento.constant;

import java.util.List;

/** Headers the gateway sets on requests it forwards to the services. */
public final class GatewayHeaders {

  /** The caller's internal (user-management) user id. */
  public static final String USER_ID = "X-User-Id";

  /** The {@code sub} claim of the caller's token. */
  public static final String USER_SUB = "X-User-Sub";

  /** The {@code iss} claim of the caller's token. */
  public static final String USER_ISSUER = "X-User-Issuer";

  /** Correlation id of the request, generated when the client doesn't send one. */
  public static final String REQUEST_ID = "X-Request-Id";

  /**
   * Identity headers that only the gateway may set. They are removed from every incoming request,
   * so a client can never choose its own identity.
   */
  public static final List<String> IDENTITY_HEADERS = List.of(USER_ID, USER_SUB, USER_ISSUER);

  private GatewayHeaders() {}
}
