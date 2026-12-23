package com.tuitionmanagement.app.event;

import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

@Component
@ConditionalOnProperty(name = "app.kafka.enabled", havingValue = "true")
@RequiredArgsConstructor
public class DeadLetterKafkaConsumer {

    private final DomainEventProcessor eventProcessor;

    @KafkaListener(
            topics = "${app.kafka.topics.domain-events-dlt:tuition.domain.events.dlt}",
            groupId = DomainEventProcessor.DLT_CONSUMER_GROUP
    )
    public void onDeadLetter(ConsumerRecord<String, String> record, Acknowledgment acknowledgment) {
        String reason = "Routed to DLT";
        Header header = record.headers().lastHeader("kafka_dlt-exception-message");
        if (header != null && header.value() != null) {
            reason = new String(header.value(), StandardCharsets.UTF_8);
        }
        eventProcessor.recordDeadLetter(record.value(), record.topic(), record.partition(), record.offset(), reason);
        acknowledgment.acknowledge();
    }
}
