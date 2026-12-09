package gr.evansp.momento.exception;

import java.util.Optional;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** Abstract Exception. To be extended by all application Exceptions. */
@Getter
@AllArgsConstructor
abstract class AbstractException extends RuntimeException {
  /** Message code. */
  final String message;

  /** Arguments for message. */
  final Object[] args;

  /**
   * Constructor preserving the original cause.
   *
   * @param message message code.
   * @param args arguments for message.
   * @param cause original cause.
   */
  AbstractException(String message, Object[] args, Throwable cause) {
    super(message, cause);
    this.message = message;
    this.args = Optional.ofNullable(args).map(Object[]::clone).orElse(null);
  }
}
