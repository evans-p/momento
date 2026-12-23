package gr.evansp.momento.constant;

/** Message keys of the errors the gateway answers itself (messages_*.properties). */
public final class ExceptionConstants {

  /** 401: no token on a protected route, or an invalid, expired or untrusted token. */
  public static final String UNAUTHORIZED = "unauthorized";

  /** 403: authenticated but not allowed. */
  public static final String ACCESS_DENIED = "access.denied";

  private ExceptionConstants() {}
}
