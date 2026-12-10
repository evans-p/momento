package gr.evansp.momento.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import gr.evansp.momento.avro.UserFollowAvro;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.support.Acknowledgment;

/** Unit tests for {@link FollowConsumerServiceImpl}. */
class TestFollowConsumerService {

  private final FollowConsumerServiceImpl service = new FollowConsumerServiceImpl();

  /** The record is acknowledged, so the offset gets committed. */
  @Test
  void testConsumeUserFollow_acknowledges() {
    Acknowledgment acknowledgment = mock(Acknowledgment.class);

    service.consumeUserFollow(follow(), 0, 1L, 2L, "key", acknowledgment);

    verify(acknowledgment).acknowledge();
  }

  /** A failure while acknowledging is logged, not propagated to the listener container. */
  @Test
  void testConsumeUserFollow_acknowledgeFails() {
    Acknowledgment acknowledgment = mock(Acknowledgment.class);
    doThrow(new IllegalStateException("commit failed")).when(acknowledgment).acknowledge();

    assertDoesNotThrow(() -> service.consumeUserFollow(follow(), 0, 1L, 2L, "key", acknowledgment));
  }

  private static UserFollowAvro follow() {
    return UserFollowAvro.newBuilder()
        .setFollows("follows-id")
        .setFollowed("followed-id")
        .setDate(LocalDate.of(2026, 1, 1))
        .build();
  }
}
