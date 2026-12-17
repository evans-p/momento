package gr.evansp.momento.configuration;

import io.confluent.kafka.serializers.KafkaAvroSerializer;
import io.confluent.kafka.serializers.KafkaAvroSerializerConfig;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.MicrometerProducerListener;
import org.springframework.kafka.core.ProducerFactory;

@Configuration
public class KafkaAvroProducerConfiguration {

  private final String bootstrapServers;

  private final String schemaRegistryUrl;

  public KafkaAvroProducerConfiguration(
      @Value("${spring.kafka.bootstrap-servers}") String bootstrapServers,
      @Value("${spring.kafka.producer.properties.schema.registry.url}") String schemaRegistryUrl) {
    this.bootstrapServers = bootstrapServers;
    this.schemaRegistryUrl = schemaRegistryUrl;
  }

  /**
   * Producer factory. Spring Boot only instruments the factories it creates itself, so this one
   * registers the Kafka client metrics (kafka_producer_*) with Micrometer explicitly.
   *
   * @param meterRegistry meter registry, if metrics are enabled
   * @return producer factory
   */
  @Bean
  public ProducerFactory<String, Object> avroProducerFactory(
      ObjectProvider<MeterRegistry> meterRegistry) {
    Map<String, Object> config = new ConcurrentHashMap<>();
    config.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
    config.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
    config.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, KafkaAvroSerializer.class);
    config.put(KafkaAvroSerializerConfig.SCHEMA_REGISTRY_URL_CONFIG, schemaRegistryUrl);
    config.put(KafkaAvroSerializerConfig.AUTO_REGISTER_SCHEMAS, true);
    config.put(KafkaAvroSerializerConfig.USE_LATEST_VERSION, true);
    config.put(ProducerConfig.ACKS_CONFIG, "all");
    config.put(ProducerConfig.RETRIES_CONFIG, 3);
    config.put(ProducerConfig.LINGER_MS_CONFIG, 1);
    config.put(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, true);
    DefaultKafkaProducerFactory<String, Object> factory = new DefaultKafkaProducerFactory<>(config);
    meterRegistry.ifAvailable(
        registry -> factory.addListener(new MicrometerProducerListener<>(registry)));
    return factory;
  }

  /**
   * Kafka template with observation enabled: every send gets a producer span and metrics, and the
   * trace context travels in the record headers (W3C traceparent), so the consumer's span joins the
   * same trace.
   *
   * @param avroProducerFactory producer factory
   * @return kafka template
   */
  @Bean
  public KafkaTemplate<String, Object> avroKafkaTemplate(
      ProducerFactory<String, Object> avroProducerFactory) {
    KafkaTemplate<String, Object> template = new KafkaTemplate<>(avroProducerFactory);
    template.setObservationEnabled(true);
    return template;
  }
}
