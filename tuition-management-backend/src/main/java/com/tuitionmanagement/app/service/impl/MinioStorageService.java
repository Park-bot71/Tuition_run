package com.tuitionmanagement.app.service.impl;

import com.tuitionmanagement.app.domain.enums.StorageProviderType;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class MinioStorageService extends S3CompatibleStorageService {

    public MinioStorageService(
            MeterRegistry meterRegistry,
            @Value("${storage.minio.endpoint:}") String endpoint,
            @Value("${storage.minio.public-endpoint:}") String publicEndpoint,
            @Value("${storage.minio.bucket:tuition-desk}") String bucket,
            @Value("${storage.minio.access-key:}") String accessKey,
            @Value("${storage.minio.secret-key:}") String secretKey,
            @Value("${storage.minio.region:us-east-1}") String region,
            @Value("${storage.minio.auto-create-bucket:true}") boolean autoCreateBucket
    ) {
        super(meterRegistry, endpoint, publicEndpoint, bucket, accessKey, secretKey, region, autoCreateBucket);
    }

    @Override
    public StorageProviderType getProviderType() {
        return StorageProviderType.MINIO;
    }
}
