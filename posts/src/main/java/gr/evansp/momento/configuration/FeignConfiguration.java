package gr.evansp.momento.configuration;

import com.fasterxml.jackson.databind.ObjectMapper;
import feign.RequestInterceptor;
import feign.codec.ErrorDecoder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** Beans shared by all Feign clients. */
@Configuration
public class FeignConfiguration {

  @Bean
  ErrorDecoder remoteServiceErrorDecoder(ObjectMapper objectMapper) {
    return new RemoteServiceErrorDecoder(objectMapper);
  }

  /**
   * Forwards the caller's {@code Accept-Language} header, so errors returned by downstream services
   * are in the caller's language.
   *
   * @return interceptor
   */
  @Bean
  RequestInterceptor acceptLanguageForwardingInterceptor() {
    return template -> {
      if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
        String language = attrs.getRequest().getHeader(HttpHeaders.ACCEPT_LANGUAGE);
        if (language != null) {
          template.header(HttpHeaders.ACCEPT_LANGUAGE, language);
        }
      }
    };
  }
}
