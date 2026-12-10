package gr.evansp.momento.exception;

import static gr.evansp.momento.constant.ExceptionConstants.AUTHORIZATION_HEADER_NOT_PRESENT;
import static gr.evansp.momento.constant.ExceptionConstants.CANNOT_PROCESS_REQUEST;
import static gr.evansp.momento.constant.ExceptionConstants.CONCURRENT_MODIFICATION;
import static gr.evansp.momento.constant.ExceptionConstants.FAULTY_MESSAGE_BODY;
import static gr.evansp.momento.constant.ExceptionConstants.INTERNAL_SERVER_ERROR;
import static gr.evansp.momento.constant.ExceptionConstants.MEDIA_TYPE_NOT_SUPPORTED;
import static gr.evansp.momento.constant.ExceptionConstants.METHOD_NOT_SUPPORTED;
import static gr.evansp.momento.constant.ExceptionConstants.PAYLOAD_TOO_LARGE;
import static gr.evansp.momento.constant.ExceptionConstants.RESOURCE_NOT_FOUND;
import static gr.evansp.momento.constant.ExceptionConstants.SERVICE_UNAVAILABLE;

import feign.FeignException;
import gr.evansp.momento.bean.ExceptionMessage;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** Maps exceptions to {@link ExceptionMessage} responses. */
@Slf4j
@ControllerAdvice
public class GlobalExceptionHandler {

  private final MessageSource messageSource;

  public GlobalExceptionHandler(MessageSource messageSource) {
    this.messageSource = messageSource;
  }

  @ExceptionHandler(NoResourceFoundException.class)
  public ResponseEntity<ExceptionMessage> handleNoResourceFound(
      NoResourceFoundException e, Locale locale) {
    return response(RESOURCE_NOT_FOUND, null, HttpStatus.NOT_FOUND, locale);
  }

  @ExceptionHandler(MethodArgumentTypeMismatchException.class)
  public ResponseEntity<ExceptionMessage> handleMethodArgumentTypeMismatch(
      MethodArgumentTypeMismatchException e, Locale locale) {
    return response(CANNOT_PROCESS_REQUEST, null, HttpStatus.BAD_REQUEST, locale);
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  public ResponseEntity<ExceptionMessage> handleHttpMessageNotReadable(
      HttpMessageNotReadableException e, Locale locale) {
    return response(FAULTY_MESSAGE_BODY, null, HttpStatus.BAD_REQUEST, locale);
  }

  @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
  public ResponseEntity<ExceptionMessage> handleHttpMediaTypeNotSupported(
      HttpMediaTypeNotSupportedException e, Locale locale) {
    return response(MEDIA_TYPE_NOT_SUPPORTED, null, HttpStatus.BAD_REQUEST, locale);
  }

  @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
  public ResponseEntity<ExceptionMessage> handleHttpRequestMethodNotSupported(
      HttpRequestMethodNotSupportedException e, Locale locale) {
    return response(METHOD_NOT_SUPPORTED, null, HttpStatus.METHOD_NOT_ALLOWED, locale);
  }

  @ExceptionHandler(MissingRequestHeaderException.class)
  public ResponseEntity<ExceptionMessage> handleMissingRequestHeader(
      MissingRequestHeaderException e, Locale locale) {
    return response(AUTHORIZATION_HEADER_NOT_PRESENT, null, HttpStatus.BAD_REQUEST, locale);
  }

  @ExceptionHandler(MaxUploadSizeExceededException.class)
  public ResponseEntity<ExceptionMessage> handleMaxUploadSizeExceeded(
      MaxUploadSizeExceededException e, Locale locale) {
    return response(PAYLOAD_TOO_LARGE, null, HttpStatus.PAYLOAD_TOO_LARGE, locale);
  }

  @ExceptionHandler(ResourceNotFoundException.class)
  public ResponseEntity<ExceptionMessage> handleResourceNotFound(
      ResourceNotFoundException e, Locale locale) {
    return response(e.getMessage(), e.getArgs(), HttpStatus.NOT_FOUND, locale);
  }

  @ExceptionHandler(ServiceUnavailableException.class)
  public ResponseEntity<ExceptionMessage> handleServiceUnavailable(
      ServiceUnavailableException e, Locale locale) {
    return response(e.getMessage(), e.getArgs(), HttpStatus.SERVICE_UNAVAILABLE, locale);
  }

  /** Passes a downstream 4xx error back to the client unchanged. */
  @ExceptionHandler(RemoteServiceException.class)
  public ResponseEntity<ExceptionMessage> handleRemoteService(RemoteServiceException e) {
    return ResponseEntity.status(e.getStatus()).body(new ExceptionMessage(e.getMessages()));
  }

  /** A downstream service couldn't be reached (connection refused, timeout). */
  @ExceptionHandler(FeignException.class)
  public ResponseEntity<ExceptionMessage> handleFeign(FeignException e, Locale locale) {
    log.warn("Downstream call failed: {}", e.getMessage());
    return response(SERVICE_UNAVAILABLE, null, HttpStatus.SERVICE_UNAVAILABLE, locale);
  }

  /** Two concurrent requests tried to create the same like. */
  @ExceptionHandler(DataIntegrityViolationException.class)
  public ResponseEntity<ExceptionMessage> handleDataIntegrityViolation(
      DataIntegrityViolationException e, Locale locale) {
    log.info("Data integrity violation: {}", e.getMostSpecificCause().getMessage());
    return response(CONCURRENT_MODIFICATION, null, HttpStatus.CONFLICT, locale);
  }

  /** Validation errors of service method parameters. */
  @ExceptionHandler(ConstraintViolationException.class)
  public ResponseEntity<ExceptionMessage> handleConstraintViolation(
      ConstraintViolationException e) {
    Map<String, String> messages =
        e.getConstraintViolations().stream()
            .collect(
                Collectors.toMap(
                    c -> stripBraces(c.getMessageTemplate()),
                    ConstraintViolation::getMessage,
                    (first, second) -> first));
    return new ResponseEntity<>(new ExceptionMessage(messages), HttpStatus.UNPROCESSABLE_ENTITY);
  }

  /** Validation errors of {@code @Valid} request bodies. */
  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<ExceptionMessage> handleMethodArgumentNotValid(
      MethodArgumentNotValidException e) {
    Map<String, String> messages =
        e.getBindingResult().getFieldErrors().stream()
            .collect(
                Collectors.toMap(
                    GlobalExceptionHandler::fieldErrorKey,
                    error -> String.valueOf(error.getDefaultMessage()),
                    (first, second) -> first));
    return new ResponseEntity<>(new ExceptionMessage(messages), HttpStatus.UNPROCESSABLE_ENTITY);
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<ExceptionMessage> handleGeneric(Exception e, Locale locale) {
    log.error("Internal server error.", e);
    return response(INTERNAL_SERVER_ERROR, null, HttpStatus.INTERNAL_SERVER_ERROR, locale);
  }

  private ResponseEntity<ExceptionMessage> response(
      String key, Object[] args, HttpStatus status, Locale locale) {
    String message = messageSource.getMessage(key, args, locale);
    return new ResponseEntity<>(new ExceptionMessage(Map.of(key, message)), status);
  }

  private static String fieldErrorKey(FieldError error) {
    if (error.contains(ConstraintViolation.class)) {
      return stripBraces(error.unwrap(ConstraintViolation.class).getMessageTemplate());
    }
    return error.getField();
  }

  private static String stripBraces(String template) {
    return template.replace("{", "").replace("}", "");
  }
}
