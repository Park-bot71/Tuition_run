package com.tuitionmanagement.app.service.impl;

import com.tuitionmanagement.app.cleanup.SubmissionRetentionPolicy;
import com.tuitionmanagement.app.domain.entity.Submission;
import com.tuitionmanagement.app.domain.entity.TeacherResponseFile;
import com.tuitionmanagement.app.repository.RemarkRepository;
import com.tuitionmanagement.app.repository.SubmissionRepository;
import com.tuitionmanagement.app.repository.TeacherResponseFileRepository;
import com.tuitionmanagement.app.service.StorageService;
import com.tuitionmanagement.app.service.SubmissionCleanupService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class SubmissionCleanupServiceImpl implements SubmissionCleanupService {

    private final SubmissionRepository submissionRepository;
    private final RemarkRepository remarkRepository;
    private final TeacherResponseFileRepository responseFileRepository;
    private final StorageService storageService;
    private final SubmissionRetentionPolicy retentionPolicy;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    @Override
    public int cleanupEligibleSubmissions() {
        Instant now = Instant.now(clock);
        Instant cutoff = retentionPolicy.cutoff(now);
        List<Submission> candidates = submissionRepository.findOldReviewedOrUsedSubmissions(cutoff);

        log.info(
                "Found {} submissions eligible for cleanup; cutoff={}",
                candidates.size(),
                cutoff
        );

        int deletedCount = 0;
        for (Submission submission : candidates) {
            if (cleanupSubmission(submission, now)) {
                deletedCount++;
            }
        }

        return deletedCount;
    }

    private boolean cleanupSubmission(Submission submission, Instant deletedAt) {
        Long submissionId = submission.getId();
        log.info("Attempting cleanup for submissionId={}", submissionId);

        if (!retentionPolicy.isEligibleForDeletion(submission, deletedAt)) {
            log.info("Skipping cleanup for submissionId={} because it is no longer eligible", submissionId);
            return false;
        }

        List<TeacherResponseFile> responseFiles = responseFileRepository.findBySubmissionId(submissionId);
        boolean allStorageDeletesSucceeded = true;

        allStorageDeletesSucceeded &= deleteStoredFile(
                submissionId,
                "submission",
                submission.getFileId()
        );

        for (TeacherResponseFile responseFile : responseFiles) {
            allStorageDeletesSucceeded &= deleteStoredFile(
                    submissionId,
                    "teacherResponseFile:" + responseFile.getId(),
                    responseFile.getFileId()
            );
        }

        if (!allStorageDeletesSucceeded) {
            log.warn("Skipping database cleanup for submissionId={} because one or more storage deletes failed", submissionId);
            return false;
        }

        return Boolean.TRUE.equals(transactionTemplate.execute(status -> {
            int deletedRemarks = remarkRepository.deleteBySubmissionIdForRetention(submissionId);
            int deletedResponseFiles = responseFileRepository.deleteBySubmissionIdForRetention(submissionId);
            int softDeletedSubmissions = submissionRepository.softDeleteById(submissionId, deletedAt);

            log.info(
                    "Database cleanup complete for submissionId={}; deletedRemarks={}, deletedResponseFiles={}, softDeletedSubmissions={}",
                    submissionId,
                    deletedRemarks,
                    deletedResponseFiles,
                    softDeletedSubmissions
            );

            return softDeletedSubmissions > 0;
        }));
    }

    private boolean deleteStoredFile(Long submissionId, String fileRole, String fileId) {
        if (fileId == null || fileId.isBlank()) {
            log.warn(
                    "Skipping storage delete for submissionId={}, fileRole={} because fileId is missing",
                    submissionId,
                    fileRole
            );
            return true;
        }

        log.info(
                "Attempting storage delete for submissionId={}, fileRole={}, fileId={}",
                submissionId,
                fileRole,
                fileId
        );

        try {
            storageService.deleteFile(fileId);
            log.info(
                    "Storage delete succeeded for submissionId={}, fileRole={}, fileId={}",
                    submissionId,
                    fileRole,
                    fileId
            );
            return true;
        } catch (RuntimeException exception) {
            log.error(
                    "Storage delete failed for submissionId={}, fileRole={}, fileId={}",
                    submissionId,
                    fileRole,
                    fileId,
                    exception
            );
            return false;
        }
    }
}
