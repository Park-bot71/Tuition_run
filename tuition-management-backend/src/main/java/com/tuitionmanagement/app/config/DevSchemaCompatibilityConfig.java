package com.tuitionmanagement.app.config;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;

@Configuration
@Profile("dev")
@RequiredArgsConstructor
public class DevSchemaCompatibilityConfig {

    private final DataSource dataSource;
    private final JdbcTemplate jdbcTemplate;

    @Bean
    @Order(0)
    CommandLineRunner addGenericStorageColumnsForExistingDevDatabases() {
        return args -> {
            addColumnIfMissing("submissions", "file_id", "varchar(255)");
            addColumnIfMissing("submissions", "original_filename", "varchar(255)");
            addColumnIfMissing("teacher_response_files", "file_id", "varchar(255)");
            addColumnIfMissing("teacher_response_files", "original_filename", "varchar(255)");
        };
    }

    private void addColumnIfMissing(String tableName, String columnName, String columnDefinition) throws SQLException {
        if (hasColumn(tableName, columnName)) {
            return;
        }

        jdbcTemplate.execute("alter table " + tableName + " add column " + columnName + " " + columnDefinition);
    }

    private boolean hasColumn(String tableName, String columnName) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             ResultSet columns = connection.getMetaData().getColumns(null, null, tableName, null)) {
            while (columns.next()) {
                String currentColumn = columns.getString("COLUMN_NAME");
                if (columnName.equalsIgnoreCase(currentColumn)) {
                    return true;
                }
            }
        }

        return false;
    }
}
