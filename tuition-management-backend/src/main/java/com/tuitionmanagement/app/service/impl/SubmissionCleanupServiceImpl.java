package com.tuitionmanagement.app.service.impl;

import com.tuitionmanagement.app.cleanup.SubmissionRetentionPolicy;
import com.tuitionmanagement.app.domain.entity.CleanupJobRun;
import com.tuitionmanagement.app.domain.entity.Submission;
import com.tuitionmanagement.app.domain.entity.TeacherResponseFile;
import com.tuitionmanagement.app.domain.enums.DomainEventType;
import com.tuitionmanagement.app.domain.enums.StorageProviderType;
import com.tuitionmanagement.app.event.OutboxEventPublisher;
import com.tuitionmanagement.app.repository.CleanupJobRunRepository;
import com.tuitionmanagement.app.repository.SubmissionRepository;
import com.tuitionmanagement.app.repository.TeacherResponseFileRepository;
import com.tuitionmanagement.app.service.DistributedLockService;
import com.tuitionmanagement.app.service.StorageOrphanCleanupService;
import com.tuitionmanagement.app.service.StorageService;
import com.tuitionmanagement.app.service.SubmissionCleanupService;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class SubmissionCleanupServiceImpl implements SubmissionCleanupService {

    public static final String CLEANUP_LOCK_NAME = "submission-retention-cleanup";

    private final SubmissionRepository submissionRepository;
    private final TeacherResponseFileRepository responseFileRepository;
    private final CleanupJobRunRepository cleanupJobRunRepository;
    private final StorageService storageService;
    private final StorageOrphanCleanupService orphanCleanupService;
    private final SubmissionRetentionPolicy retentionPolicy;
    private final DistributedLockService distributedLockService;
    private final TransactionTemplate transactionTemplate;
    private final OutboxEventPublisher outboxEventPublisher;
    private final MeterRegistry meterRegistry;
    private final Clock clock;

    @Value("${cleanup.submissions.lock-lease-seconds:600}")
    private long lockLeaseSeconds;

    @Override
    public int cleanupEligibleSubmissions() {
        return cleanupEligibleSubmissions("SCHEDULED");
    }

    public int cleanupEligibleSubmissions(String triggerMode) {
        Duration lease = Duration.ofSeconds(Math.max(30, lockLeaseSeconds));
        if (!distributedLockService.tryAcquire(CLEANUP_LOCK_NAME, lease)) {
            log.info("Skipping submission cleanup because another instance holds lock={}", CLEANUP_LOCK_NAME);
            meterRegistry.counter("tuition.cleanup.runs", "outcome", "skipped_locked").increment();
            return 0;
        }

        Instant startedAt = Instant.now(clock);
        CleanupJobRun run = new CleanupJobRun();
        run.setInstanceId(distributedLockService.getInstanceId());
        run.setTriggerMode(triggerMode);
        run.setStatus("RUNNING");
        run.setStartedAt(startedAt);
        run = cleanupJobRunRepository.save(run);

        try {
            Instant cutoff = retentionPolicy.cutoff(startedAt);
            List<Submission> candidates = submissionRepository.findOldReviewedOrUsedSubmissions(cutoff);
            run.setEligibleCount(candidates.size());

            log.info("Found {} submissions eligible for file-retention cleanup; cutoff={}", candidates.size(), cutoff);

            int expiredCount = 0;
            int deletedFilesCount = 0;
            int failedDeletesCount = 0;

            for (Submission submission : candidates) {
                CleanupResult result = expireSubmissionFiles(submission, startedAt);
                if (result.expired()) {
                    expiredCount++;
                }
                deletedFilesCount += result.deletedFiles();
                failedDeletesCount += result.failedDeletes();
            }

            int orphansDeleted = 0;
            try {
                orphansDeleted = orphanCleanupService.cleanupOrphans();
            } catch (RuntimeException exception) {
                log.warn("Orphan file cleanup encountered an error (non-fatal)", exception);
            }

            run.setExpiredSubmissionsCount(expiredCount);
            run.setDeletedFilesCount(deletedFilesCount);
            run.setFailedDeletesCount(failedDeletesCount);
            run.setOrphanFilesDeletedCount(orphansDeleted);
            run.setStatus(failedDeletesCount == 0 ? "COMPLETED" : "COMPLETED_WITH_ERRORS");
            run.setCompletedAt(Instant.now(clock));
            cleanupJobRunRepository.save(run);

            meterRegistry.counter("tuition.cleanup.runs", "outcome", run.getStatus().toLowerCase()).increment();
            if (deletedFilesCount > 0) {
                meterRegistry.counter("tuition.cleanup.files.deleted").increment(deletedFilesCount);
            }
            if (failedDeletesCount > 0) {
                meterRegistry.counter("tuition.cleanup.failures").increment(failedDeletesCount);
            }
            if (orphansDeleted > 0) {
                meterRegistry.counter("tuition.cleanup.orphans.deleted").increment(orphansDeleted);
            }

            return expiredCount;
        } catch (RuntimeException exception) {
            run.setStatus("FAILED");
            run.setErrorMessage(truncate(exception.getMessage()));
            run.setCompletedAt(Instant.now(clock));
            cleanupJobRunRepository.save(run);
            meterRegistry.counter("tuition.cleanup.runs", "outcome", "failed").increment();
            meterRegistry.counter("tuition.cleanup.failures").increment();
            throw exception;
        } finally {
            distributedLockService.release(CLEANUP_LOCK_NAME);
        }
    }

    private CleanupResult expireSubmissionFiles(Submission submission, Instant now) {
        Long submissionId = submission.getId();
        if (!retentionPolicy.isEligibleForDeletion(submission, now)) {
            return new CleanupResult(false, 0, 0);
        }

        List<TeacherResponseFile> responseFiles = responseFileRepository.findBySubmissionId(submissionId);
        int deletedFiles = 0;
        int failedDeletes = 0;

        if (submission.getFileId() != null && !submission.getFileId().isBlank()) {
            if (deleteStoredFile(submissionId, "submission", submission.getStorageProvider(), submission.getFileId())) {
                deletedFiles++;
            } else {
                failedDeletes++;
            }
        }

        for (TeacherResponseFile responseFile : responseFiles) {
            if (responseFile.getFileDeletedAt() == null
                    && responseFile.getFileId() != null
                    && !responseFile.getFileId().isBlank()) {
                if (deleteStoredFile(
                        submissionId,
                        "teacherResponseFile:" + responseFile.getId(),
                        responseFile.getStorageProvider(),
                        responseFile.getFileId()
                )) {
                    deletedFiles++;
                } else {
                    failedDeletes++;
                }
            }
        }

        if (failedDeletes > 0) {
            log.warn("Skipping DB retention update for submissionId={} due to {} failed storage delete(s)", submissionId, failedDeletes);
            return new CleanupResult(false, deletedFiles, failedDeletes);
        }

        // Preserve academic records (Submission row, grade, status, title, reviewedAt, and Remarks)
        // Only clear binary storage references and mark file_deleted_at.
        boolean expired = Boolean.TRUE.equals(transactionTemplate.execute(status -> {
            int expiredResponses = responseFileRepository.expireFilesBySubmissionId(submissionId, now);
            int expiredSubmissions = submissionRepository.expireFileById(submissionId, now);
            if (expiredSubmissions > 0 && submission.getStudent() != null) {
                outboxEventPublisher.publish(
                        DomainEventType.FileDeleted,
                        "Submission",
                        String.valueOf(submissionId),
                        "submission:" + submissionId,
                        Map.of(
                                "submissionId", submissionId,
                                "studentId", submission.getStudent().getId(),
                                "title", submission.getTitle() == null ? "Submission" : submission.getTitle()
                        )
                );
            }
            log.info(
                    "Retention cleanup preserved academic record for submissionId={}; expiredResponses={}, expiredSubmissions={}",
                    submissionId,
                    expiredResponses,
                    expiredSubmissions
            );
            return expiredSubmissions > 0;
        }));

        return new CleanupResult(expired, deletedFiles, 0);
    }

    private boolean deleteStoredFile(Long submissionId, String fileRole, StorageProviderType provider, String fileId) {
        try {
            storageService.deleteFile(provider, fileId);
            log.info("Storage delete succeeded for submissionId={}, fileRole={}, provider={}, fileId={}",
                    submissionId, fileRole, provider, fileId);
            return true;
        } catch (RuntimeException exception) {
            log.error("Storage delete failed for submissionId={}, fileRole={}, provider={}, fileId={}",
                    submissionId, fileRole, provider, fileId, exception);
            return false;
        }
    }

    private String truncate(String message) {
        if (message == null) {
            return "Unknown error";
        }
        return message.length() <= 1000 ? message : message.substring(0, 1000);
    }

    private record CleanupResult(boolean expired, int deletedFiles, int failedDeletes) {
    }
}
