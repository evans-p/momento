package gr.evansp.momento.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import gr.evansp.momento.bean.ExceptionMessage;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** Unit tests for {@link GlobalExceptionHandler}. */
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
  void testHandleNoResourceFoundException() {
    assertResponse(
        handler.handleNoResourceFoundException(
            mock(NoResourceFoundException.class), Locale.ENGLISH),
        HttpStatus.BAD_REQUEST,
        "resource.not.found");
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
  void testHandleMaxUploadSizeExceeded() {
    assertResponse(
        handler.handleMaxUploadSizeExceeded(new MaxUploadSizeExceededException(1L), Locale.ENGLISH),
        HttpStatus.PAYLOAD_TOO_LARGE,
        "payload.too.large");
  }

  @Test
  void testHandleHttpMessageNotReadable() {
    assertResponse(
        handler.handleHttpMessageNotReadable(
            mock(HttpMessageNotReadableException.class), Locale.ENGLISH),
        HttpStatus.BAD_REQUEST,
        "faulty.message.body");
  }

  @Test
  void testHandleHttpMediaTypeNotSupported() {
    assertResponse(
        handler.handleHttpMediaTypeNotSupported(
            new HttpMediaTypeNotSupportedException("unsupported"), Locale.ENGLISH),
        HttpStatus.BAD_REQUEST,
        "media.type.not.supported");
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
  void testHandleInternalServiceException() {
    assertResponse(
        handler.handleInternalServiceException(
            new InternalServiceException("file.process.failed", null), Locale.ENGLISH),
        HttpStatus.INTERNAL_SERVER_ERROR,
        "file.process.failed");
  }

  @Test
  void testHandleResourceNotFoundException() {
    assertResponse(
        handler.handleResourceNotFoundException(
            new ResourceNotFoundException("file.not.found", new Object[] {"a.png"}),
            Locale.ENGLISH),
        HttpStatus.NOT_FOUND,
        "file.not.found");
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
