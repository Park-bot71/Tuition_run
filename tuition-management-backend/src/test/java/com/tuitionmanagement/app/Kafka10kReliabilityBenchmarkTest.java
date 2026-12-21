package com.tuitionmanagement.app;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuitionmanagement.app.domain.enums.DomainEventType;
import com.tuitionmanagement.app.event.DomainEventEnvelope;
import com.tuitionmanagement.app.repository.AuditLogRepository;
import com.tuitionmanagement.app.repository.ProcessedEventRepository;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.context.TestPropertySource;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("benchmark")
@SpringBootTest
@EmbeddedKafka(
        partitions = 6,
        topics = {"tuition.domain.events", "tuition.domain.events.dlt"}
)
@TestPropertySource(properties = {
        "spring.profiles.active=dev",
        "spring.datasource.url=jdbc:h2:mem:kafka10k;MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=validate",
        "app.seed.enabled=false",
        "app.cache.backend=simple",
        "app.kafka.enabled=true",
        "app.mail.enabled=false",
        "app.kafka.consumer.notification-concurrency=3",
        "app.kafka.consumer.audit-concurrency=3",
        "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}",
        "cleanup.submissions.scheduler-enabled=false",
        "security.jwt.secret=kafka-10k-benchmark-jwt-secret-key-at-least-32-bytes"
})
class Kafka10kReliabilityBenchmarkTest {

    private static final int TOTAL_VALID_EVENTS = 10_000;
    private static final int DUPLICATE_EVENTS = 250;
    private static final int INVALID_EVENTS = 5;

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private KafkaListenerEndpointRegistry listenerRegistry;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private ProcessedEventRepository processedEventRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void processes10000EventsWithDuplicatesRestartAndDlt() throws Exception {
        long startNanos = System.nanoTime();
        String firstDuplicatePayload = null;

        for (int i = 0; i < 5_000; i++) {
            String eventId = "bench-10k-" + i;
            String json = objectMapper.writeValueAsString(new DomainEventEnvelope(
                    eventId,
                    DomainEventType.SubmissionCreated.name(),
                    "Submission",
                    String.valueOf(i),
                    "submission:" + (i % 100),
                    Instant.now(),
                    Map.of("submissionId", i, "title", "Synthetic Event " + i)
            ));
            if (i == 0) {
                firstDuplicatePayload = json;
            }
            kafkaTemplate.send("tuition.domain.events", "submission:" + (i % 100), json);
        }

        // Wait until consumer makes progress, then restart listeners mid-stream
        Awaitility.await().atMost(Duration.ofSeconds(30)).until(() -> auditLogRepository.count() >= 500);
        for (MessageListenerContainer container : listenerRegistry.getListenerContainers()) {
            container.stop();
        }

        // Publish remaining 5,000 events while consumers are stopped
        for (int i = 5_000; i < TOTAL_VALID_EVENTS; i++) {
            String eventId = "bench-10k-" + i;
            String json = objectMapper.writeValueAsString(new DomainEventEnvelope(
                    eventId,
                    DomainEventType.SubmissionCreated.name(),
                    "Submission",
                    String.valueOf(i),
                    "submission:" + (i % 100),
                    Instant.now(),
                    Map.of("submissionId", i, "title", "Synthetic Event " + i)
            ));
            kafkaTemplate.send("tuition.domain.events", "submission:" + (i % 100), json);
        }

        // Inject 250 duplicate deliveries + 5 permanently malformed messages
        for (int i = 0; i < DUPLICATE_EVENTS; i++) {
            kafkaTemplate.send("tuition.domain.events", "submission:0", firstDuplicatePayload);
        }
        for (int i = 0; i < INVALID_EVENTS; i++) {
            kafkaTemplate.send("tuition.domain.events", "invalid-" + UUID.randomUUID(), "{corrupt-json-" + i);
        }
        kafkaTemplate.flush();

        // Restart consumers
        for (MessageListenerContainer container : listenerRegistry.getListenerContainers()) {
            container.start();
        }

        Awaitility.await().atMost(Duration.ofSeconds(180)).pollInterval(Duration.ofMillis(500)).untilAsserted(() -> {
            assertThat(auditLogRepository.count()).isEqualTo(TOTAL_VALID_EVENTS);
            assertThat(processedEventRepository.countByStatus("DEAD_LETTERED")).isGreaterThanOrEqualTo(INVALID_EVENTS);
        });

        double elapsedSec = (System.nanoTime() - startNanos) / 1_000_000_000.0;
        double throughput = TOTAL_VALID_EVENTS / elapsedSec;
        long auditCount = auditLogRepository.count();
        long dltCount = processedEventRepository.countByStatus("DEAD_LETTERED");

        System.out.printf(
                "KAFKA_10K_RESULT validPublished=%d duplicatesInjected=%d invalidInjected=%d auditPersisted=%d dltRecorded=%d lostEvents=%d elapsedSeconds=%.2f eventsPerSecond=%.1f%n",
                TOTAL_VALID_EVENTS, DUPLICATE_EVENTS, INVALID_EVENTS, auditCount, dltCount,
                (TOTAL_VALID_EVENTS - auditCount), elapsedSec, throughput
        );
        assertThat(auditCount).isEqualTo(TOTAL_VALID_EVENTS);
    }
}
