package gr.evansp.momento;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.reactive.server.WebTestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Actuator health probes, info and Prometheus endpoints, on the management port only. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "management.server.port=0",
      "management.endpoint.health.show-components=always",
      // Spring Boot tests switch metrics export off by default.
      "management.prometheus.metrics.export.enabled=true"
    })
class TestActuatorEndpoints extends AbstractIntegrationTest {

  private static final JsonMapper MAPPER = JsonMapper.builder().build();

  @Value("${local.management.port}")
  private int managementPort;

  @Value("${spring.application.name}")
  private String applicationName;

  @Test
  void liveness_up() {
    assertEquals("UP", getOk("/actuator/health/liveness").path("status").asString());
  }

  @Test
  void readiness_checksTheProcessOnly() {
    JsonNode body = getOk("/actuator/health/readiness");

    assertEquals("UP", body.path("status").asString());
    assertEquals(1, body.path("components").size());
    assertTrue(body.path("components").has("readinessState"));
  }

  @Test
  void info_exposed() {
    getOk("/actuator/info");
  }

  @Test
  void prometheus_exposedAndTaggedWithServiceName() {
    String body =
        management()
            .get()
            .uri("/actuator/prometheus")
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult()
            .getResponseBody();

    assertTrue(
        body.contains("jvm_memory_used_bytes{application=\"" + applicationName + "\""),
        "metrics must carry the service name as the application tag");
  }

  private JsonNode getOk(String path) {
    String body =
        management()
            .get()
            .uri(path)
            .exchange()
            .expectStatus()
            .isOk()
            .expectBody(String.class)
            .returnResult()
            .getResponseBody();
    return MAPPER.readTree(body);
  }

  private WebTestClient management() {
    return WebTestClient.bindToServer().baseUrl("http://localhost:" + managementPort).build();
  }
}
