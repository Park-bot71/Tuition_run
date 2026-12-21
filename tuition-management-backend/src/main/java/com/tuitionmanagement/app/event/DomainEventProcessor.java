package com.tuitionmanagement.app.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuitionmanagement.app.domain.entity.AuditLog;
import com.tuitionmanagement.app.domain.entity.Notification;
import com.tuitionmanagement.app.domain.entity.ProcessedEvent;
import com.tuitionmanagement.app.domain.entity.User;
import com.tuitionmanagement.app.domain.enums.RoleName;
import com.tuitionmanagement.app.repository.AuditLogRepository;
import com.tuitionmanagement.app.repository.NotificationRepository;
import com.tuitionmanagement.app.repository.ProcessedEventRepository;
import com.tuitionmanagement.app.repository.UserRepository;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class DomainEventProcessor {

    public static final String NOTIFICATION_CONSUMER_GROUP = "tuition-notification-consumer";
    public static final String AUDIT_CONSUMER_GROUP = "tuition-audit-consumer";
    public static final String DLT_CONSUMER_GROUP = "tuition-dlt-consumer";

    private final ObjectMapper objectMapper;
    private final ProcessedEventRepository processedEventRepository;
    private final NotificationRepository notificationRepository;
    private final AuditLogRepository auditLogRepository;
    private final UserRepository userRepository;
    private final EmailNotificationService emailNotificationService;
    private final MeterRegistry meterRegistry;
    private final Clock clock;

    @Transactional
    public boolean processForNotifications(String rawMessage, String topic, Integer partition, Long offset) {
        DomainEventEnvelope envelope = parseAndValidate(rawMessage);
        if (processedEventRepository.existsByEventIdAndConsumerGroup(envelope.eventId(), NOTIFICATION_CONSUMER_GROUP)) {
            meterRegistry.counter("tuition.kafka.events.duplicates", "consumer", "notification").increment();
            return false;
        }

        try {
            dispatchNotifications(envelope);
            recordProcessed(envelope.eventId(), NOTIFICATION_CONSUMER_GROUP, envelope.eventType(), topic, partition, offset, "PROCESSED", null);
            meterRegistry.counter("tuition.kafka.events.processed", "consumer", "notification", "event_type", envelope.eventType()).increment();
            return true;
        } catch (DataIntegrityViolationException exception) {
            meterRegistry.counter("tuition.kafka.events.duplicates", "consumer", "notification").increment();
            return false;
        }
    }

    @Transactional
    public boolean processForAudit(String rawMessage, String topic, Integer partition, Long offset) {
        DomainEventEnvelope envelope = parseAndValidate(rawMessage);
        if (processedEventRepository.existsByEventIdAndConsumerGroup(envelope.eventId(), AUDIT_CONSUMER_GROUP)) {
            meterRegistry.counter("tuition.kafka.events.duplicates", "consumer", "audit").increment();
            return false;
        }

        try {
            if (!auditLogRepository.existsByEventId(envelope.eventId())) {
                AuditLog logEntry = new AuditLog();
                logEntry.setEventId(envelope.eventId());
                logEntry.setEventType(envelope.eventType());
                logEntry.setAggregateType(envelope.aggregateType());
                logEntry.setAggregateId(envelope.aggregateId());
                logEntry.setActorUserId(extractLong(envelope.payload(), "actorUserId"));
                logEntry.setSummary(buildSummary(envelope));
                logEntry.setPayload(rawMessage);
                logEntry.setOccurredAt(envelope.occurredAt() != null ? envelope.occurredAt() : Instant.now(clock));
                logEntry.setRecordedAt(Instant.now(clock));
                auditLogRepository.save(logEntry);
            }
            recordProcessed(envelope.eventId(), AUDIT_CONSUMER_GROUP, envelope.eventType(), topic, partition, offset, "PROCESSED", null);
            meterRegistry.counter("tuition.kafka.events.processed", "consumer", "audit", "event_type", envelope.eventType()).increment();
            return true;
        } catch (DataIntegrityViolationException exception) {
            meterRegistry.counter("tuition.kafka.events.duplicates", "consumer", "audit").increment();
            return false;
        }
    }

    @Transactional
    public void recordDeadLetter(String rawMessage, String topic, Integer partition, Long offset, String reason) {
        String eventId = tryExtractEventId(rawMessage);
        String eventType = "INVALID_EVENT";
        if (eventId == null) {
            eventId = "dlt-" + UUID.randomUUID();
        }
        String dltKey = eventId + ":" + (topic == null ? "dlt" : topic) + ":" + (offset == null ? "0" : offset);
        if (!processedEventRepository.existsByEventIdAndConsumerGroup(truncate(dltKey, 100), DLT_CONSUMER_GROUP)) {
            recordProcessed(
                    truncate(dltKey, 100),
                    DLT_CONSUMER_GROUP,
                    eventType,
                    topic,
                    partition,
                    offset,
                    "DEAD_LETTERED",
                    truncate(reason, 1000)
            );
        }
        meterRegistry.counter("tuition.kafka.events.dead_lettered").increment();
        log.warn("Recorded dead-lettered event topic={} partition={} offset={} reason={}", topic, partition, offset, reason);
    }

    public DomainEventEnvelope parseAndValidate(String rawMessage) {
        if (rawMessage == null || rawMessage.isBlank()) {
            throw new NonRetryableEventException("Event payload is empty");
        }
        try {
            DomainEventEnvelope envelope = objectMapper.readValue(rawMessage, DomainEventEnvelope.class);
            if (isBlank(envelope.eventId()) || isBlank(envelope.eventType()) || isBlank(envelope.aggregateId())) {
                throw new NonRetryableEventException("Missing required event metadata (eventId, eventType, or aggregateId)");
            }
            return envelope;
        } catch (NonRetryableEventException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new NonRetryableEventException("Malformed event JSON payload: " + exception.getMessage(), exception);
        }
    }

    private void dispatchNotifications(DomainEventEnvelope envelope) {
        Map<String, Object> payload = envelope.payload() == null ? Map.of() : envelope.payload();
        String type = envelope.eventType();
        Long submissionId = extractLong(payload, "submissionId");

        switch (type) {
            case "SubmissionCreated" -> {
                String studentName = extractString(payload, "studentName", "A student");
                String title = extractString(payload, "title", "New submission");
                List<User> teachers = userRepository.findByRole(RoleName.TEACHER);
                for (User teacher : teachers) {
                    if (teacher.isEnabled()) {
                        createAndEmail(
                                envelope.eventId(),
                                teacher,
                                type,
                                "New submission received",
                                "%s uploaded \"%s\".".formatted(studentName, title),
                                submissionId
                        );
                    }
                }
            }
            case "SubmissionGraded" -> {
                Long studentId = extractLong(payload, "studentId");
                String title = extractString(payload, "title", "Your submission");
                String grade = extractString(payload, "grade", "Graded");
                if (studentId != null) {
                    userRepository.findById(studentId).ifPresent(student ->
                            createAndEmail(
                                    envelope.eventId(),
                                    student,
                                    type,
                                    "Submission graded: " + grade,
                                    "Your submission \"%s\" was graded %s.".formatted(title, grade),
                                    submissionId
                            ));
                }
            }
            case "RemarkAdded" -> {
                Long studentId = extractLong(payload, "studentId");
                String title = extractString(payload, "title", "Your submission");
                String teacherName = extractString(payload, "teacherName", "Your teacher");
                if (studentId != null) {
                    userRepository.findById(studentId).ifPresent(student ->
                            createAndEmail(
                                    envelope.eventId(),
                                    student,
                                    type,
                                    "New teacher remark",
                                    "%s added a remark on \"%s\".".formatted(teacherName, title),
                                    submissionId
                            ));
                }
            }
            case "StudentRegistered" -> {
                Long studentId = extractLong(payload, "studentId");
                String fullName = extractString(payload, "fullName", "Student");
                if (studentId != null) {
                    userRepository.findById(studentId).ifPresent(student ->
                            createAndEmail(
                                    envelope.eventId(),
                                    student,
                                    type,
                                    "Welcome to Tuition Desk",
                                    "Hi %s, your student account is ready. You can now upload assignments and track feedback.".formatted(fullName),
                                    null
                            ));
                }
            }
            case "FileDeleted" -> {
                Long studentId = extractLong(payload, "studentId");
                String title = extractString(payload, "title", "Submission");
                if (studentId != null) {
                    userRepository.findById(studentId).ifPresent(student ->
                            createAndEmail(
                                    envelope.eventId(),
                                    student,
                                    type,
                                    "Submission file expired",
                                    "The stored PDF for \"%s\" was removed under the retention policy. Your grades and remarks remain preserved.".formatted(title),
                                    submissionId
                            ));
                }
            }
            default -> log.debug("No notification rule configured for eventType={}", type);
        }
    }

    private void createAndEmail(
            String eventId,
            User recipient,
            String eventType,
            String title,
            String message,
            Long submissionId
    ) {
        if (notificationRepository.existsByEventIdAndRecipientId(eventId, recipient.getId())) {
            return;
        }
        Notification notification = new Notification();
        notification.setEventId(eventId);
        notification.setRecipient(recipient);
        notification.setEventType(eventType);
        notification.setTitle(truncate(title, 180));
        notification.setMessage(truncate(message, 1000));
        notification.setRelatedSubmissionId(submissionId);
        notification.setRead(false);
        notificationRepository.save(notification);

        emailNotificationService.sendEmail(recipient.getEmail(), "[Tuition Desk] " + title, message);
    }

    private void recordProcessed(
            String eventId,
            String consumerGroup,
            String eventType,
            String topic,
            Integer partition,
            Long offset,
            String status,
            String errorMessage
    ) {
        ProcessedEvent processed = new ProcessedEvent();
        processed.setEventId(eventId);
        processed.setConsumerGroup(consumerGroup);
        processed.setEventType(eventType);
        processed.setTopic(topic);
        processed.setPartitionNo(partition);
        processed.setOffsetNo(offset);
        processed.setStatus(status);
        processed.setErrorMessage(errorMessage);
        processed.setProcessedAt(Instant.now(clock));
        processedEventRepository.save(processed);
    }

    private String buildSummary(DomainEventEnvelope envelope) {
        Map<String, Object> payload = envelope.payload() == null ? Map.of() : envelope.payload();
        return truncate("%s on %s:%s (%s)".formatted(
                envelope.eventType(),
                envelope.aggregateType(),
                envelope.aggregateId(),
                extractString(payload, "title", extractString(payload, "fullName", ""))
        ), 500);
    }

    private String tryExtractEventId(String rawMessage) {
        try {
            DomainEventEnvelope env = objectMapper.readValue(rawMessage, DomainEventEnvelope.class);
            return env.eventId();
        } catch (Exception ignored) {
            return null;
        }
    }

    private Long extractLong(Map<String, Object> payload, String key) {
        Object value = payload.get(key);
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        try {
            return Long.parseLong(value.toString());
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private String extractString(Map<String, Object> payload, String key, String fallback) {
        Object value = payload.get(key);
        return value == null || value.toString().isBlank() ? fallback : value.toString();
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
