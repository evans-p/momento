package gr.evansp.momento.configuration;

import static gr.evansp.momento.constant.ExceptionConstants.SERVICE_UNAVAILABLE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import com.fasterxml.jackson.databind.ObjectMapper;
import feign.Request;
import feign.Response;
import gr.evansp.momento.exception.RemoteServiceException;
import gr.evansp.momento.exception.ServiceUnavailableException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link RemoteServiceErrorDecoder}. */
class TestRemoteServiceErrorDecoder {

  private final RemoteServiceErrorDecoder decoder =
      new RemoteServiceErrorDecoder(new ObjectMapper());

  private static Response response(int status, String body) {
    Request request =
        Request.create(
            Request.HttpMethod.GET, "http://localhost/users/v1/", Map.of(), null, null, null);
    Response.Builder builder = Response.builder().status(status).request(request).headers(Map.of());
    if (body != null) {
      builder.body(body, StandardCharsets.UTF_8);
    }
    return builder.build();
  }

  @Test
  void testDecode_clientErrorWithMessages_isPassedThrough() {
    Exception e =
        decoder.decode(
            "UserManagementClient#getLoggedInUser(String)",
            response(400, "{\"messages\":{\"invalid.token\":\"Invalid Token.\"}}"));

    RemoteServiceException remote = assertInstanceOf(RemoteServiceException.class, e);
    assertEquals(400, remote.getStatus());
    assertEquals(Map.of("invalid.token", "Invalid Token."), remote.getMessages());
  }

  @Test
  void testDecode_unprocessableEntity_isPassedThrough() {
    Exception e =
        decoder.decode(
            "CdnClient#upload(MultipartFile)",
            response(422, "{\"messages\":{\"invalid.file.content\":\"Invalid file content.\"}}"));

    assertEquals(422, assertInstanceOf(RemoteServiceException.class, e).getStatus());
  }

  @Test
  void testDecode_serverError_isServiceUnavailable() {
    Exception e =
        decoder.decode(
            "key", response(500, "{\"messages\":{\"internal.server.error\":\"Error.\"}}"));

    assertEquals(
        SERVICE_UNAVAILABLE, assertInstanceOf(ServiceUnavailableException.class, e).getMessage());
  }

  @Test
  void testDecode_unreadableBody_isServiceUnavailable() {
    assertInstanceOf(
        ServiceUnavailableException.class, decoder.decode("key", response(404, "<html/>")));
  }

  @Test
  void testDecode_noBody_isServiceUnavailable() {
    assertInstanceOf(ServiceUnavailableException.class, decoder.decode("key", response(401, null)));
  }
}
