package gr.evansp.momento.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import gr.evansp.momento.configuration.MessagesConfiguration;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.i18n.SimpleLocaleContext;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.server.reactive.MockServerHttpResponse;
import org.springframework.web.server.ServerWebExchange;
import reactor.test.StepVerifier;
import tools.jackson.databind.json.JsonMapper;

/** Unit tests for {@link ErrorResponseWriter}. */
class TestErrorResponseWriter {

  private ErrorResponseWriter writer;
  private MockServerHttpResponse response;
  private ServerWebExchange exchange;

  @BeforeEach
  void setUp() {
    try (AnnotationConfigApplicationContext context =
        new AnnotationConfigApplicationContext(MessagesConfiguration.class)) {
      writer =
          new ErrorResponseWriter(
              context.getBean("messageSource", MessageSource.class), JsonMapper.builder().build());
    }
    response = new MockServerHttpResponse();
    exchange = mock(ServerWebExchange.class);
    when(exchange.getResponse()).thenReturn(response);
  }

  @Test
  void noLocale_writesEnglishJson_whateverTheServerLocale() {
    when(exchange.getLocaleContext()).thenReturn(new SimpleLocaleContext(null));
    Locale serverLocale = Locale.getDefault();
    Locale.setDefault(Locale.forLanguageTag("el"));
    try {
      StepVerifier.create(writer.write(exchange, HttpStatus.UNAUTHORIZED, "unauthorized"))
          .verifyComplete();
    } finally {
      Locale.setDefault(serverLocale);
    }

    assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
    assertEquals(MediaType.APPLICATION_JSON, response.getHeaders().getContentType());
    assertEquals(
        "{\"messages\":{\"unauthorized\":"
            + "\"Authentication is required, or the token is invalid or expired.\"}}",
        response.getBodyAsString().block());
  }

  @Test
  void committedResponse_leftUntouched() {
    when(exchange.getLocaleContext()).thenReturn(new SimpleLocaleContext(null));
    response.setStatusCode(HttpStatus.OK);
    response.setComplete().block();

    StepVerifier.create(writer.write(exchange, HttpStatus.UNAUTHORIZED, "unauthorized"))
        .verifyComplete();

    assertEquals(HttpStatus.OK, response.getStatusCode());
    assertNull(response.getHeaders().getContentType());
  }
}
