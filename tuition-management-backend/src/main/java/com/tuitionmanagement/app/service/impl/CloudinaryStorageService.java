package com.tuitionmanagement.app.service.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuitionmanagement.app.domain.enums.StorageProviderType;
import com.tuitionmanagement.app.dto.StoredFileMetadata;
import com.tuitionmanagement.app.exception.FileStorageException;
import com.tuitionmanagement.app.service.StorageProviderStrategy;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class CloudinaryStorageService implements StorageProviderStrategy {

    private static final String RAW_UPLOAD_URL = "https://api.cloudinary.com/v1_1/%s/raw/upload";
    private static final String RAW_DESTROY_URL = "https://api.cloudinary.com/v1_1/%s/raw/destroy";
    private static final TypeReference<Map<String, Object>> RESPONSE_TYPE = new TypeReference<>() {
    };

    private final ObjectMapper objectMapper;
    private final MeterRegistry meterRegistry;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .build();

    private final String cloudName;
    private final String apiKey;
    private final String apiSecret;
    private final String rootFolder;

    public CloudinaryStorageService(
            ObjectMapper objectMapper,
            MeterRegistry meterRegistry,
            @Value("${storage.cloudinary.cloud-name:}") String cloudName,
            @Value("${storage.cloudinary.api-key:}") String apiKey,
            @Value("${storage.cloudinary.api-secret:}") String apiSecret,
            @Value("${storage.cloudinary.root-folder:tuition-management}") String rootFolder
    ) {
        this.objectMapper = objectMapper;
        this.meterRegistry = meterRegistry;
        this.cloudName = cloudName;
        this.apiKey = apiKey;
        this.apiSecret = apiSecret;
        this.rootFolder = rootFolder;
    }

    @Override
    public StorageProviderType getProviderType() {
        return StorageProviderType.CLOUDINARY;
    }

    @Override
    public boolean isConfigured() {
        return !isBlank(cloudName) && !isBlank(apiKey) && !isBlank(apiSecret);
    }

    @Override
    public StoredFileMetadata uploadFile(MultipartFile file, String folder) {
        String filename = StorageObjectSupport.sanitizeFilename(file.getOriginalFilename());
        String key = StorageObjectSupport.buildObjectKey(folder, filename);
        try {
            return uploadBytes(file.getBytes(), key, filename, file.getContentType());
        } catch (IOException exception) {
            recordMetric("upload", "failure");
            throw new FileStorageException("Unable to read uploaded file bytes", exception);
        }
    }

    @Override
    public StoredFileMetadata uploadBytes(byte[] content, String objectKey, String originalFilename, String contentType) {
        assertConfigured();
        String checksum = StorageObjectSupport.sha256Hex(content);
        String safeName = StorageObjectSupport.sanitizeFilename(originalFilename);
        String resolvedContentType = isBlank(contentType) ? "application/octet-stream" : contentType;

        long timestamp = Instant.now().getEpochSecond();
        Map<String, String> signedParams = new LinkedHashMap<>();
        signedParams.put("folder", rootFolder);
        signedParams.put("public_id", objectKey);
        signedParams.put("timestamp", String.valueOf(timestamp));
        signedParams.put("type", "authenticated");

        String boundary = "----tuition-management-" + objectKey.replace("/", "-");
        byte[] body = buildMultipartBody(boundary, signedParams, sign(signedParams), content, safeName, resolvedContentType);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(RAW_UPLOAD_URL.formatted(cloudName)))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body))
                .build();

        try {
            Map<String, Object> responseBody = sendForJson(request, "Storage upload failed");
            recordMetric("upload", "success");
            return new StoredFileMetadata(
                    requireString(responseBody, "public_id"),
                    requireString(responseBody, "secure_url"),
                    safeName,
                    resolvedContentType,
                    (long) content.length,
                    StorageProviderType.CLOUDINARY,
                    checksum
            );
        } catch (RuntimeException exception) {
            recordMetric("upload", "failure");
            throw exception;
        }
    }

    @Override
    public byte[] downloadFile(String fileId) {
        assertConfigured();
        String signedUrl = generateSignedDownloadUrl(fileId, Duration.ofMinutes(5));
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(signedUrl))
                .GET()
                .build();
        try {
            HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new FileStorageException("Cloudinary download failed with status " + response.statusCode());
            }
            return response.body();
        } catch (IOException exception) {
            throw new FileStorageException("Cloudinary download failed", exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new FileStorageException("Cloudinary download interrupted", exception);
        }
    }

    @Override
    public boolean fileExists(String fileId) {
        assertConfigured();
        String signedUrl = generateSignedDownloadUrl(fileId, Duration.ofMinutes(2));
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(signedUrl))
                .method("HEAD", HttpRequest.BodyPublishers.noBody())
                .build();
        try {
            HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
            return response.statusCode() >= 200 && response.statusCode() < 300;
        } catch (IOException exception) {
            throw new FileStorageException("Cloudinary existence check failed", exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new FileStorageException("Cloudinary existence check interrupted", exception);
        }
    }

    @Override
    public void deleteFile(String fileId) {
        assertConfigured();

        long timestamp = Instant.now().getEpochSecond();
        Map<String, String> signedParams = new LinkedHashMap<>();
        signedParams.put("public_id", fileId);
        signedParams.put("timestamp", String.valueOf(timestamp));
        signedParams.put("type", "authenticated");

        Map<String, String> form = new LinkedHashMap<>();
        form.put("api_key", apiKey);
        form.put("public_id", fileId);
        form.put("timestamp", String.valueOf(timestamp));
        form.put("type", "authenticated");
        form.put("signature", sign(signedParams));

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(RAW_DESTROY_URL.formatted(cloudName)))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(toFormBody(form)))
                .build();

        try {
            Map<String, Object> responseBody = sendForJson(request, "Storage delete failed");
            String result = requireString(responseBody, "result");
            if (!"ok".equalsIgnoreCase(result) && !"not found".equalsIgnoreCase(result)) {
                throw new FileStorageException("Storage delete failed with result: " + result);
            }
            recordMetric("delete", "success");
        } catch (RuntimeException exception) {
            recordMetric("delete", "failure");
            throw exception;
        }
    }

    @Override
    public String getFileUrl(String fileId) {
        assertConfigured();
        return "https://res.cloudinary.com/%s/raw/authenticated/%s".formatted(cloudName, fileId);
    }

    @Override
    public String generateSignedDownloadUrl(String fileId, Duration ttl) {
        assertConfigured();
        long expiresAt = Instant.now().plus(ttl).getEpochSecond();
        Map<String, String> params = new LinkedHashMap<>();
        params.put("public_id", fileId);
        params.put("expires_at", String.valueOf(expiresAt));
        params.put("timestamp", String.valueOf(Instant.now().getEpochSecond()));
        String signature = sign(params);
        return "https://api.cloudinary.com/v1_1/%s/raw/download?public_id=%s&type=authenticated&api_key=%s&timestamp=%s&expires_at=%s&signature=%s"
                .formatted(
                        cloudName,
                        encode(fileId),
                        encode(apiKey),
                        encode(params.get("timestamp")),
                        encode(params.get("expires_at")),
                        encode(signature)
                );
    }

    @Override
    public List<String> listObjectKeys(String prefix) {
        return List.of();
    }

    private Map<String, Object> sendForJson(HttpRequest request, String failureMessage) {
        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new FileStorageException(failureMessage + " with status " + response.statusCode());
            }
            return objectMapper.readValue(response.body(), RESPONSE_TYPE);
        } catch (IOException exception) {
            throw new FileStorageException(failureMessage, exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new FileStorageException(failureMessage + " because the request was interrupted", exception);
        }
    }

    private byte[] buildMultipartBody(
            String boundary,
            Map<String, String> signedParams,
            String signature,
            byte[] content,
            String originalFilename,
            String contentType
    ) {
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            writeField(output, boundary, "api_key", apiKey);
            writeField(output, boundary, "signature", signature);
            for (Map.Entry<String, String> entry : signedParams.entrySet()) {
                writeField(output, boundary, entry.getKey(), entry.getValue());
            }
            output.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
            output.write(("Content-Disposition: form-data; name=\"file\"; filename=\"" + originalFilename + "\"\r\n")
                    .getBytes(StandardCharsets.UTF_8));
            output.write(("Content-Type: " + contentType + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            output.write(content);
            output.write("\r\n".getBytes(StandardCharsets.UTF_8));
            output.write(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
            return output.toByteArray();
        } catch (IOException exception) {
            throw new FileStorageException("Unable to build storage upload request", exception);
        }
    }

    private void writeField(ByteArrayOutputStream output, String boundary, String name, String value) throws IOException {
        output.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
        output.write(("Content-Disposition: form-data; name=\"" + name + "\"\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        output.write((value + "\r\n").getBytes(StandardCharsets.UTF_8));
    }

    private String sign(Map<String, String> params) {
        String payload = params.entrySet()
                .stream()
                .sorted(Comparator.comparing(Map.Entry::getKey))
                .map(entry -> entry.getKey() + "=" + entry.getValue())
                .reduce((left, right) -> left + "&" + right)
                .orElse("") + apiSecret;

        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            byte[] hash = digest.digest(payload.getBytes(StandardCharsets.UTF_8));
            StringBuilder signature = new StringBuilder(hash.length * 2);
            for (byte value : hash) {
                signature.append("%02x".formatted(value & 0xff));
            }
            return signature.toString();
        } catch (Exception exception) {
            throw new FileStorageException("Unable to sign storage request", exception);
        }
    }

    private String toFormBody(Map<String, String> form) {
        return form.entrySet()
                .stream()
                .map(entry -> encode(entry.getKey()) + "=" + encode(entry.getValue()))
                .reduce((left, right) -> left + "&" + right)
                .orElse("");
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private String requireString(Map<String, Object> responseBody, String key) {
        Object value = responseBody.get(key);
        if (value == null || value.toString().isBlank()) {
            throw new FileStorageException("Storage response did not include " + key);
        }
        return value.toString();
    }

    private void recordMetric(String operation, String outcome) {
        if (meterRegistry != null) {
            meterRegistry.counter(
                    "tuition.storage." + operation + "s",
                    "provider", "cloudinary",
                    "outcome", outcome
            ).increment();
        }
    }

    private void assertConfigured() {
        if (!isConfigured()) {
            throw new FileStorageException("Cloudinary storage environment variables are not configured");
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
