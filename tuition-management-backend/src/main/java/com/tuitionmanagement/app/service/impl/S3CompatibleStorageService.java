package com.tuitionmanagement.app.service.impl;

import com.tuitionmanagement.app.domain.enums.StorageProviderType;
import com.tuitionmanagement.app.dto.StoredFileMetadata;
import com.tuitionmanagement.app.exception.FileStorageException;
import com.tuitionmanagement.app.service.StorageProviderStrategy;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Response;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.S3Object;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Slf4j
public abstract class S3CompatibleStorageService implements StorageProviderStrategy {

    private final MeterRegistry meterRegistry;
    private final String endpoint;
    private final String publicEndpoint;
    private final String bucket;
    private final String accessKey;
    private final String secretKey;
    private final String region;
    private final boolean autoCreateBucket;

    private volatile S3Client s3Client;
    private volatile S3Presigner s3Presigner;
    private volatile boolean bucketVerified;

    protected S3CompatibleStorageService(
            MeterRegistry meterRegistry,
            String endpoint,
            String publicEndpoint,
            String bucket,
            String accessKey,
            String secretKey,
            String region,
            boolean autoCreateBucket
    ) {
        this.meterRegistry = meterRegistry;
        this.endpoint = endpoint;
        this.publicEndpoint = (publicEndpoint == null || publicEndpoint.isBlank()) ? endpoint : publicEndpoint;
        this.bucket = bucket;
        this.accessKey = accessKey;
        this.secretKey = secretKey;
        this.region = (region == null || region.isBlank()) ? "us-east-1" : region;
        this.autoCreateBucket = autoCreateBucket;
    }

    @Override
    public boolean isConfigured() {
        return !isBlank(endpoint) && !isBlank(bucket) && !isBlank(accessKey) && !isBlank(secretKey);
    }

    @Override
    public StoredFileMetadata uploadFile(MultipartFile file, String folder) {
        String filename = StorageObjectSupport.sanitizeFilename(file.getOriginalFilename());
        String key = StorageObjectSupport.buildObjectKey(folder, filename);
        try {
            byte[] bytes = file.getBytes();
            String contentType = file.getContentType() == null || file.getContentType().isBlank()
                    ? "application/octet-stream"
                    : file.getContentType();
            return uploadBytes(bytes, key, filename, contentType);
        } catch (IOException exception) {
            recordMetric("upload", "failure");
            throw new FileStorageException("Unable to read uploaded file bytes", exception);
        }
    }

    @Override
    public StoredFileMetadata uploadBytes(byte[] content, String objectKey, String originalFilename, String contentType) {
        assertConfigured();
        ensureBucketExists();
        String safeName = StorageObjectSupport.sanitizeFilename(originalFilename);
        String checksum = StorageObjectSupport.sha256Hex(content);
        String resolvedContentType = isBlank(contentType) ? "application/octet-stream" : contentType;
        try {
            PutObjectRequest request = PutObjectRequest.builder()
                    .bucket(bucket)
                    .key(objectKey)
                    .contentType(resolvedContentType)
                    .metadata(Map.of(
                            "original-filename", safeName,
                            "sha256", checksum
                    ))
                    .build();

            getClient().putObject(request, RequestBody.fromBytes(content));
            recordMetric("upload", "success");
            return new StoredFileMetadata(
                    objectKey,
                    getFileUrl(objectKey),
                    safeName,
                    resolvedContentType,
                    (long) content.length,
                    getProviderType(),
                    checksum
            );
        } catch (RuntimeException exception) {
            recordMetric("upload", "failure");
            throw new FileStorageException("Failed to upload file to " + getProviderType(), exception);
        }
    }

    @Override
    public byte[] downloadFile(String fileId) {
        assertConfigured();
        try {
            GetObjectRequest request = GetObjectRequest.builder()
                    .bucket(bucket)
                    .key(fileId)
                    .build();
            ResponseBytes<GetObjectResponse> response = getClient().getObjectAsBytes(request);
            return response.asByteArray();
        } catch (NoSuchKeyException exception) {
            throw new FileStorageException("File not found in " + getProviderType() + ": " + fileId, exception);
        } catch (RuntimeException exception) {
            throw new FileStorageException("Failed to download file from " + getProviderType(), exception);
        }
    }

    @Override
    public boolean fileExists(String fileId) {
        assertConfigured();
        try {
            getClient().headObject(HeadObjectRequest.builder()
                    .bucket(bucket)
                    .key(fileId)
                    .build());
            return true;
        } catch (NoSuchKeyException exception) {
            return false;
        } catch (S3Exception exception) {
            if (exception.statusCode() == 404) {
                return false;
            }
            throw new FileStorageException("Failed to check file existence in " + getProviderType(), exception);
        }
    }

    @Override
    public void deleteFile(String fileId) {
        assertConfigured();
        try {
            getClient().deleteObject(DeleteObjectRequest.builder()
                    .bucket(bucket)
                    .key(fileId)
                    .build());
            recordMetric("delete", "success");
        } catch (RuntimeException exception) {
            recordMetric("delete", "failure");
            throw new FileStorageException("Failed to delete file from " + getProviderType(), exception);
        }
    }

    @Override
    public String getFileUrl(String fileId) {
        String base = publicEndpoint.replaceAll("/+$", "");
        return "%s/%s/%s".formatted(base, bucket, fileId);
    }

    @Override
    public String generateSignedDownloadUrl(String fileId, Duration ttl) {
        assertConfigured();
        try {
            GetObjectRequest getObjectRequest = GetObjectRequest.builder()
                    .bucket(bucket)
                    .key(fileId)
                    .build();

            GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
                    .signatureDuration(ttl)
                    .getObjectRequest(getObjectRequest)
                    .build();

            return getPresigner().presignGetObject(presignRequest).url().toString();
        } catch (RuntimeException exception) {
            throw new FileStorageException("Failed to generate signed URL from " + getProviderType(), exception);
        }
    }

    @Override
    public List<String> listObjectKeys(String prefix) {
        assertConfigured();
        ensureBucketExists();
        List<String> keys = new ArrayList<>();
        String continuationToken = null;
        try {
            do {
                ListObjectsV2Request.Builder builder = ListObjectsV2Request.builder()
                        .bucket(bucket)
                        .continuationToken(continuationToken);
                if (!isBlank(prefix)) {
                    builder.prefix(prefix);
                }
                ListObjectsV2Response response = getClient().listObjectsV2(builder.build());
                for (S3Object obj : response.contents()) {
                    keys.add(obj.key());
                }
                continuationToken = response.isTruncated() ? response.nextContinuationToken() : null;
            } while (continuationToken != null);
            return keys;
        } catch (RuntimeException exception) {
            throw new FileStorageException("Failed to list objects in " + getProviderType(), exception);
        }
    }

    protected S3Client getClient() {
        S3Client client = this.s3Client;
        if (client == null) {
            synchronized (this) {
                client = this.s3Client;
                if (client == null) {
                    client = S3Client.builder()
                            .endpointOverride(URI.create(endpoint))
                            .region(Region.of(region))
                            .credentialsProvider(StaticCredentialsProvider.create(
                                    AwsBasicCredentials.create(accessKey, secretKey)))
                            .serviceConfiguration(S3Configuration.builder()
                                    .pathStyleAccessEnabled(usePathStyleAccess())
                                    .build())
                            .build();
                    this.s3Client = client;
                }
            }
        }
        return client;
    }

    protected S3Presigner getPresigner() {
        S3Presigner presigner = this.s3Presigner;
        if (presigner == null) {
            synchronized (this) {
                presigner = this.s3Presigner;
                if (presigner == null) {
                    presigner = S3Presigner.builder()
                            .endpointOverride(URI.create(publicEndpoint))
                            .region(Region.of(region))
                            .credentialsProvider(StaticCredentialsProvider.create(
                                    AwsBasicCredentials.create(accessKey, secretKey)))
                            .serviceConfiguration(S3Configuration.builder()
                                    .pathStyleAccessEnabled(usePathStyleAccess())
                                    .build())
                            .build();
                    this.s3Presigner = presigner;
                }
            }
        }
        return presigner;
    }

    protected boolean usePathStyleAccess() {
        return true;
    }

    private void ensureBucketExists() {
        if (bucketVerified || !autoCreateBucket) {
            return;
        }
        synchronized (this) {
            if (bucketVerified) {
                return;
            }
            try {
                getClient().headBucket(HeadBucketRequest.builder().bucket(bucket).build());
                bucketVerified = true;
            } catch (NoSuchBucketException exception) {
                createBucket();
            } catch (S3Exception exception) {
                if (exception.statusCode() == 404) {
                    createBucket();
                } else {
                    throw new FileStorageException("Unable to verify bucket in " + getProviderType(), exception);
                }
            }
        }
    }

    private void createBucket() {
        log.info("Creating private storage bucket={} on provider={}", bucket, getProviderType());
        getClient().createBucket(CreateBucketRequest.builder().bucket(bucket).build());
        bucketVerified = true;
    }

    private void assertConfigured() {
        if (!isConfigured()) {
            throw new FileStorageException(getProviderType() + " storage credentials or endpoint are not configured");
        }
    }

    private void recordMetric(String operation, String outcome) {
        if (meterRegistry != null) {
            meterRegistry.counter(
                    "tuition.storage." + operation + "s",
                    "provider", getProviderType().name().toLowerCase(),
                    "outcome", outcome
            ).increment();
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
