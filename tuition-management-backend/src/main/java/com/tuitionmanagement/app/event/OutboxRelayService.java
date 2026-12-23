package com.tuitionmanagement.app.event;

import com.tuitionmanagement.app.domain.entity.OutboxEvent;
import com.tuitionmanagement.app.domain.enums.OutboxStatus;
import com.tuitionmanagement.app.repository.OutboxEventRepository;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Service
@ConditionalOnProperty(name = "app.kafka.enabled", havingValue = "true")
@RequiredArgsConstructor
@Slf4j
public class OutboxRelayService {

    private static final int MAX_ATTEMPTS = 10;

    private final OutboxEventRepository outboxEventRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final TransactionTemplate transactionTemplate;
    private final MeterRegistry meterRegistry;
    private final Clock clock;

    @Value("${app.kafka.topics.domain-events:tuition.domain.events}")
    private String domainEventsTopic;

    @Value("${app.outbox.batch-size:100}")
    private int batchSize;

    @PostConstruct
    void registerGauge() {
        meterRegistry.gauge(
                "tuition.kafka.outbox.pending",
                outboxEventRepository,
                repo -> repo.countByStatus(OutboxStatus.PENDING)
        );
    }

    @Scheduled(fixedDelayString = "${app.outbox.poll-interval-ms:500}")
    public int publishPendingBatch() {
        Instant now = Instant.now(clock);
        List<OutboxEvent> ready = outboxEventRepository.findReadyForPublish(
                OutboxStatus.PENDING,
                now,
                PageRequest.of(0, Math.max(1, batchSize))
        );
        if (ready.isEmpty()) {
            return 0;
        }

        int published = 0;
        for (OutboxEvent event : ready) {
            try {
                kafkaTemplate.send(domainEventsTopic, event.getPartitionKey(), event.getPayload())
                        .get(5, TimeUnit.SECONDS);
                markPublished(event.getId(), Instant.now(clock));
                meterRegistry.counter("tuition.kafka.outbox.published", "event_type", event.getEventType()).increment();
                published++;
            } catch (Exception exception) {
                markRetryOrFailed(event.getId(), event.getAttemptCount() + 1, exception.getMessage());
                meterRegistry.counter("tuition.kafka.outbox.retries", "event_type", event.getEventType()).increment();
                log.warn("Outbox publish failed for eventId={} attempt={}: {}",
                        event.getEventId(), event.getAttemptCount() + 1, exception.getMessage());
            }
        }
        return published;
    }

    private void markPublished(Long id, Instant publishedAt) {
        transactionTemplate.executeWithoutResult(status -> outboxEventRepository.findById(id).ifPresent(event -> {
            event.setStatus(OutboxStatus.PUBLISHED);
            event.setPublishedAt(publishedAt);
            event.setLastError(null);
            outboxEventRepository.save(event);
        }));
    }

    private void markRetryOrFailed(Long id, int attempt, String error) {
        long backoffSeconds = Math.min(60L, 1L << Math.min(attempt, 6));
        Instant nextAttempt = Instant.now(clock).plusSeconds(backoffSeconds);
        String truncated = error == null ? "Unknown Kafka publish error"
                : (error.length() <= 1000 ? error : error.substring(0, 1000));

        transactionTemplate.executeWithoutResult(status -> outboxEventRepository.findById(id).ifPresent(event -> {
            event.setAttemptCount(attempt);
            event.setLastError(truncated);
            if (attempt >= MAX_ATTEMPTS) {
                event.setStatus(OutboxStatus.FAILED);
                meterRegistry.counter("tuition.kafka.outbox.failed", "event_type", event.getEventType()).increment();
            } else {
                event.setNextAttemptAt(nextAttempt);
            }
            outboxEventRepository.save(event);
        }));
    }
}
