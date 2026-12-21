package com.tuitionmanagement.app.event;

import java.time.Instant;
import java.util.Map;

public record DomainEventEnvelope(
        String eventId,
        String eventType,
        String aggregateType,
        String aggregateId,
        String partitionKey,
        Instant occurredAt,
        Map<String, Object> payload
) {
}
