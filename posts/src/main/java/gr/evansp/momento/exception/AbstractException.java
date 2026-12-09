package gr.evansp.momento.exception;

import lombok.Getter;

/** Base class for exceptions carrying a message key and its arguments. */
@Getter
abstract class AbstractException extends RuntimeException {
  private final String message;
  private final transient Object[] args;

  AbstractException(String message, Object[] args) {
    super(message);
    this.message = message;
    this.args = args == null ? new Object[0] : args.clone();
  }

  public Object[] getArgs() {
    return args.clone();
  }
}
