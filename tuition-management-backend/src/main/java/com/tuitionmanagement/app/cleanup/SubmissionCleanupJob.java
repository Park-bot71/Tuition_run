package com.tuitionmanagement.app.cleanup;

import com.tuitionmanagement.app.service.SubmissionCleanupService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class SubmissionCleanupJob {

    private final SubmissionCleanupService submissionCleanupService;

    @Scheduled(cron = "${cleanup.submissions.cron}")
    public void runDailyCleanup() {
        log.info("Starting scheduled submission cleanup");
        int deletedCount = submissionCleanupService.cleanupEligibleSubmissions();
        log.info("Finished scheduled submission cleanup; softDeletedCount={}", deletedCount);
    }
}
