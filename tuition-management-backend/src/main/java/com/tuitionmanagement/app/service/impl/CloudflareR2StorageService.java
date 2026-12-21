package com.tuitionmanagement.app.service.impl;

import com.tuitionmanagement.app.domain.enums.StorageProviderType;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class CloudflareR2StorageService extends S3CompatibleStorageService {

    private final String publicBaseUrl;

    public CloudflareR2StorageService(
            MeterRegistry meterRegistry,
            @Value("${storage.r2.endpoint:}") String endpoint,
            @Value("${storage.r2.bucket:}") String bucket,
            @Value("${storage.r2.access-key-id:}") String accessKeyId,
            @Value("${storage.r2.secret-access-key:}") String secretAccessKey,
            @Value("${storage.r2.region:auto}") String region,
            @Value("${storage.r2.public-base-url:}") String publicBaseUrl
    ) {
        super(meterRegistry, endpoint, endpoint, bucket, accessKeyId, secretAccessKey, region, false);
        this.publicBaseUrl = publicBaseUrl;
    }

    @Override
    public StorageProviderType getProviderType() {
        return StorageProviderType.R2;
    }

    @Override
    public String getFileUrl(String fileId) {
        if (publicBaseUrl != null && !publicBaseUrl.isBlank()) {
            return publicBaseUrl.replaceAll("/+$", "") + "/" + fileId;
        }
        return super.getFileUrl(fileId);
    }
}
