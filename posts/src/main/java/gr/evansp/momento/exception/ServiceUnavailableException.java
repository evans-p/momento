package gr.evansp.momento.exception;

/** Thrown when a downstream service fails or can't be reached. Mapped to 503. */
public class ServiceUnavailableException extends AbstractException {
  public ServiceUnavailableException(String message, Object[] args) {
    super(message, args);
  }
}
