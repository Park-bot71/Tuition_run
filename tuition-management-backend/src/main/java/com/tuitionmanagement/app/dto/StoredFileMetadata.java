package com.tuitionmanagement.app.dto;

public record StoredFileMetadata(
        String fileId,
        String fileUrl,
        String originalFilename,
        String contentType,
        Long fileSizeBytes
) {
}
