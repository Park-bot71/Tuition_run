package com.tuitionmanagement.app.dto.storage;

import com.tuitionmanagement.app.domain.entity.StorageMigrationJob;
import com.tuitionmanagement.app.domain.enums.MigrationJobStatus;
import com.tuitionmanagement.app.domain.enums.StorageProviderType;

import java.time.Instant;
import java.util.List;

public record MigrationJobResponse(
        Long id,
        StorageProviderType sourceProvider,
        StorageProviderType targetProvider,
        MigrationJobStatus status,
        boolean deleteSourceAfterVerify,
        int totalItems,
        int migratedItems,
        int failedItems,
        int skippedItems,
        Instant startedAt,
        Instant completedAt,
        String errorSummary,
        List<MigrationItemResponse> items
) {
    public static MigrationJobResponse from(StorageMigrationJob job, List<MigrationItemResponse> items) {
        return new MigrationJobResponse(
                job.getId(),
                job.getSourceProvider(),
                job.getTargetProvider(),
                job.getStatus(),
                job.isDeleteSourceAfterVerify(),
                job.getTotalItems(),
                job.getMigratedItems(),
                job.getFailedItems(),
                job.getSkippedItems(),
                job.getStartedAt(),
                job.getCompletedAt(),
                job.getErrorSummary(),
                items
        );
    }
}
