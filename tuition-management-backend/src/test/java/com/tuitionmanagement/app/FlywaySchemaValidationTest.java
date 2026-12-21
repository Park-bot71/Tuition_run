package com.tuitionmanagement.app;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@TestPropertySource(properties = {
        "spring.profiles.active=dev",
        "spring.datasource.url=jdbc:h2:mem:flywaytest;MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=validate",
        "app.seed.enabled=true",
        "cleanup.submissions.scheduler-enabled=false",
        "security.jwt.secret=integration-test-jwt-secret-key-at-least-32-bytes"
})
class FlywaySchemaValidationTest {

    @Autowired
    private DataSource dataSource;

    @Test
    void contextLoadsAndFlywaySchemaValidatesWithSeedData() throws Exception {
        try (Connection connection = dataSource.getConnection();
             ResultSet rs = connection.createStatement().executeQuery("select count(*) from school_classes")) {
            assertThat(rs.next()).isTrue();
            assertThat(rs.getInt(1)).isEqualTo(2);
        }
    }
}
