package gr.evansp.momento.exception;

import java.util.Map;
import lombok.Getter;

/**
 * A 4xx error returned by a downstream service (user-management or CDN). The handler returns the
 * same status and messages to the client, e.g. an invalid token or an invalid image.
 */
@Getter
public class RemoteServiceException extends RuntimeException {
  private final int status;
  private final transient Map<String, String> messages;

  public RemoteServiceException(int status, Map<String, String> messages) {
    super("Downstream service responded with status " + status);
    this.status = status;
    this.messages = Map.copyOf(messages);
  }
}
