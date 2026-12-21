package com.tuitionmanagement.app.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.tuitionmanagement.app.domain.entity.AuditLog;
import com.tuitionmanagement.app.domain.entity.Notification;
import com.tuitionmanagement.app.domain.entity.OutboxEvent;
import com.tuitionmanagement.app.domain.entity.ProcessedEvent;
import com.tuitionmanagement.app.domain.entity.User;
import com.tuitionmanagement.app.domain.enums.DomainEventType;
import com.tuitionmanagement.app.domain.enums.OutboxStatus;
import com.tuitionmanagement.app.domain.enums.RoleName;
import com.tuitionmanagement.app.repository.AuditLogRepository;
import com.tuitionmanagement.app.repository.NotificationRepository;
import com.tuitionmanagement.app.repository.OutboxEventRepository;
import com.tuitionmanagement.app.repository.ProcessedEventRepository;
import com.tuitionmanagement.app.repository.UserRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OutboxAndEventProcessingTest {

    private static final Instant NOW = Instant.parse("2026-12-21T06:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private final ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    @Test
    void outboxRelayRetriesOnBrokerOutageAndPublishesOnRecovery() {
        OutboxEventRepository repo = mock(OutboxEventRepository.class);
        @SuppressWarnings("unchecked")
        KafkaTemplate<String, String> kafkaTemplate = mock(KafkaTemplate.class);
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();

        OutboxEvent event = new OutboxEvent();
        ReflectionTestUtils.setField(event, "id", 1L);
        event.setEventId("evt-1");
        event.setEventType(DomainEventType.SubmissionCreated.name());
        event.setPartitionKey("submission:1");
        event.setPayload("{\"eventId\":\"evt-1\"}");
        event.setStatus(OutboxStatus.PENDING);
        event.setNextAttemptAt(NOW);

        when(repo.findReadyForPublish(any(), any(), any())).thenReturn(List.of(event));
        when(repo.findById(1L)).thenReturn(Optional.of(event));
        when(repo.save(any(OutboxEvent.class))).thenAnswer(inv -> inv.getArgument(0));

        TransactionTemplate tx = new TransactionTemplate() {
            @Override
            public void executeWithoutResult(Consumer<TransactionStatus> action) {
                action.accept(new SimpleTransactionStatus());
            }
        };

        OutboxRelayService relay = new OutboxRelayService(repo, kafkaTemplate, tx, meterRegistry, CLOCK);
        ReflectionTestUtils.setField(relay, "domainEventsTopic", "tuition.domain.events");
        ReflectionTestUtils.setField(relay, "batchSize", 50);

        // First attempt: Kafka broker unavailable
        CompletableFuture<SendResult<String, String>> failedFuture = new CompletableFuture<>();
        failedFuture.completeExceptionally(new RuntimeException("Broker unavailable"));
        when(kafkaTemplate.send(anyString(), anyString(), anyString())).thenReturn(failedFuture);

        assertThat(relay.publishPendingBatch()).isZero();
        assertThat(event.getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(event.getAttemptCount()).isEqualTo(1);
        assertThat(event.getNextAttemptAt()).isAfter(NOW);

        // Second attempt: Broker recovers
        CompletableFuture<SendResult<String, String>> okFuture = CompletableFuture.completedFuture(mock(SendResult.class));
        when(kafkaTemplate.send(anyString(), anyString(), anyString())).thenReturn(okFuture);

        assertThat(relay.publishPendingBatch()).isEqualTo(1);
        assertThat(event.getStatus()).isEqualTo(OutboxStatus.PUBLISHED);
        assertThat(event.getPublishedAt()).isNotNull();
    }

    @Test
    void processorIsIdempotentAndRejectsMalformedPayloadsToDlt() throws Exception {
        ProcessedEventRepository processedRepo = mock(ProcessedEventRepository.class);
        NotificationRepository notificationRepo = mock(NotificationRepository.class);
        AuditLogRepository auditRepo = mock(AuditLogRepository.class);
        UserRepository userRepo = mock(UserRepository.class);
        EmailNotificationService emailService = mock(EmailNotificationService.class);
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();

        Set<String> processedKeys = new HashSet<>();
        List<Notification> savedNotifications = new ArrayList<>();
        List<AuditLog> savedAudits = new ArrayList<>();

        when(processedRepo.existsByEventIdAndConsumerGroup(anyString(), anyString()))
                .thenAnswer(inv -> processedKeys.contains(inv.getArgument(0) + "|" + inv.getArgument(1)));
        when(processedRepo.save(any(ProcessedEvent.class))).thenAnswer(inv -> {
            ProcessedEvent p = inv.getArgument(0);
            processedKeys.add(p.getEventId() + "|" + p.getConsumerGroup());
            return p;
        });
        when(notificationRepo.existsByEventIdAndRecipientId(anyString(), any())).thenReturn(false);
        when(notificationRepo.save(any(Notification.class))).thenAnswer(inv -> {
            Notification n = inv.getArgument(0);
            savedNotifications.add(n);
            return n;
        });
        when(auditRepo.existsByEventId(anyString())).thenAnswer(inv ->
                savedAudits.stream().anyMatch(a -> a.getEventId().equals(inv.getArgument(0))));
        when(auditRepo.save(any(AuditLog.class))).thenAnswer(inv -> {
            AuditLog a = inv.getArgument(0);
            savedAudits.add(a);
            return a;
        });

        User student = new User();
        ReflectionTestUtils.setField(student, "id", 42L);
        student.setEmail("student@example.com");
        student.setFullName("Rohan");
        student.setRole(RoleName.STUDENT);
        student.setEnabled(true);
        when(userRepo.findById(42L)).thenReturn(Optional.of(student));

        DomainEventProcessor processor = new DomainEventProcessor(
                objectMapper, processedRepo, notificationRepo, auditRepo, userRepo, emailService, meterRegistry, CLOCK
        );

        DomainEventEnvelope envelope = new DomainEventEnvelope(
                "evt-grade-1",
                DomainEventType.SubmissionGraded.name(),
                "Submission",
                "99",
                "submission:99",
                NOW,
                Map.of("submissionId", 99L, "studentId", 42L, "title", "Algebra HW", "grade", "A+")
        );
        String json = objectMapper.writeValueAsString(envelope);

        // First delivery creates 1 notification & 1 audit log
        assertThat(processor.processForNotifications(json, "tuition.domain.events", 0, 1L)).isTrue();
        assertThat(processor.processForAudit(json, "tuition.domain.events", 0, 1L)).isTrue();

        // Duplicate delivery produces ZERO duplicate side effects
        assertThat(processor.processForNotifications(json, "tuition.domain.events", 0, 2L)).isFalse();
        assertThat(processor.processForAudit(json, "tuition.domain.events", 0, 2L)).isFalse();

        assertThat(savedNotifications).hasSize(1);
        assertThat(savedAudits).hasSize(1);
        assertThat(meterRegistry.counter("tuition.kafka.events.duplicates", "consumer", "notification").count()).isEqualTo(1.0);
        assertThat(meterRegistry.counter("tuition.kafka.events.duplicates", "consumer", "audit").count()).isEqualTo(1.0);

        // Permanently invalid payload throws NonRetryableEventException
        assertThatThrownBy(() -> processor.processForNotifications("{not-json", "tuition.domain.events", 0, 3L))
                .isInstanceOf(NonRetryableEventException.class);

        processor.recordDeadLetter("{not-json", "tuition.domain.events.dlt", 0, 3L, "Malformed JSON");
        assertThat(meterRegistry.counter("tuition.kafka.events.dead_lettered").count()).isEqualTo(1.0);
    }
}
