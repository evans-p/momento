package gr.evansp.momento;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Entry point of the API gateway: the single public entry point of Momento. It validates tokens,
 * propagates the caller's identity to the services, rate limits and routes requests.
 */
@ConfigurationPropertiesScan
@SpringBootApplication
public class MomentoGateway {

  public static void main(String[] args) {
    SpringApplication.run(MomentoGateway.class, args);
  }
}
