package gr.evansp.momento.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import gr.evansp.momento.bean.ExceptionMessage;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.MessageSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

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
  void testHandleHttpMediaTypeNotSupported() {
    assertResponse(
        handler.handleHttpMediaTypeNotSupported(
            new HttpMediaTypeNotSupportedException("text/plain"), Locale.ENGLISH),
        HttpStatus.BAD_REQUEST,
        "media.type.not.supported");
  }

  @Test
  void testHandleMaxUploadSizeExceeded() {
    assertResponse(
        handler.handleMaxUploadSizeExceeded(
            new MaxUploadSizeExceededException(1024), Locale.ENGLISH),
        HttpStatus.PAYLOAD_TOO_LARGE,
        "payload.too.large");
  }

  @Test
  void testHandleServiceUnavailable() {
    assertResponse(
        handler.handleServiceUnavailable(
            new ServiceUnavailableException("service.unavailable", null), Locale.ENGLISH),
        HttpStatus.SERVICE_UNAVAILABLE,
        "service.unavailable");
  }

  @Test
  void testHandleDataIntegrityViolation() {
    assertResponse(
        handler.handleDataIntegrityViolation(
            new DataIntegrityViolationException("duplicate key"), Locale.ENGLISH),
        HttpStatus.CONFLICT,
        "concurrent.modification");
  }

  @Test
  void testHandleGeneric() {
    assertResponse(
        handler.handleGeneric(new RuntimeException("boom"), Locale.ENGLISH),
        HttpStatus.INTERNAL_SERVER_ERROR,
        "internal.server.error");
  }

  @Test
  void testHandleConstraintViolation_duplicateKeysKeepOneMessage() {
    ConstraintViolation<?> first = violation("{invalid.post.id}", "message");
    ConstraintViolation<?> second = violation("{invalid.post.id}", "message");

    ResponseEntity<ExceptionMessage> response =
        handler.handleConstraintViolation(
            new ConstraintViolationException(new LinkedHashSet<>(List.of(first, second))));

    assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, response.getStatusCode());
    assertEquals(new ExceptionMessage(Map.of("invalid.post.id", "message")), response.getBody());
  }

  @Test
  void testHandleMethodArgumentNotValid_plainFieldErrorsKeyedByFieldKeepFirstMessage() {
    BindingResult bindingResult = mock(BindingResult.class);
    when(bindingResult.getFieldErrors())
        .thenReturn(
            List.of(
                new FieldError("dto", "content", "first"),
                new FieldError("dto", "content", "second")));
    MethodArgumentNotValidException e = mock(MethodArgumentNotValidException.class);
    when(e.getBindingResult()).thenReturn(bindingResult);

    ResponseEntity<ExceptionMessage> response = handler.handleMethodArgumentNotValid(e);

    assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, response.getStatusCode());
    assertEquals(new ExceptionMessage(Map.of("content", "first")), response.getBody());
  }

  private static ConstraintViolation<?> violation(String template, String message) {
    ConstraintViolation<?> violation = mock(ConstraintViolation.class);
    when(violation.getMessageTemplate()).thenReturn(template);
    when(violation.getMessage()).thenReturn(message);
    return violation;
  }

  private static void assertResponse(
      ResponseEntity<ExceptionMessage> response, HttpStatus status, String code) {
    assertEquals(status, response.getStatusCode());
    assertEquals(new ExceptionMessage(Map.of(code, MESSAGE)), response.getBody());
  }
}
