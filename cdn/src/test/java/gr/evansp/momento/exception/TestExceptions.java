package gr.evansp.momento.exception;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

/** Unit tests for the application exceptions. */
class TestExceptions {

  /** The arguments are copied and the cause is preserved. */
  @Test
  void testInternalServiceException_withCause() {
    Object[] args = {"a", 1};
    Exception cause = new IllegalStateException("cause");

    InternalServiceException exception = new InternalServiceException("code", args, cause);

    assertEquals("code", exception.getMessage());
    assertArrayEquals(args, exception.getArgs());
    assertNotSame(args, exception.getArgs());
    assertSame(cause, exception.getCause());
  }

  /** Null arguments stay null. */
  @Test
  void testInternalServiceException_withCauseAndNullArgs() {
    InternalServiceException exception =
        new InternalServiceException("code", null, new IllegalStateException());

    assertNull(exception.getArgs());
  }
}
