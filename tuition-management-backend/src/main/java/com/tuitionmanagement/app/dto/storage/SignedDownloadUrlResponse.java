package com.tuitionmanagement.app.dto.storage;

import com.tuitionmanagement.app.domain.enums.StorageProviderType;

import java.time.Instant;

public record SignedDownloadUrlResponse(
        String url,
        String filename,
        String contentType,
        Long fileSizeBytes,
        StorageProviderType storageProvider,
        Instant expiresAt
) {
}
