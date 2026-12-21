package com.tuitionmanagement.app;

import com.tuitionmanagement.app.domain.entity.User;
import com.tuitionmanagement.app.domain.enums.DomainEventType;
import com.tuitionmanagement.app.domain.enums.RoleName;
import com.tuitionmanagement.app.event.OutboxEventPublisher;
import com.tuitionmanagement.app.event.OutboxRelayService;
import com.tuitionmanagement.app.repository.AuditLogRepository;
import com.tuitionmanagement.app.repository.NotificationRepository;
import com.tuitionmanagement.app.repository.ProcessedEventRepository;
import com.tuitionmanagement.app.repository.UserRepository;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.context.TestPropertySource;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@EmbeddedKafka(
        partitions = 6,
        topics = {"tuition.domain.events", "tuition.domain.events.dlt"}
)
@TestPropertySource(properties = {
        "spring.profiles.active=dev",
        "spring.datasource.url=jdbc:h2:mem:kafkatest;MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=validate",
        "app.seed.enabled=true",
        "app.cache.backend=simple",
        "app.kafka.enabled=true",
        "app.mail.enabled=false",
        "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}",
        "cleanup.submissions.scheduler-enabled=false",
        "security.jwt.secret=kafka-integration-test-jwt-secret-key-at-least-32-bytes"
})
class KafkaEmbeddedIntegrationTest {

    @Autowired
    private OutboxEventPublisher outboxEventPublisher;

    @Autowired
    private OutboxRelayService outboxRelayService;

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private KafkaListenerEndpointRegistry listenerRegistry;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private ProcessedEventRepository processedEventRepository;

    @Autowired
    private UserRepository userRepository;

    @Test
    void processesOutboxEventsDeduplicatesHandlesConsumerRestartAndRoutesDlt() {
        User student = userRepository.findByEmail("class9.student01@example.com").orElseThrow();

        // 1. Publish via outbox -> Kafka -> Notification & Audit consumers
        var outbox = outboxEventPublisher.publish(
                DomainEventType.SubmissionGraded,
                "Submission",
                "1001",
                "submission:1001",
                Map.of("submissionId", 1001L, "studentId", student.getId(), "title", "Kafka HW", "grade", "A")
        );
        outboxRelayService.publishPendingBatch();

        Awaitility.await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
            assertThat(notificationRepository.existsByEventIdAndRecipientId(outbox.getEventId(), student.getId())).isTrue();
            assertThat(auditLogRepository.existsByEventId(outbox.getEventId())).isTrue();
        });

        long notificationsBeforeDup = notificationRepository.count();
        long auditsBeforeDup = auditLogRepository.count();

        // 2. Duplicate delivery must NOT create duplicate business effects
        kafkaTemplate.send("tuition.domain.events", outbox.getPartitionKey(), outbox.getPayload());
        Awaitility.await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(5)).untilAsserted(() -> {
            assertThat(notificationRepository.count()).isEqualTo(notificationsBeforeDup);
            assertThat(auditLogRepository.count()).isEqualTo(auditsBeforeDup);
        });

        // 3. Stop consumers, publish new event, restart consumers -> zero lost events
        for (MessageListenerContainer container : listenerRegistry.getListenerContainers()) {
            container.stop();
        }
        var queuedOutbox = outboxEventPublisher.publish(
                DomainEventType.RemarkAdded,
                "Submission",
                "1002",
                "submission:1002",
                Map.of("submissionId", 1002L, "studentId", student.getId(), "teacherName", "Ananya", "title", "Restart HW")
        );
        outboxRelayService.publishPendingBatch();

        for (MessageListenerContainer container : listenerRegistry.getListenerContainers()) {
            container.start();
        }

        Awaitility.await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
            assertThat(notificationRepository.existsByEventIdAndRecipientId(queuedOutbox.getEventId(), student.getId())).isTrue();
            assertThat(auditLogRepository.existsByEventId(queuedOutbox.getEventId())).isTrue();
        });

        // 4. Permanently invalid payload routes to DLT and gets recorded
        long dltBefore = processedEventRepository.countByStatus("DEAD_LETTERED");
        kafkaTemplate.send("tuition.domain.events", "bad-key", "{invalid-json-payload");
        Awaitility.await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
                assertThat(processedEventRepository.countByStatus("DEAD_LETTERED")).isGreaterThan(dltBefore));
    }
}
