package gr.evansp.momento.beans;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * record to be returned when an {@link Exception} occurs.
 *
 * @param messages messages
 */
public record ExceptionMessage(Map<String, String> messages) {

  /** Stores an unmodifiable copy, preserving the iteration order of the supplied map. */
  public ExceptionMessage {
    messages = Collections.unmodifiableMap(new LinkedHashMap<>(messages));
  }
}
