package com.tuitionmanagement.app.service.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuitionmanagement.app.dto.StoredFileMetadata;
import com.tuitionmanagement.app.exception.FileStorageException;
import com.tuitionmanagement.app.service.StorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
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
import java.util.Map;
import java.util.UUID;

@Service
@Profile("dev")
@RequiredArgsConstructor
public class CloudinaryStorageService implements StorageService {

    private static final String RAW_UPLOAD_URL = "https://api.cloudinary.com/v1_1/%s/raw/upload";
    private static final String RAW_DESTROY_URL = "https://api.cloudinary.com/v1_1/%s/raw/destroy";
    private static final TypeReference<Map<String, Object>> RESPONSE_TYPE = new TypeReference<>() {
    };

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .build();

    @Value("${storage.cloudinary.cloud-name}")
    private String cloudName;

    @Value("${storage.cloudinary.api-key}")
    private String apiKey;

    @Value("${storage.cloudinary.api-secret}")
    private String apiSecret;

    @Value("${storage.cloudinary.root-folder}")
    private String rootFolder;

    @Override
    public StoredFileMetadata uploadFile(MultipartFile file, String folder) {
        assertConfigured();

        String fileId = buildFileId(folder, file.getOriginalFilename());
        long timestamp = Instant.now().getEpochSecond();
        Map<String, String> signedParams = new LinkedHashMap<>();
        signedParams.put("folder", rootFolder);
        signedParams.put("public_id", fileId);
        signedParams.put("timestamp", String.valueOf(timestamp));

        String boundary = "----tuition-management-" + fileId.replace("/", "-");
        byte[] body = buildMultipartBody(boundary, signedParams, sign(signedParams), file);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(RAW_UPLOAD_URL.formatted(cloudName)))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body))
                .build();

        Map<String, Object> responseBody = sendForJson(request, "Storage upload failed");

        return new StoredFileMetadata(
                requireString(responseBody, "public_id"),
                requireString(responseBody, "secure_url"),
                originalFilename(file),
                file.getContentType(),
                file.getSize()
        );
    }

    @Override
    public void deleteFile(String fileId) {
        assertConfigured();

        long timestamp = Instant.now().getEpochSecond();
        Map<String, String> signedParams = new LinkedHashMap<>();
        signedParams.put("public_id", fileId);
        signedParams.put("timestamp", String.valueOf(timestamp));

        Map<String, String> form = new LinkedHashMap<>();
        form.put("api_key", apiKey);
        form.put("public_id", fileId);
        form.put("timestamp", String.valueOf(timestamp));
        form.put("signature", sign(signedParams));

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(RAW_DESTROY_URL.formatted(cloudName)))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(toFormBody(form)))
                .build();

        Map<String, Object> responseBody = sendForJson(request, "Storage delete failed");
        String result = requireString(responseBody, "result");
        if (!"ok".equalsIgnoreCase(result) && !"not found".equalsIgnoreCase(result)) {
            throw new FileStorageException("Storage delete failed with result: " + result);
        }
    }

    @Override
    public String getFileUrl(String fileId) {
        assertConfigured();
        return "https://res.cloudinary.com/%s/raw/upload/%s".formatted(cloudName, fileId);
    }

    private String buildFileId(String folder, String originalFilename) {
        String normalizedFolder = folder == null || folder.isBlank()
                ? "files"
                : folder.trim().replaceAll("[^a-zA-Z0-9/_-]", "-");
        String extension = extensionFrom(originalFilename);
        return "%s/%s%s".formatted(normalizedFolder, UUID.randomUUID(), extension);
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
            MultipartFile file
    ) {
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();

            writeField(output, boundary, "api_key", apiKey);
            writeField(output, boundary, "signature", signature);
            for (Map.Entry<String, String> entry : signedParams.entrySet()) {
                writeField(output, boundary, entry.getKey(), entry.getValue());
            }

            writeFile(output, boundary, file);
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

    private void writeFile(ByteArrayOutputStream output, String boundary, MultipartFile file) throws IOException {
        output.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
        output.write(("Content-Disposition: form-data; name=\"file\"; filename=\"" + originalFilename(file) + "\"\r\n")
                .getBytes(StandardCharsets.UTF_8));
        output.write(("Content-Type: " + file.getContentType() + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        output.write(file.getBytes());
        output.write("\r\n".getBytes(StandardCharsets.UTF_8));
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

    private void assertConfigured() {
        if (isBlank(cloudName) || isBlank(apiKey) || isBlank(apiSecret)) {
            throw new FileStorageException("Storage environment variables are not configured");
        }
    }

    private String originalFilename(MultipartFile file) {
        String filename = file.getOriginalFilename();
        return filename == null || filename.isBlank() ? "file" : filename.trim();
    }

    private String extensionFrom(String filename) {
        if (filename == null || filename.isBlank() || !filename.contains(".")) {
            return "";
        }

        String extension = filename.substring(filename.lastIndexOf(".")).toLowerCase();
        if (!extension.matches("\\.[a-z0-9]{1,10}")) {
            return "";
        }

        return extension;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
