package gr.evansp.momento.filter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gr.evansp.momento.configuration.GatewayProperties;
import gr.evansp.momento.service.UserIdResolverService;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.cloud.gateway.filter.RouteToRequestUrlFilter;
import org.springframework.core.Ordered;

/** The identity filter must run before routing, and before the per-route rate limiter. */
class TestFilterOrder {

  @Test
  void identityFilter_runsEarly() {
    IdentityPropagationFilter filter =
        new IdentityPropagationFilter(
            Mockito.mock(UserIdResolverService.class),
            new GatewayProperties(
                List.of(
                    new GatewayProperties.Issuer(
                        "test", true, "https://issuer.test", "http://keys", List.of("a"), true)),
                new GatewayProperties.Identity(
                    "claim", "http://um", Duration.ofSeconds(1), Duration.ofHours(1)),
                new GatewayProperties.Cors(null, Duration.ofHours(1))));

    assertEquals(Ordered.HIGHEST_PRECEDENCE + 100, filter.getOrder());
    assertTrue(filter.getOrder() < RouteToRequestUrlFilter.ROUTE_TO_URL_FILTER_ORDER);
  }
}
