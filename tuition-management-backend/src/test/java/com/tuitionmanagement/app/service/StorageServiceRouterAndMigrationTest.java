package com.tuitionmanagement.app.service;

import com.tuitionmanagement.app.domain.entity.StorageMigrationItem;
import com.tuitionmanagement.app.domain.entity.StorageMigrationJob;
import com.tuitionmanagement.app.domain.entity.Submission;
import com.tuitionmanagement.app.domain.enums.MigrationItemStatus;
import com.tuitionmanagement.app.domain.enums.MigrationJobStatus;
import com.tuitionmanagement.app.domain.enums.StorageProviderType;
import com.tuitionmanagement.app.dto.StoredFileMetadata;
import com.tuitionmanagement.app.dto.storage.CreateMigrationRequest;
import com.tuitionmanagement.app.dto.storage.MigrationJobResponse;
import com.tuitionmanagement.app.exception.FileStorageException;
import com.tuitionmanagement.app.repository.StorageMigrationItemRepository;
import com.tuitionmanagement.app.repository.StorageMigrationJobRepository;
import com.tuitionmanagement.app.repository.SubmissionRepository;
import com.tuitionmanagement.app.repository.TeacherResponseFileRepository;
import com.tuitionmanagement.app.service.impl.StorageObjectSupport;
import com.tuitionmanagement.app.service.impl.StorageServiceRouter;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class StorageServiceRouterAndMigrationTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-12-21T00:00:00Z"), ZoneOffset.UTC);

    @Test
    void switchesProviderAndSupportsMigrationRetryAndRollback() {
        InMemoryStorageStrategy source = new InMemoryStorageStrategy(StorageProviderType.CLOUDINARY);
        InMemoryStorageStrategy target = new InMemoryStorageStrategy(StorageProviderType.MINIO);
        StorageServiceRouter router = new StorageServiceRouter(List.of(source, target), "minio");

        byte[] pdfBytes = "%PDF-1.4 sample assignment".getBytes(StandardCharsets.UTF_8);
        StoredFileMetadata uploaded = source.uploadBytes(pdfBytes, "students/1/hw.pdf", "hw.pdf", "application/pdf");

        Submission submission = new Submission();
        ReflectionTestUtils.setField(submission, "id", 10L);
        submission.setStorageProvider(StorageProviderType.CLOUDINARY);
        submission.setFileId(uploaded.fileId());
        submission.setFileUrl(uploaded.fileUrl());
        submission.setContentType("application/pdf");
        submission.setFileSizeBytes((long) pdfBytes.length);

        StorageMigrationJobRepository jobRepo = mock(StorageMigrationJobRepository.class);
        StorageMigrationItemRepository itemRepo = mock(StorageMigrationItemRepository.class);
        SubmissionRepository submissionRepo = mock(SubmissionRepository.class);
        TeacherResponseFileRepository responseRepo = mock(TeacherResponseFileRepository.class);

        Map<Long, StorageMigrationJob> jobs = new HashMap<>();
        List<StorageMigrationItem> items = new ArrayList<>();

        when(jobRepo.save(any(StorageMigrationJob.class))).thenAnswer(inv -> {
            StorageMigrationJob j = inv.getArgument(0);
            if (j.getId() == null) ReflectionTestUtils.setField(j, "id", 1L);
            jobs.put(j.getId(), j);
            return j;
        });
        when(jobRepo.findById(1L)).thenAnswer(inv -> Optional.ofNullable(jobs.get(1L)));
        when(itemRepo.saveAll(anyList())).thenAnswer(inv -> {
            List<StorageMigrationItem> list = inv.getArgument(0);
            long seq = 1;
            for (StorageMigrationItem item : list) {
                if (item.getId() == null) ReflectionTestUtils.setField(item, "id", seq++);
                items.add(item);
            }
            return list;
        });
        when(itemRepo.save(any(StorageMigrationItem.class))).thenAnswer(inv -> inv.getArgument(0));
        when(itemRepo.findByJobIdOrderByIdAsc(1L)).thenReturn(items);
        when(itemRepo.findByJobIdAndStatusOrderByIdAsc(1L, MigrationItemStatus.FAILED))
                .thenAnswer(inv -> items.stream().filter(i -> i.getStatus() == MigrationItemStatus.FAILED).toList());
        when(submissionRepo.findActiveByStorageProvider(StorageProviderType.CLOUDINARY)).thenReturn(List.of(submission));
        when(submissionRepo.findById(10L)).thenReturn(Optional.of(submission));
        when(responseRepo.findActiveByStorageProvider(StorageProviderType.CLOUDINARY)).thenReturn(List.of());

        TransactionTemplate txTemplate = inlineTxTemplate();
        StorageMigrationService migrationService = new StorageMigrationService(
                router, jobRepo, itemRepo, submissionRepo, responseRepo, txTemplate, FIXED_CLOCK
        );

        // Simulate transient target failure first
        target.failUploads.set(true);
        MigrationJobResponse failedRun = migrationService.startMigration(
                new CreateMigrationRequest(StorageProviderType.CLOUDINARY, StorageProviderType.MINIO, false),
                false
        );
        assertThat(failedRun.status()).isEqualTo(MigrationJobStatus.FAILED);
        assertThat(failedRun.failedItems()).isEqualTo(1);
        assertThat(submission.getStorageProvider()).isEqualTo(StorageProviderType.CLOUDINARY);

        // Retry succeeds once target recovers
        target.failUploads.set(false);
        MigrationJobResponse retriedRun = migrationService.retryFailedItems(1L);
        assertThat(retriedRun.status()).isEqualTo(MigrationJobStatus.COMPLETED);
        assertThat(retriedRun.migratedItems()).isEqualTo(1);
        assertThat(submission.getStorageProvider()).isEqualTo(StorageProviderType.MINIO);
        assertThat(target.fileExists(uploaded.fileId())).isTrue();
        assertThat(router.downloadFile(StorageProviderType.MINIO, uploaded.fileId())).isEqualTo(pdfBytes);

        // Rollback restores source reference and removes target copy
        MigrationJobResponse rolledBack = migrationService.rollbackJob(1L);
        assertThat(rolledBack.status()).isEqualTo(MigrationJobStatus.ROLLED_BACK);
        assertThat(submission.getStorageProvider()).isEqualTo(StorageProviderType.CLOUDINARY);
        assertThat(target.fileExists(uploaded.fileId())).isFalse();
        assertThat(source.fileExists(uploaded.fileId())).isTrue();
    }

    private TransactionTemplate inlineTxTemplate() {
        return new TransactionTemplate() {
            @Override
            public <T> T execute(TransactionCallback<T> action) {
                return action.doInTransaction(new SimpleTransactionStatus());
            }

            @Override
            public void executeWithoutResult(Consumer<TransactionStatus> action) {
                action.accept(new SimpleTransactionStatus());
            }
        };
    }

    private static final class InMemoryStorageStrategy implements StorageProviderStrategy {
        private final StorageProviderType type;
        private final Map<String, byte[]> store = new HashMap<>();
        final AtomicBoolean failUploads = new AtomicBoolean(false);

        InMemoryStorageStrategy(StorageProviderType type) {
            this.type = type;
        }

        @Override
        public StorageProviderType getProviderType() {
            return type;
        }

        @Override
        public boolean isConfigured() {
            return true;
        }

        @Override
        public StoredFileMetadata uploadFile(MultipartFile file, String folder) {
            throw new UnsupportedOperationException();
        }

        @Override
        public StoredFileMetadata uploadBytes(byte[] content, String objectKey, String originalFilename, String contentType) {
            if (failUploads.get()) {
                throw new FileStorageException("Simulated target failure");
            }
            store.put(objectKey, content);
            return new StoredFileMetadata(
                    objectKey,
                    getFileUrl(objectKey),
                    originalFilename,
                    contentType,
                    (long) content.length,
                    type,
                    StorageObjectSupport.sha256Hex(content)
            );
        }

        @Override
        public byte[] downloadFile(String fileId) {
            byte[] data = store.get(fileId);
            if (data == null) throw new FileStorageException("Not found");
            return data;
        }

        @Override
        public boolean fileExists(String fileId) {
            return store.containsKey(fileId);
        }

        @Override
        public void deleteFile(String fileId) {
            store.remove(fileId);
        }

        @Override
        public String getFileUrl(String fileId) {
            return "http://" + type.name().toLowerCase() + ".local/" + fileId;
        }

        @Override
        public String generateSignedDownloadUrl(String fileId, Duration ttl) {
            return getFileUrl(fileId) + "?signed=true&ttl=" + ttl.toSeconds();
        }

        @Override
        public List<String> listObjectKeys(String prefix) {
            return List.copyOf(store.keySet());
        }
    }
}
