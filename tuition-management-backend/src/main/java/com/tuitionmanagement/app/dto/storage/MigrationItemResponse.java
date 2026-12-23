package com.tuitionmanagement.app.dto.storage;

import com.tuitionmanagement.app.domain.entity.StorageMigrationItem;
import com.tuitionmanagement.app.domain.enums.MigrationItemStatus;
import com.tuitionmanagement.app.domain.enums.StorageProviderType;

public record MigrationItemResponse(
        Long id,
        String entityType,
        Long entityId,
        StorageProviderType sourceProvider,
        String sourceFileId,
        StorageProviderType targetProvider,
        String targetFileId,
        String checksumSha256,
        Long fileSizeBytes,
        boolean verified,
        boolean sourceDeleted,
        MigrationItemStatus status,
        int attemptCount,
        String lastError
) {
    public static MigrationItemResponse from(StorageMigrationItem item) {
        return new MigrationItemResponse(
                item.getId(),
                item.getEntityType(),
                item.getEntityId(),
                item.getSourceProvider(),
                item.getSourceFileId(),
                item.getTargetProvider(),
                item.getTargetFileId(),
                item.getChecksumSha256(),
                item.getFileSizeBytes(),
                item.isVerified(),
                item.isSourceDeleted(),
                item.getStatus(),
                item.getAttemptCount(),
                item.getLastError()
        );
    }
}
