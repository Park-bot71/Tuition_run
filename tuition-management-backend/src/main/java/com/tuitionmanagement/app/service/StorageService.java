package com.tuitionmanagement.app.service;

import com.tuitionmanagement.app.domain.enums.StorageProviderType;
import com.tuitionmanagement.app.dto.StoredFileMetadata;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;
import java.util.List;

public interface StorageService {

    StorageProviderType getActiveProvider();

    StoredFileMetadata uploadFile(MultipartFile file, String folder);

    StoredFileMetadata uploadBytes(byte[] content, String objectKey, String originalFilename, String contentType);

    default StoredFileMetadata uploadBytes(
            StorageProviderType provider,
            byte[] content,
            String objectKey,
            String originalFilename,
            String contentType
    ) {
        return uploadBytes(content, objectKey, originalFilename, contentType);
    }

    byte[] downloadFile(String fileId);

    default byte[] downloadFile(StorageProviderType provider, String fileId) {
        return downloadFile(fileId);
    }

    boolean fileExists(String fileId);

    default boolean fileExists(StorageProviderType provider, String fileId) {
        return fileExists(fileId);
    }

    void deleteFile(String fileId);

    default void deleteFile(StorageProviderType provider, String fileId) {
        deleteFile(fileId);
    }

    String getFileUrl(String fileId);

    default String getFileUrl(StorageProviderType provider, String fileId) {
        return getFileUrl(fileId);
    }

    String generateSignedDownloadUrl(String fileId, Duration ttl);

    default String generateSignedDownloadUrl(StorageProviderType provider, String fileId, Duration ttl) {
        return generateSignedDownloadUrl(fileId, ttl);
    }

    List<String> listObjectKeys(String prefix);

    default List<String> listObjectKeys(StorageProviderType provider, String prefix) {
        return listObjectKeys(prefix);
    }
}
