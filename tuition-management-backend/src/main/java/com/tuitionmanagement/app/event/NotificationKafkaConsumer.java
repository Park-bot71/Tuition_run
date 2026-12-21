package com.tuitionmanagement.app.event;

import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.kafka.enabled", havingValue = "true")
@RequiredArgsConstructor
public class NotificationKafkaConsumer {

    private final DomainEventProcessor eventProcessor;

    @KafkaListener(
            topics = "${app.kafka.topics.domain-events:tuition.domain.events}",
            groupId = DomainEventProcessor.NOTIFICATION_CONSUMER_GROUP,
            concurrency = "${app.kafka.consumer.notification-concurrency:3}"
    )
    public void onEvent(ConsumerRecord<String, String> record, Acknowledgment acknowledgment) {
        eventProcessor.processForNotifications(record.value(), record.topic(), record.partition(), record.offset());
        acknowledgment.acknowledge();
    }
}
