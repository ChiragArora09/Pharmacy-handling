package com.health.common.events;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

// Switches on, in every service that has this module: the event codec, the four topics (and a dead-letter topic for
// each) and the rule for events that fail. A service needs no code for it, only the Kafka address in application.yml.
//
// Topics are created when the service starts, if they are missing. Six services asking for the same topic is fine.
// One partition and one copy: this is a single-broker setup for development.
//
// A consumer that throws is tried again a few times (app.events.retries, app.events.retry-interval-ms). After that the
// event is copied to <topic>.DLT and the consumer carries on with the next one, so one bad event never blocks the rest.
// An event that can never work (NonRetryableEventException) skips the retries.
@AutoConfiguration(after = KafkaAutoConfiguration.class)
public class CommonEventsAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public EventCodec eventCodec() {
        return new EventCodec();
    }

    @Bean
    public NewTopic refillDueTopic() {
        return TopicBuilder.name(Topics.REFILL_DUE).partitions(1).replicas(1).build();
    }

    @Bean
    public NewTopic fillStatusChangedTopic() {
        return TopicBuilder.name(Topics.FILL_STATUS_CHANGED).partitions(1).replicas(1).build();
    }

    // Compacted: Kafka keeps the latest event for each key, so a new availability-service can rebuild from the topic.
    @Bean
    public NewTopic stockUpdatedTopic() {
        return TopicBuilder.name(Topics.STOCK_UPDATED).partitions(1).replicas(1).compact().build();
    }

    @Bean
    public NewTopic pharmacyUpdatedTopic() {
        return TopicBuilder.name(Topics.PHARMACY_UPDATED).partitions(1).replicas(1).compact().build();
    }

    @Bean
    public NewTopic refillDueDeadLetterTopic() {
        return TopicBuilder.name(Topics.deadLetterOf(Topics.REFILL_DUE)).partitions(1).replicas(1).build();
    }

    @Bean
    public NewTopic fillStatusChangedDeadLetterTopic() {
        return TopicBuilder.name(Topics.deadLetterOf(Topics.FILL_STATUS_CHANGED)).partitions(1).replicas(1).build();
    }

    @Bean
    public NewTopic stockUpdatedDeadLetterTopic() {
        return TopicBuilder.name(Topics.deadLetterOf(Topics.STOCK_UPDATED)).partitions(1).replicas(1).build();
    }

    @Bean
    public NewTopic pharmacyUpdatedDeadLetterTopic() {
        return TopicBuilder.name(Topics.deadLetterOf(Topics.PHARMACY_UPDATED)).partitions(1).replicas(1).build();
    }

    // Spring Boot hands this handler to every @KafkaListener in the service.
    @Bean
    public DefaultErrorHandler eventErrorHandler(KafkaTemplate<String, String> template,
                                                 @Value("${app.events.retries:4}") long retries,
                                                 @Value("${app.events.retry-interval-ms:1000}") long intervalMs) {
        DefaultErrorHandler handler = new DefaultErrorHandler(new DeadLetterPublishingRecoverer(template),
                new FixedBackOff(intervalMs, retries));
        handler.addNotRetryableExceptions(NonRetryableEventException.class);
        return handler;
    }
}
