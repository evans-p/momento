package gr.evansp.momento.configuration;

import static gr.evansp.momento.constant.ExceptionConstants.SERVICE_UNAVAILABLE;

import feign.Response;
import feign.codec.ErrorDecoder;
import gr.evansp.momento.bean.ExceptionMessage;
import gr.evansp.momento.exception.RemoteServiceException;
import gr.evansp.momento.exception.ServiceUnavailableException;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.ObjectMapper;

/**
 * Turns error responses of downstream services into exceptions.
 *
 * <ul>
 *   <li>A 4xx response with a Momento {@link ExceptionMessage} body becomes a {@link
 *       RemoteServiceException}, so the client sees the original status and messages.
 *   <li>A 5xx response, or one without a readable body, becomes a {@link
 *       ServiceUnavailableException} (503).
 * </ul>
 */
@Slf4j
public class RemoteServiceErrorDecoder implements ErrorDecoder {

  private final ObjectMapper objectMapper;

  public RemoteServiceErrorDecoder(ObjectMapper objectMapper) {
    this.objectMapper = objectMapper.rebuild().build();
  }

  @Override
  public Exception decode(String methodKey, Response response) {
    int status = response.status();
    Map<String, String> messages = readMessages(response);
    if (status >= 500 || messages.isEmpty()) {
      log.warn("decode: {} failed with status {}.", methodKey, status);
      return new ServiceUnavailableException(SERVICE_UNAVAILABLE, null);
    }
    return new RemoteServiceException(status, messages);
  }

  private Map<String, String> readMessages(Response response) {
    if (response.body() == null) {
      return Map.of();
    }
    try (InputStream body = response.body().asInputStream()) {
      return objectMapper.readValue(body, ExceptionMessage.class).messages();
    } catch (IOException | RuntimeException e) {
      log.warn("readMessages: unreadable error body: {}", e.getMessage());
      return Map.of();
    }
  }
}
