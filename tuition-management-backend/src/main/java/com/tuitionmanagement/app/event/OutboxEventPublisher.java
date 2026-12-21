package com.tuitionmanagement.app.event;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuitionmanagement.app.domain.entity.OutboxEvent;
import com.tuitionmanagement.app.domain.enums.DomainEventType;
import com.tuitionmanagement.app.domain.enums.OutboxStatus;
import com.tuitionmanagement.app.repository.OutboxEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class OutboxEventPublisher {

    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    @Transactional(propagation = Propagation.REQUIRED)
    public OutboxEvent publish(
            DomainEventType eventType,
            String aggregateType,
            String aggregateId,
            String partitionKey,
            Map<String, Object> payload
    ) {
        Instant now = Instant.now(clock);
        String eventId = UUID.randomUUID().toString();
        DomainEventEnvelope envelope = new DomainEventEnvelope(
                eventId,
                eventType.name(),
                aggregateType,
                aggregateId,
                partitionKey,
                now,
                payload
        );

        String json;
        try {
            json = objectMapper.writeValueAsString(envelope);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize domain event " + eventType, exception);
        }

        OutboxEvent event = new OutboxEvent();
        event.setEventId(eventId);
        event.setEventType(eventType.name());
        event.setAggregateType(aggregateType);
        event.setAggregateId(aggregateId);
        event.setPartitionKey(partitionKey);
        event.setPayload(json);
        event.setStatus(OutboxStatus.PENDING);
        event.setAttemptCount(0);
        event.setNextAttemptAt(now);

        OutboxEvent saved = outboxEventRepository.save(event);
        log.debug("Persisted outbox event eventId={} type={} key={}", eventId, eventType, partitionKey);
        return saved;
    }
}
