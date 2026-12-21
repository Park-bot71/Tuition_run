package com.tuitionmanagement.app.service.impl;

import com.tuitionmanagement.app.cleanup.SubmissionRetentionPolicy;
import com.tuitionmanagement.app.domain.entity.CleanupJobRun;
import com.tuitionmanagement.app.domain.entity.Submission;
import com.tuitionmanagement.app.domain.enums.StorageProviderType;
import com.tuitionmanagement.app.event.OutboxEventPublisher;
import com.tuitionmanagement.app.exception.FileStorageException;
import com.tuitionmanagement.app.repository.CleanupJobRunRepository;
import com.tuitionmanagement.app.repository.SubmissionRepository;
import com.tuitionmanagement.app.repository.TeacherResponseFileRepository;
import com.tuitionmanagement.app.service.DistributedLockService;
import com.tuitionmanagement.app.service.StorageOrphanCleanupService;
import com.tuitionmanagement.app.service.StorageService;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SubmissionCleanupServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-12-21T02:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    @Test
    void skipsExecutionWhenAnotherReplicaHoldsLock() {
        SubmissionRepository submissionRepo = mock(SubmissionRepository.class);
        TeacherResponseFileRepository responseRepo = mock(TeacherResponseFileRepository.class);
        CleanupJobRunRepository runRepo = mock(CleanupJobRunRepository.class);
        StorageService storage = mock(StorageService.class);
        StorageOrphanCleanupService orphanService = mock(StorageOrphanCleanupService.class);
        DistributedLockService lockService = mock(DistributedLockService.class);

        when(lockService.tryAcquire(eq(SubmissionCleanupServiceImpl.CLEANUP_LOCK_NAME), any())).thenReturn(false);

        SubmissionCleanupServiceImpl service = new SubmissionCleanupServiceImpl(
                submissionRepo, responseRepo, runRepo, storage, orphanService,
                new SubmissionRetentionPolicy(Duration.ofDays(10)), lockService,
                inlineTxTemplate(), mock(OutboxEventPublisher.class), new SimpleMeterRegistry(), CLOCK
        );

        assertThat(service.cleanupEligibleSubmissions("SCHEDULED")).isZero();
        verify(submissionRepo, never()).findOldReviewedOrUsedSubmissions(any());
        verify(lockService, never()).release(any());
    }

    @Test
    void expiresFilesWithoutSoftDeletingSubmissionAndSkipsDbUpdateOnStorageFailure() {
        SubmissionRepository submissionRepo = mock(SubmissionRepository.class);
        TeacherResponseFileRepository responseRepo = mock(TeacherResponseFileRepository.class);
        CleanupJobRunRepository runRepo = mock(CleanupJobRunRepository.class);
        StorageService storage = mock(StorageService.class);
        StorageOrphanCleanupService orphanService = mock(StorageOrphanCleanupService.class);
        DistributedLockService lockService = mock(DistributedLockService.class);

        when(lockService.tryAcquire(any(), any())).thenReturn(true);
        when(lockService.getInstanceId()).thenReturn("pod-1");
        when(runRepo.save(any(CleanupJobRun.class))).thenAnswer(inv -> inv.getArgument(0));
        when(orphanService.cleanupOrphans()).thenReturn(0);

        Submission okSub = new Submission();
        ReflectionTestUtils.setField(okSub, "id", 1L);
        okSub.setStorageProvider(StorageProviderType.MINIO);
        okSub.setFileId("students/1/ok.pdf");
        okSub.setReviewedAt(NOW.minus(Duration.ofDays(11)));

        Submission failingSub = new Submission();
        ReflectionTestUtils.setField(failingSub, "id", 2L);
        failingSub.setStorageProvider(StorageProviderType.MINIO);
        failingSub.setFileId("students/2/fail.pdf");
        failingSub.setReviewedAt(NOW.minus(Duration.ofDays(12)));

        when(submissionRepo.findOldReviewedOrUsedSubmissions(any())).thenReturn(List.of(okSub, failingSub));
        when(responseRepo.findBySubmissionId(any())).thenReturn(List.of());
        when(submissionRepo.expireFileById(1L, NOW)).thenReturn(1);
        doThrow(new FileStorageException("MinIO down")).when(storage).deleteFile(StorageProviderType.MINIO, "students/2/fail.pdf");

        SubmissionCleanupServiceImpl service = new SubmissionCleanupServiceImpl(
                submissionRepo, responseRepo, runRepo, storage, orphanService,
                new SubmissionRetentionPolicy(Duration.ofDays(10)), lockService,
                inlineTxTemplate(), mock(OutboxEventPublisher.class), new SimpleMeterRegistry(), CLOCK
        );

        int expired = service.cleanupEligibleSubmissions("CRONJOB");

        assertThat(expired).isEqualTo(1);
        verify(submissionRepo).expireFileById(1L, NOW);
        verify(submissionRepo, never()).softDeleteById(any(), any());
        verify(submissionRepo, never()).expireFileById(2L, NOW);
        verify(lockService).release(SubmissionCleanupServiceImpl.CLEANUP_LOCK_NAME);
    }

    private TransactionTemplate inlineTxTemplate() {
        return new TransactionTemplate() {
            @Override
            public <T> T execute(TransactionCallback<T> action) {
                return action.doInTransaction(new SimpleTransactionStatus());
            }
        };
    }
}
