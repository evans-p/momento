package gr.evansp.momento.bean;

import java.util.Map;

/**
 * Error response body, shared by all Momento services.
 *
 * @param messages error keys mapped to localized messages
 */
public record ExceptionMessage(Map<String, String> messages) {

  public ExceptionMessage(Map<String, String> messages) {
    this.messages = Map.copyOf(messages);
  }
}
