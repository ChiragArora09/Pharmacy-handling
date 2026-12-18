package com.health.availabilityservice.index;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.PartitionInfo;
import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

// Replays a topic with a plain Kafka consumer of its own. It joins no consumer group and commits nothing, so it never
// disturbs the live listeners: it only reads from the beginning up to the end offsets it saw when it started.
@Component
public class KafkaTopicReplayer implements TopicReplayer {

    private static final String STRING_DESERIALIZER = "org.apache.kafka.common.serialization.StringDeserializer";

    private final String bootstrapServers;
    private final long timeoutSeconds;

    public KafkaTopicReplayer(@Value("${spring.kafka.bootstrap-servers}") String bootstrapServers,
                              @Value("${app.availability.rebuild-timeout-seconds:60}") long timeoutSeconds) {
        this.bootstrapServers = bootstrapServers;
        this.timeoutSeconds = timeoutSeconds;
    }

    @Override
    public void replay(String topic, Consumer<String> handler) {
        Map<String, Object> config = new HashMap<>();
        config.put("bootstrap.servers", bootstrapServers);
        config.put("group.id", "availability-service-rebuild");
        config.put("enable.auto.commit", "false");
        config.put("key.deserializer", STRING_DESERIALIZER);
        config.put("value.deserializer", STRING_DESERIALIZER);
        config.put("default.api.timeout.ms", "10000");

        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(config)) {
            List<PartitionInfo> infos = consumer.partitionsFor(topic);
            if (infos == null || infos.isEmpty()) {
                return;
            }
            List<TopicPartition> partitions = new ArrayList<>();
            for (PartitionInfo info : infos) {
                partitions.add(new TopicPartition(info.topic(), info.partition()));
            }
            consumer.assign(partitions);
            consumer.seekToBeginning(partitions);
            Map<TopicPartition, Long> ends = consumer.endOffsets(partitions);

            long deadline = System.currentTimeMillis() + timeoutSeconds * 1000;
            while (!reachedTheEnd(consumer, partitions, ends)) {
                if (System.currentTimeMillis() > deadline) {
                    throw new IllegalStateException("Reading " + topic + " took longer than " + timeoutSeconds + " seconds");
                }
                ConsumerRecords<String, String> records = consumer.poll(Duration.ofMillis(500));
                for (ConsumerRecord<String, String> record : records) {
                    // A null value is a delete marker on a compacted topic. There is nothing to apply.
                    if (record.value() != null) {
                        handler.accept(record.value());
                    }
                }
            }
        }
    }

    private static boolean reachedTheEnd(KafkaConsumer<String, String> consumer, List<TopicPartition> partitions,
                                         Map<TopicPartition, Long> ends) {
        for (TopicPartition partition : partitions) {
            if (consumer.position(partition) < ends.get(partition)) {
                return false;
            }
        }
        return true;
    }
}
