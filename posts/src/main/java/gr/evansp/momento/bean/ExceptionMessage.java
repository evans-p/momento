package gr.evansp.momento.bean;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Map;

/**
 * Error response body, shared by all Momento services.
 *
 * @param messages error keys mapped to localized messages
 */
@Schema(
    name = "ExceptionMessage",
    description = "Error response containing validation or processing error messages")
public record ExceptionMessage(
    @Schema(
            description = "Map of error keys to localized error messages",
            example = "{\"post.not.found\": \"Post not found.\"}")
        Map<String, String> messages) {

  public ExceptionMessage(Map<String, String> messages) {
    this.messages = Map.copyOf(messages);
  }
}
