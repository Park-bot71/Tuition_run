package com.tuitionmanagement.app.service;

import com.tuitionmanagement.app.domain.entity.StorageMigrationItem;
import com.tuitionmanagement.app.domain.entity.StorageMigrationJob;
import com.tuitionmanagement.app.domain.entity.Submission;
import com.tuitionmanagement.app.domain.entity.TeacherResponseFile;
import com.tuitionmanagement.app.domain.enums.MigrationItemStatus;
import com.tuitionmanagement.app.domain.enums.MigrationJobStatus;
import com.tuitionmanagement.app.domain.enums.StorageProviderType;
import com.tuitionmanagement.app.dto.StoredFileMetadata;
import com.tuitionmanagement.app.dto.storage.CreateMigrationRequest;
import com.tuitionmanagement.app.dto.storage.MigrationItemResponse;
import com.tuitionmanagement.app.dto.storage.MigrationJobResponse;
import com.tuitionmanagement.app.exception.BadRequestException;
import com.tuitionmanagement.app.exception.ResourceNotFoundException;
import com.tuitionmanagement.app.repository.StorageMigrationItemRepository;
import com.tuitionmanagement.app.repository.StorageMigrationJobRepository;
import com.tuitionmanagement.app.repository.SubmissionRepository;
import com.tuitionmanagement.app.repository.TeacherResponseFileRepository;
import com.tuitionmanagement.app.service.impl.StorageObjectSupport;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

@Service
@RequiredArgsConstructor
@Slf4j
public class StorageMigrationService {

    private static final String ENTITY_SUBMISSION = "SUBMISSION";
    private static final String ENTITY_RESPONSE_FILE = "TEACHER_RESPONSE_FILE";

    private final StorageService storageService;
    private final StorageMigrationJobRepository jobRepository;
    private final StorageMigrationItemRepository itemRepository;
    private final SubmissionRepository submissionRepository;
    private final TeacherResponseFileRepository responseFileRepository;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    public MigrationJobResponse startMigration(CreateMigrationRequest request, boolean async) {
        if (request.sourceProvider() == request.targetProvider()) {
            throw new BadRequestException("Source and target storage providers must be different");
        }

        StorageMigrationJob job = createJobWithItems(request);
        if (async) {
            CompletableFuture.runAsync(() -> executeMigrationJob(job.getId(), false));
            return getJob(job.getId());
        }
        executeMigrationJob(job.getId(), false);
        return getJob(job.getId());
    }

    public MigrationJobResponse retryFailedItems(Long jobId) {
        StorageMigrationJob job = jobRepository.findById(jobId)
                .orElseThrow(() -> new ResourceNotFoundException("Migration job not found"));
        if (job.getStatus() == MigrationJobStatus.ROLLED_BACK) {
            throw new BadRequestException("Cannot retry a rolled-back migration job");
        }
        executeMigrationJob(jobId, true);
        return getJob(jobId);
    }

    public MigrationJobResponse rollbackJob(Long jobId) {
        StorageMigrationJob job = jobRepository.findById(jobId)
                .orElseThrow(() -> new ResourceNotFoundException("Migration job not found"));
        List<StorageMigrationItem> items = itemRepository.findByJobIdOrderByIdAsc(jobId);

        int rollbackErrors = 0;
        for (StorageMigrationItem item : items) {
            if (item.getStatus() != MigrationItemStatus.MIGRATED) {
                continue;
            }
            if (item.isSourceDeleted()) {
                item.setLastError("Cannot rollback automatically because source file was deleted");
                itemRepository.save(item);
                rollbackErrors++;
                continue;
            }

            try {
                restoreEntityReference(item);
                if (item.getTargetFileId() != null) {
                    storageService.deleteFile(item.getTargetProvider(), item.getTargetFileId());
                }
                item.setStatus(MigrationItemStatus.ROLLED_BACK);
                item.setLastError(null);
                itemRepository.save(item);
            } catch (RuntimeException exception) {
                item.setLastError(truncate(exception.getMessage()));
                itemRepository.save(item);
                rollbackErrors++;
            }
        }

        job.setStatus(rollbackErrors == 0 ? MigrationJobStatus.ROLLED_BACK : MigrationJobStatus.COMPLETED_WITH_ERRORS);
        job.setErrorSummary(rollbackErrors == 0 ? null : rollbackErrors + " item(s) could not be rolled back");
        job.setCompletedAt(Instant.now(clock));
        jobRepository.save(job);
        return getJob(jobId);
    }

    @Transactional(readOnly = true)
    public MigrationJobResponse getJob(Long jobId) {
        StorageMigrationJob job = jobRepository.findById(jobId)
                .orElseThrow(() -> new ResourceNotFoundException("Migration job not found"));
        List<MigrationItemResponse> items = itemRepository.findByJobIdOrderByIdAsc(jobId)
                .stream()
                .map(MigrationItemResponse::from)
                .toList();
        return MigrationJobResponse.from(job, items);
    }

    @Transactional(readOnly = true)
    public List<MigrationJobResponse> listJobs() {
        return jobRepository.findAllByOrderByCreatedAtDesc()
                .stream()
                .map(job -> MigrationJobResponse.from(job, List.of()))
                .toList();
    }

    private StorageMigrationJob createJobWithItems(CreateMigrationRequest request) {
        return transactionTemplate.execute(status -> {
            StorageMigrationJob job = new StorageMigrationJob();
            job.setSourceProvider(request.sourceProvider());
            job.setTargetProvider(request.targetProvider());
            job.setStatus(MigrationJobStatus.PENDING);
            job.setDeleteSourceAfterVerify(request.deleteSourceAfterVerify());
            job.setStartedAt(Instant.now(clock));
            job = jobRepository.save(job);

            List<StorageMigrationItem> items = new ArrayList<>();
            for (Submission submission : submissionRepository.findActiveByStorageProvider(request.sourceProvider())) {
                items.add(buildItem(
                        job,
                        ENTITY_SUBMISSION,
                        submission.getId(),
                        submission.getStorageProvider(),
                        submission.getFileId(),
                        submission.getFileUrl(),
                        request.targetProvider(),
                        submission.getFileSizeBytes()
                ));
            }
            for (TeacherResponseFile file : responseFileRepository.findActiveByStorageProvider(request.sourceProvider())) {
                items.add(buildItem(
                        job,
                        ENTITY_RESPONSE_FILE,
                        file.getId(),
                        file.getStorageProvider(),
                        file.getFileId(),
                        file.getFileUrl(),
                        request.targetProvider(),
                        file.getFileSizeBytes()
                ));
            }

            itemRepository.saveAll(items);
            job.setTotalItems(items.size());
            return jobRepository.save(job);
        });
    }

    private void executeMigrationJob(Long jobId, boolean failedOnly) {
        StorageMigrationJob job = jobRepository.findById(jobId).orElseThrow();
        job.setStatus(MigrationJobStatus.RUNNING);
        if (job.getStartedAt() == null) {
            job.setStartedAt(Instant.now(clock));
        }
        jobRepository.save(job);

        List<StorageMigrationItem> items = failedOnly
                ? itemRepository.findByJobIdAndStatusOrderByIdAsc(jobId, MigrationItemStatus.FAILED)
                : itemRepository.findByJobIdOrderByIdAsc(jobId);

        for (StorageMigrationItem item : items) {
            if (item.getStatus() == MigrationItemStatus.MIGRATED || item.getStatus() == MigrationItemStatus.SKIPPED) {
                continue;
            }
            migrateSingleItem(job, item);
        }

        List<StorageMigrationItem> allItems = itemRepository.findByJobIdOrderByIdAsc(jobId);
        int migrated = 0;
        int failed = 0;
        int skipped = 0;
        for (StorageMigrationItem item : allItems) {
            switch (item.getStatus()) {
                case MIGRATED -> migrated++;
                case FAILED -> failed++;
                case SKIPPED -> skipped++;
                default -> {
                }
            }
        }
        job.setTotalItems(allItems.size());
        job.setMigratedItems(migrated);
        job.setFailedItems(failed);
        job.setSkippedItems(skipped);
        job.setCompletedAt(Instant.now(clock));
        job.setStatus(failed == 0
                ? MigrationJobStatus.COMPLETED
                : (migrated > 0 ? MigrationJobStatus.COMPLETED_WITH_ERRORS : MigrationJobStatus.FAILED));
        job.setErrorSummary(failed == 0 ? null : failed + " file(s) failed migration");
        jobRepository.save(job);
    }

    private void migrateSingleItem(StorageMigrationJob job, StorageMigrationItem item) {
        item.setAttemptCount(item.getAttemptCount() + 1);
        try {
            byte[] content = storageService.downloadFile(item.getSourceProvider(), item.getSourceFileId());
            String sourceChecksum = StorageObjectSupport.sha256Hex(content);
            String filename = extractFilename(item.getSourceFileId());
            String contentType = resolveContentType(item);

            StoredFileMetadata uploaded = storageService.uploadBytes(
                    item.getTargetProvider(),
                    content,
                    item.getSourceFileId(),
                    filename,
                    contentType
            );

            boolean exists = storageService.fileExists(item.getTargetProvider(), uploaded.fileId());
            if (!exists || uploaded.fileSizeBytes() != content.length) {
                throw new IllegalStateException("Target object verification failed for " + uploaded.fileId());
            }
            if (uploaded.checksum() != null && !sourceChecksum.equals(uploaded.checksum())) {
                throw new IllegalStateException("Checksum mismatch after migration for " + uploaded.fileId());
            }

            item.setTargetFileId(uploaded.fileId());
            item.setTargetFileUrl(uploaded.fileUrl());
            item.setChecksumSha256(sourceChecksum);
            item.setFileSizeBytes((long) content.length);
            item.setVerified(true);

            updateEntityReference(item, uploaded);

            if (job.isDeleteSourceAfterVerify()) {
                storageService.deleteFile(item.getSourceProvider(), item.getSourceFileId());
                item.setSourceDeleted(true);
            }

            item.setStatus(MigrationItemStatus.MIGRATED);
            item.setLastError(null);
            itemRepository.save(item);
        } catch (RuntimeException exception) {
            log.error("Storage migration failed for job={} entity={}:{}", job.getId(), item.getEntityType(), item.getEntityId(), exception);
            item.setStatus(MigrationItemStatus.FAILED);
            item.setLastError(truncate(exception.getMessage()));
            itemRepository.save(item);
        }
    }

    private void updateEntityReference(StorageMigrationItem item, StoredFileMetadata uploaded) {
        transactionTemplate.executeWithoutResult(status -> {
            if (ENTITY_SUBMISSION.equals(item.getEntityType())) {
                submissionRepository.findById(item.getEntityId()).ifPresent(submission -> {
                    submission.setStorageProvider(item.getTargetProvider());
                    submission.setFileId(uploaded.fileId());
                    submission.setFileUrl(uploaded.fileUrl());
                    submission.setFileChecksum(item.getChecksumSha256());
                    submissionRepository.save(submission);
                });
            } else if (ENTITY_RESPONSE_FILE.equals(item.getEntityType())) {
                responseFileRepository.findById(item.getEntityId()).ifPresent(file -> {
                    file.setStorageProvider(item.getTargetProvider());
                    file.setFileId(uploaded.fileId());
                    file.setFileUrl(uploaded.fileUrl());
                    file.setFileChecksum(item.getChecksumSha256());
                    responseFileRepository.save(file);
                });
            }
        });
    }

    private void restoreEntityReference(StorageMigrationItem item) {
        transactionTemplate.executeWithoutResult(status -> {
            if (ENTITY_SUBMISSION.equals(item.getEntityType())) {
                submissionRepository.findById(item.getEntityId()).ifPresent(submission -> {
                    submission.setStorageProvider(item.getSourceProvider());
                    submission.setFileId(item.getSourceFileId());
                    submission.setFileUrl(item.getSourceFileUrl());
                    submissionRepository.save(submission);
                });
            } else if (ENTITY_RESPONSE_FILE.equals(item.getEntityType())) {
                responseFileRepository.findById(item.getEntityId()).ifPresent(file -> {
                    file.setStorageProvider(item.getSourceProvider());
                    file.setFileId(item.getSourceFileId());
                    file.setFileUrl(item.getSourceFileUrl());
                    responseFileRepository.save(file);
                });
            }
        });
    }

    private StorageMigrationItem buildItem(
            StorageMigrationJob job,
            String entityType,
            Long entityId,
            StorageProviderType sourceProvider,
            String sourceFileId,
            String sourceFileUrl,
            StorageProviderType targetProvider,
            Long fileSizeBytes
    ) {
        StorageMigrationItem item = new StorageMigrationItem();
        item.setJob(job);
        item.setEntityType(entityType);
        item.setEntityId(entityId);
        item.setSourceProvider(sourceProvider);
        item.setSourceFileId(sourceFileId);
        item.setSourceFileUrl(sourceFileUrl);
        item.setTargetProvider(targetProvider);
        item.setFileSizeBytes(fileSizeBytes);
        item.setStatus(MigrationItemStatus.PENDING);
        return item;
    }

    private String resolveContentType(StorageMigrationItem item) {
        if (ENTITY_SUBMISSION.equals(item.getEntityType())) {
            return submissionRepository.findById(item.getEntityId())
                    .map(Submission::getContentType)
                    .orElse("application/pdf");
        }
        return responseFileRepository.findById(item.getEntityId())
                .map(TeacherResponseFile::getContentType)
                .orElse("application/octet-stream");
    }

    private String extractFilename(String key) {
        if (key == null || key.isBlank()) {
            return "file";
        }
        int slash = key.lastIndexOf('/');
        return slash >= 0 && slash + 1 < key.length() ? key.substring(slash + 1) : key;
    }

    private String truncate(String message) {
        if (message == null) {
            return "Unknown error";
        }
        return message.length() <= 1000 ? message : message.substring(0, 1000);
    }
}
