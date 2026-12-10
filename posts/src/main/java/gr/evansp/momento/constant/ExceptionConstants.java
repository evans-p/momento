package gr.evansp.momento.constant;

/** Message keys of exceptions, resolved from {@code messages_*.properties}. */
public final class ExceptionConstants {
  public static final String POST_NOT_FOUND = "post.not.found";
  public static final String COMMENT_NOT_FOUND = "comment.not.found";
  public static final String RESOURCE_NOT_FOUND = "resource.not.found";
  public static final String CANNOT_PROCESS_REQUEST = "cannot.process.request";
  public static final String FAULTY_MESSAGE_BODY = "faulty.message.body";
  public static final String MEDIA_TYPE_NOT_SUPPORTED = "media.type.not.supported";
  public static final String METHOD_NOT_SUPPORTED = "method.not.supported";
  public static final String INTERNAL_SERVER_ERROR = "internal.server.error";
  public static final String AUTHORIZATION_HEADER_NOT_PRESENT = "authorization.header.not.present";
  public static final String PAYLOAD_TOO_LARGE = "payload.too.large";
  public static final String SERVICE_UNAVAILABLE = "service.unavailable";
  public static final String CONCURRENT_MODIFICATION = "concurrent.modification";

  private ExceptionConstants() {
    // EMPTY
  }
}
