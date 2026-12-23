package com.tuitionmanagement.app.event;

import com.tuitionmanagement.app.domain.entity.OutboxEvent;
import com.tuitionmanagement.app.domain.enums.OutboxStatus;
import com.tuitionmanagement.app.repository.OutboxEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Service
@ConditionalOnProperty(name = "app.outbox.local-fallback-enabled", havingValue = "true")
@RequiredArgsConstructor
@Slf4j
public class LocalOutboxFallbackRelay {

    private final OutboxEventRepository outboxEventRepository;
    private final DomainEventProcessor eventProcessor;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    @Scheduled(fixedDelay = 500)
    public void processLocally() {
        Instant now = Instant.now(clock);
        List<OutboxEvent> ready = outboxEventRepository.findReadyForPublish(
                OutboxStatus.PENDING,
                now,
                PageRequest.of(0, 50)
        );
        for (OutboxEvent event : ready) {
            try {
                eventProcessor.processForNotifications(event.getPayload(), "local-fallback", 0, event.getId());
                eventProcessor.processForAudit(event.getPayload(), "local-fallback", 0, event.getId());
                transactionTemplate.executeWithoutResult(status -> outboxEventRepository.findById(event.getId()).ifPresent(e -> {
                    e.setStatus(OutboxStatus.PUBLISHED);
                    e.setPublishedAt(Instant.now(clock));
                    outboxEventRepository.save(e);
                }));
            } catch (RuntimeException exception) {
                log.warn("Local outbox fallback failed for eventId={}: {}", event.getEventId(), exception.getMessage());
            }
        }
    }
}
