package com.tuitionmanagement.app.service.impl;

import com.tuitionmanagement.app.domain.enums.StorageProviderType;
import com.tuitionmanagement.app.dto.StoredFileMetadata;
import com.tuitionmanagement.app.exception.FileStorageException;
import com.tuitionmanagement.app.service.StorageProviderStrategy;
import com.tuitionmanagement.app.service.StorageService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
@Primary
public class StorageServiceRouter implements StorageService {

    private final Map<StorageProviderType, StorageProviderStrategy> strategies = new EnumMap<>(StorageProviderType.class);
    private final StorageProviderType activeProvider;

    public StorageServiceRouter(
            List<StorageProviderStrategy> availableStrategies,
            @Value("${storage.provider:minio}") String activeProviderName
    ) {
        for (StorageProviderStrategy strategy : availableStrategies) {
            this.strategies.put(strategy.getProviderType(), strategy);
        }
        this.activeProvider = parseProvider(activeProviderName);
        if (!this.strategies.containsKey(this.activeProvider)) {
            throw new IllegalStateException("No StorageProviderStrategy bean found for provider: " + this.activeProvider);
        }
    }

    @Override
    public StorageProviderType getActiveProvider() {
        return activeProvider;
    }

    public StorageProviderStrategy getStrategy(StorageProviderType provider) {
        StorageProviderType target = provider == null ? activeProvider : provider;
        StorageProviderStrategy strategy = strategies.get(target);
        if (strategy == null) {
            throw new FileStorageException("Unsupported storage provider: " + target);
        }
        return strategy;
    }

    @Override
    public StoredFileMetadata uploadFile(MultipartFile file, String folder) {
        return getStrategy(activeProvider).uploadFile(file, folder);
    }

    @Override
    public StoredFileMetadata uploadBytes(byte[] content, String objectKey, String originalFilename, String contentType) {
        return getStrategy(activeProvider).uploadBytes(content, objectKey, originalFilename, contentType);
    }

    @Override
    public StoredFileMetadata uploadBytes(
            StorageProviderType provider,
            byte[] content,
            String objectKey,
            String originalFilename,
            String contentType
    ) {
        return getStrategy(provider).uploadBytes(content, objectKey, originalFilename, contentType);
    }

    @Override
    public byte[] downloadFile(String fileId) {
        return getStrategy(activeProvider).downloadFile(fileId);
    }

    @Override
    public byte[] downloadFile(StorageProviderType provider, String fileId) {
        return getStrategy(provider).downloadFile(fileId);
    }

    @Override
    public boolean fileExists(String fileId) {
        return getStrategy(activeProvider).fileExists(fileId);
    }

    @Override
    public boolean fileExists(StorageProviderType provider, String fileId) {
        return getStrategy(provider).fileExists(fileId);
    }

    @Override
    public void deleteFile(String fileId) {
        getStrategy(activeProvider).deleteFile(fileId);
    }

    @Override
    public void deleteFile(StorageProviderType provider, String fileId) {
        getStrategy(provider).deleteFile(fileId);
    }

    @Override
    public String getFileUrl(String fileId) {
        return getStrategy(activeProvider).getFileUrl(fileId);
    }

    @Override
    public String getFileUrl(StorageProviderType provider, String fileId) {
        return getStrategy(provider).getFileUrl(fileId);
    }

    @Override
    public String generateSignedDownloadUrl(String fileId, Duration ttl) {
        return getStrategy(activeProvider).generateSignedDownloadUrl(fileId, ttl);
    }

    @Override
    public String generateSignedDownloadUrl(StorageProviderType provider, String fileId, Duration ttl) {
        return getStrategy(provider).generateSignedDownloadUrl(fileId, ttl);
    }

    @Override
    public List<String> listObjectKeys(String prefix) {
        return getStrategy(activeProvider).listObjectKeys(prefix);
    }

    @Override
    public List<String> listObjectKeys(StorageProviderType provider, String prefix) {
        return getStrategy(provider).listObjectKeys(prefix);
    }

    private StorageProviderType parseProvider(String name) {
        try {
            return StorageProviderType.valueOf(name.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException exception) {
            throw new IllegalStateException("Invalid storage.provider value: " + name + ". Expected CLOUDINARY, R2, or MINIO", exception);
        }
    }
}
