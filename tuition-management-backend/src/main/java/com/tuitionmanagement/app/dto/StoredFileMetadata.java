package com.tuitionmanagement.app.dto;

import com.tuitionmanagement.app.domain.enums.StorageProviderType;

public record StoredFileMetadata(
        String fileId,
        String fileUrl,
        String originalFilename,
        String contentType,
        Long fileSizeBytes,
        StorageProviderType storageProvider,
        String checksum
) {
    public StoredFileMetadata(
            String fileId,
            String fileUrl,
            String originalFilename,
            String contentType,
            Long fileSizeBytes
    ) {
        this(fileId, fileUrl, originalFilename, contentType, fileSizeBytes, StorageProviderType.CLOUDINARY, null);
    }
}
