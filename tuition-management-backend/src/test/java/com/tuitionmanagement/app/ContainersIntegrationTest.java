package com.tuitionmanagement.app;

import com.redis.testcontainers.RedisContainer;
import com.tuitionmanagement.app.domain.enums.DomainEventType;
import com.tuitionmanagement.app.event.OutboxEventPublisher;
import com.tuitionmanagement.app.event.OutboxRelayService;
import com.tuitionmanagement.app.repository.AuditLogRepository;
import com.tuitionmanagement.app.repository.NotificationRepository;
import com.tuitionmanagement.app.repository.UserRepository;
import com.tuitionmanagement.app.service.TeacherDashboardService;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.mysql.MySQLContainer;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("docker")
@Testcontainers(disabledWithoutDocker = true)
class ContainersIntegrationTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0")
            .withDatabaseName("tuition_test")
            .withUsername("tuition_app")
            .withPassword("tuition_test_pass");

    @Container
    static final RedisContainer REDIS = new RedisContainer("redis:7-alpine");

    @Container
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka-native:3.8.0");

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
        registry.add("spring.jpa.properties.hibernate.dialect", () -> "org.hibernate.dialect.MySQLDialect");
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", REDIS::getRedisPort);
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
        registry.add("app.cache.backend", () -> "redis");
        registry.add("app.kafka.enabled", () -> "true");
        registry.add("app.mail.enabled", () -> "false");
        registry.add("app.seed.enabled", () -> "true");
        registry.add("cleanup.submissions.scheduler-enabled", () -> "false");
        registry.add("security.jwt.secret", () -> "testcontainers-jwt-secret-key-at-least-32-bytes-long");
    }

    @Autowired
    private TeacherDashboardService teacherDashboardService;

    @Autowired
    private OutboxEventPublisher outboxEventPublisher;

    @Autowired
    private OutboxRelayService outboxRelayService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Test
    void verifiesRealMySqlRedisAndKafkaEndToEnd() {
        var first = teacherDashboardService.getDashboardStats();
        var second = teacherDashboardService.getDashboardStats();
        assertThat(second.totalStudents()).isEqualTo(first.totalStudents());
        assertThat(first.totalStudents()).isGreaterThanOrEqualTo(50);

        var student = userRepository.findByEmail("class9.student01@example.com").orElseThrow();
        var event = outboxEventPublisher.publish(
                DomainEventType.SubmissionGraded,
                "Submission",
                "9001",
                "submission:9001",
                Map.of("submissionId", 9001L, "studentId", student.getId(), "title", "TC HW", "grade", "A+")
        );
        outboxRelayService.publishPendingBatch();

        Awaitility.await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> {
            assertThat(notificationRepository.existsByEventIdAndRecipientId(event.getEventId(), student.getId())).isTrue();
            assertThat(auditLogRepository.existsByEventId(event.getEventId())).isTrue();
        });
    }
}
