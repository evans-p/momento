package gr.evansp.momento.configuration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

/** HTTP clients of the gateway's own calls (not the proxied traffic). */
@Configuration
public class WebClientConfiguration {

  /**
   * Client for user-management's internal endpoints. Built from Boot's builder, so calls are traced
   * and measured like every other HTTP client.
   */
  @Bean
  WebClient userManagementWebClient(WebClient.Builder builder, GatewayProperties properties) {
    return builder.baseUrl(properties.identity().userManagementUrl()).build();
  }
}
