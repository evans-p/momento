package gr.evansp.momento.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import gr.evansp.momento.model.UserFollow;
import gr.evansp.momento.model.UserProfile;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

/**
 * Unit tests for {@link FollowProducerServiceImpl}. The send outcome is only visible in the log.
 */
@ExtendWith(OutputCaptureExtension.class)
class TestFollowProducerService {

  private static final String TOPIC = "follows";

  private KafkaTemplate<String, Object> kafkaTemplate;

  private FollowProducerServiceImpl service;

  @BeforeEach
  @SuppressWarnings("unchecked")
  void setUp() {
    kafkaTemplate = mock(KafkaTemplate.class);
    service = new FollowProducerServiceImpl(TOPIC, kafkaTemplate);
  }

  @Test
  void testSendMessage_success(CapturedOutput output) {
    RecordMetadata metadata = new RecordMetadata(new TopicPartition(TOPIC, 0), 42L, 0, 0L, 0, 0);
    SendResult<String, Object> result =
        new SendResult<>(new ProducerRecord<>(TOPIC, "key", "value"), metadata);
    when(kafkaTemplate.send(eq(TOPIC), any(String.class), any()))
        .thenReturn(CompletableFuture.completedFuture(result));

    service.sendMessage(follow());

    assertThat(output).contains("Sent Avro message").contains("offset=[42]");
    assertThat(output).doesNotContain("Unable to send Avro message");
  }

  @Test
  void testSendMessage_failure(CapturedOutput output) {
    when(kafkaTemplate.send(eq(TOPIC), any(String.class), any()))
        .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("broker down")));

    service.sendMessage(follow());

    assertThat(output).contains("Unable to send Avro message").contains("broker down");
    assertThat(output).doesNotContain("Sent Avro message");
  }

  private static UserFollow follow() {
    UserProfile follows = new UserProfile();
    follows.setId(UUID.randomUUID());
    UserProfile followed = new UserProfile();
    followed.setId(UUID.randomUUID());

    UserFollow follow = new UserFollow();
    follow.setId(UUID.randomUUID());
    follow.setFollows(follows);
    follow.setFollowed(followed);
    return follow;
  }
}
