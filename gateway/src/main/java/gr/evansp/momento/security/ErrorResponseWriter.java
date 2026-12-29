package gr.evansp.momento.security;

import gr.evansp.momento.bean.ExceptionMessage;
import java.util.Locale;
import java.util.Map;
import org.springframework.context.MessageSource;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import tools.jackson.databind.json.JsonMapper;

/**
 * Writes the errors the gateway answers itself in the format every Momento service uses: {@code
 * {"messages": {"<key>": "<localized message>"}}}, localized from {@code Accept-Language}.
 */
@Component
public class ErrorResponseWriter {

  private final MessageSource messageSource;
  private final JsonMapper jsonMapper;

  public ErrorResponseWriter(MessageSource messageSource, JsonMapper jsonMapper) {
    this.messageSource = messageSource;
    this.jsonMapper = jsonMapper;
  }

  /**
   * Completes the exchange with the given status and a single localized message.
   *
   * @param exchange the current exchange
   * @param status response status
   * @param messageKey key in messages_*.properties
   * @return completion of the write
   */
  public Mono<Void> write(ServerWebExchange exchange, HttpStatus status, String messageKey) {
    ServerHttpResponse response = exchange.getResponse();
    if (response.isCommitted()) {
      return Mono.empty();
    }
    Locale locale = exchange.getLocaleContext().getLocale();
    String message =
        messageSource.getMessage(messageKey, null, locale == null ? Locale.ENGLISH : locale);
    byte[] body = jsonMapper.writeValueAsBytes(new ExceptionMessage(Map.of(messageKey, message)));

    response.setStatusCode(status);
    response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
    DataBuffer buffer = response.bufferFactory().wrap(body);
    return response.writeWith(Mono.just(buffer));
  }
}
