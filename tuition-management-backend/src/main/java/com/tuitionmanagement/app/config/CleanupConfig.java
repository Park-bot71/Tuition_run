package com.tuitionmanagement.app.config;

import com.tuitionmanagement.app.cleanup.SubmissionRetentionPolicy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
public class CleanupConfig {

    @Bean
    public SubmissionRetentionPolicy submissionRetentionPolicy(
            @Value("${cleanup.submissions.retention-days}") long retentionDays
    ) {
        return new SubmissionRetentionPolicy(Duration.ofDays(retentionDays));
    }
}
