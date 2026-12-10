package gr.evansp.momento.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import gr.evansp.momento.beans.ExceptionMessage;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Unit tests for {@link GlobalExceptionHandler}, for handlers the integration tests do not hit. */
class TestGlobalExceptionHandler {

  private static final String MESSAGE = "translated message";

  private GlobalExceptionHandler handler;

  @BeforeEach
  void setUp() {
    MessageSource messageSource = mock(MessageSource.class);
    when(messageSource.getMessage(anyString(), any(), any(Locale.class))).thenReturn(MESSAGE);
    handler = new GlobalExceptionHandler(messageSource);
  }

  @Test
  void testHandleMethodArgumentTypeMismatch() {
    assertResponse(
        handler.handleMethodArgumentTypeMismatch(
            mock(MethodArgumentTypeMismatchException.class), Locale.ENGLISH),
        HttpStatus.BAD_REQUEST,
        "cannot.process.request");
  }

  @Test
  void testHandleHttpRequestMethodNotSupported() {
    assertResponse(
        handler.handleHttpRequestMethodNotSupported(
            new HttpRequestMethodNotSupportedException("DELETE"), Locale.ENGLISH),
        HttpStatus.METHOD_NOT_ALLOWED,
        "method.not.supported");
  }

  @Test
  void testHandleGenericException() {
    assertResponse(
        handler.handleGenericException(new RuntimeException("boom"), Locale.ENGLISH),
        HttpStatus.INTERNAL_SERVER_ERROR,
        "internal.server.error");
  }

  private static void assertResponse(
      ResponseEntity<ExceptionMessage> response, HttpStatus status, String code) {
    assertEquals(status, response.getStatusCode());
    assertEquals(new ExceptionMessage(Map.of(code, MESSAGE)), response.getBody());
  }
}
