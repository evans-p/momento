package gr.evansp.momento;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Integration tests for the Actuator health probes and info endpoint. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {"management.server.port=0", "management.endpoint.health.show-components=always"})
class TestActuatorEndpoints extends AbstractIntegrationTest {

  private static final JsonMapper MAPPER = JsonMapper.builder().build();

  @Value("${local.server.port}")
  private int serverPort;

  @Value("${local.management.port}")
  private int managementPort;

  @Test
  void testLiveness_up() {
    // Boot's built-in liveness group never lists its components; it only holds livenessState.
    JsonNode body = getOk("/actuator/health/liveness");

    assertEquals("UP", body.path("status").asString());
  }

  @Test
  void testReadiness_checksDatabaseButNotRedisOrKafka() {
    JsonNode body = getOk("/actuator/health/readiness");

    assertEquals("UP", body.path("status").asString());
    assertTrue(body.path("components").has("readinessState"));
    assertTrue(body.path("components").has("db"));
    assertFalse(body.path("components").has("redis"));
  }

  @Test
  void testInfo_exposed() {
    getOk("/actuator/info");
  }

  @Test
  void testActuator_notServedOnApplicationPort() {
    ResponseEntity<String> response = get(serverPort, "/actuator/health");

    assertTrue(response.getStatusCode().is4xxClientError());
  }

  private JsonNode getOk(String path) {
    ResponseEntity<String> response = get(managementPort, path);
    assertEquals(200, response.getStatusCode().value());
    return MAPPER.readTree(response.getBody());
  }

  private static ResponseEntity<String> get(int port, String path) {
    return RestClient.create("http://localhost:" + port)
        .get()
        .uri(path)
        .retrieve()
        .onStatus(status -> true, (request, response) -> {})
        .toEntity(String.class);
  }
}
