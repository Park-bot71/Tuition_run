package com.tuitionmanagement.app.service.impl;

import com.tuitionmanagement.app.domain.enums.StorageProviderType;
import com.tuitionmanagement.app.dto.StoredFileMetadata;
import com.tuitionmanagement.app.exception.FileStorageException;
import com.tuitionmanagement.app.service.StorageProviderStrategy;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.stream.Stream;

@Service
public class LocalFileStorageService implements StorageProviderStrategy {

    private static final String HMAC_ALG = "HmacSHA256";

    private final MeterRegistry meterRegistry;
    private final Path rootDir;
    private final String publicBaseUrl;
    private final String signingSecret;

    public LocalFileStorageService(
            MeterRegistry meterRegistry,
            @Value("${storage.local.root-dir:./data/local-storage}") String rootDir,
            @Value("${storage.local.public-base-url:http://localhost:8080}") String publicBaseUrl,
            @Value("${security.jwt.secret}") String signingSecret
    ) {
        this.meterRegistry = meterRegistry;
        this.rootDir = Path.of(rootDir).toAbsolutePath().normalize();
        this.publicBaseUrl = publicBaseUrl.replaceAll("/+$", "");
        this.signingSecret = signingSecret;
    }

    @Override
    public StorageProviderType getProviderType() {
        return StorageProviderType.LOCAL;
    }

    @Override
    public boolean isConfigured() {
        return true;
    }

    @Override
    public StoredFileMetadata uploadFile(MultipartFile file, String folder) {
        String safeName = StorageObjectSupport.sanitizeFilename(file.getOriginalFilename());
        String key = StorageObjectSupport.buildObjectKey(folder, safeName);
        try {
            return uploadBytes(file.getBytes(), key, safeName, file.getContentType());
        } catch (IOException exception) {
            recordMetric("upload", "failure");
            throw new FileStorageException("Unable to read uploaded file bytes", exception);
        }
    }

    @Override
    public StoredFileMetadata uploadBytes(byte[] content, String objectKey, String originalFilename, String contentType) {
        try {
            Path target = resolveSafePath(objectKey);
            Files.createDirectories(target.getParent());
            Files.write(target, content);
            String checksum = StorageObjectSupport.sha256Hex(content);
            recordMetric("upload", "success");
            return new StoredFileMetadata(
                    objectKey,
                    getFileUrl(objectKey),
                    StorageObjectSupport.sanitizeFilename(originalFilename),
                    contentType == null || contentType.isBlank() ? "application/octet-stream" : contentType,
                    (long) content.length,
                    StorageProviderType.LOCAL,
                    checksum
            );
        } catch (IOException exception) {
            recordMetric("upload", "failure");
            throw new FileStorageException("Failed to write file to local storage", exception);
        }
    }

    @Override
    public byte[] downloadFile(String fileId) {
        try {
            Path target = resolveSafePath(fileId);
            if (!Files.exists(target)) {
                throw new FileStorageException("File not found in local storage: " + fileId);
            }
            return Files.readAllBytes(target);
        } catch (IOException exception) {
            throw new FileStorageException("Failed to read file from local storage", exception);
        }
    }

    @Override
    public boolean fileExists(String fileId) {
        return Files.exists(resolveSafePath(fileId));
    }

    @Override
    public void deleteFile(String fileId) {
        try {
            Files.deleteIfExists(resolveSafePath(fileId));
            recordMetric("delete", "success");
        } catch (IOException exception) {
            recordMetric("delete", "failure");
            throw new FileStorageException("Failed to delete file from local storage", exception);
        }
    }

    @Override
    public String getFileUrl(String fileId) {
        return generateSignedDownloadUrl(fileId, Duration.ofMinutes(15));
    }

    @Override
    public String generateSignedDownloadUrl(String fileId, Duration ttl) {
        long expires = Instant.now().plus(ttl).getEpochSecond();
        String sig = computeSignature(fileId, expires);
        return "%s/api/files/local/signed?key=%s&expires=%d&sig=%s".formatted(
                publicBaseUrl,
                URLEncoder.encode(fileId, StandardCharsets.UTF_8),
                expires,
                URLEncoder.encode(sig, StandardCharsets.UTF_8)
        );
    }

    public boolean verifySignedRequest(String fileId, long expiresEpochSeconds, String providedSignature) {
        if (fileId == null || fileId.isBlank() || providedSignature == null || providedSignature.isBlank()) {
            return false;
        }
        if (Instant.now().getEpochSecond() > expiresEpochSeconds) {
            return false;
        }
        String expected = computeSignature(fileId, expiresEpochSeconds);
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                providedSignature.getBytes(StandardCharsets.UTF_8)
        );
    }

    @Override
    public List<String> listObjectKeys(String prefix) {
        if (!Files.exists(rootDir)) {
            return List.of();
        }
        try (Stream<Path> stream = Files.walk(rootDir)) {
            return stream.filter(Files::isRegularFile)
                    .map(p -> rootDir.relativize(p).toString().replace('\\', '/'))
                    .filter(k -> prefix == null || prefix.isBlank() || k.startsWith(prefix))
                    .toList();
        } catch (IOException exception) {
            throw new FileStorageException("Failed to list local storage objects", exception);
        }
    }

    private Path resolveSafePath(String key) {
        Path resolved = rootDir.resolve(key).normalize();
        if (!resolved.startsWith(rootDir)) {
            throw new FileStorageException("Invalid storage object key");
        }
        return resolved;
    }

    private String computeSignature(String key, long expires) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALG);
            mac.init(new SecretKeySpec(signingSecret.getBytes(StandardCharsets.UTF_8), HMAC_ALG));
            byte[] raw = mac.doFinal((key + "|" + expires).getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        } catch (Exception exception) {
            throw new FileStorageException("Unable to sign local storage URL", exception);
        }
    }

    private void recordMetric(String operation, String outcome) {
        if (meterRegistry != null) {
            meterRegistry.counter("tuition.storage." + operation + "s", "provider", "local", "outcome", outcome).increment();
        }
    }
}
