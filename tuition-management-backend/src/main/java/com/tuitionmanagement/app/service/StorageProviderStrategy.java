package com.tuitionmanagement.app.service;

import com.tuitionmanagement.app.domain.enums.StorageProviderType;
import com.tuitionmanagement.app.dto.StoredFileMetadata;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;
import java.util.List;

public interface StorageProviderStrategy {

    StorageProviderType getProviderType();

    boolean isConfigured();

    StoredFileMetadata uploadFile(MultipartFile file, String folder);

    StoredFileMetadata uploadBytes(byte[] content, String objectKey, String originalFilename, String contentType);

    byte[] downloadFile(String fileId);

    boolean fileExists(String fileId);

    void deleteFile(String fileId);

    String getFileUrl(String fileId);

    String generateSignedDownloadUrl(String fileId, Duration ttl);

    List<String> listObjectKeys(String prefix);
}
