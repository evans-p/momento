package gr.evansp.momento.exception;

/** Thrown when a post or comment does not exist. Mapped to 404. */
public class ResourceNotFoundException extends AbstractException {
  public ResourceNotFoundException(String message, Object[] args) {
    super(message, args);
  }
}
