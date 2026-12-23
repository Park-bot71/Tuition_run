package com.tuitionmanagement.app.cleanup;

import com.tuitionmanagement.app.service.impl.SubmissionCleanupServiceImpl;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class SubmissionCleanupJob {

    private final SubmissionCleanupServiceImpl submissionCleanupService;

    @Scheduled(cron = "${cleanup.submissions.cron}")
    public void runDailyCleanup() {
        log.info("Starting scheduled submission file-retention cleanup");
        int expiredCount = submissionCleanupService.cleanupEligibleSubmissions("SCHEDULED");
        log.info("Finished scheduled submission file-retention cleanup; expiredFilesSubmissions={}", expiredCount);
    }

    @Component
    @ConditionalOnProperty(name = "app.cleanup.run-once", havingValue = "true")
    @RequiredArgsConstructor
    @Slf4j
    public static class OneShotCleanupRunner implements ApplicationRunner {

        private final SubmissionCleanupServiceImpl cleanupService;
        private final ConfigurableApplicationContext applicationContext;

        @Override
        public void run(ApplicationArguments args) {
            log.info("Running one-shot submission cleanup job (CronJob mode)");
            int expiredCount = cleanupService.cleanupEligibleSubmissions("CRONJOB");
            log.info("Completed one-shot submission cleanup job; expiredFilesSubmissions={}", expiredCount);
            int exitCode = SpringApplication.exit(applicationContext, () -> 0);
            System.exit(exitCode);
        }
    }
}
