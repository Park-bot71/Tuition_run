package com.tuitionmanagement.app.service.impl;

import com.tuitionmanagement.app.exception.FileStorageException;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.UUID;

public final class StorageObjectSupport {

    private StorageObjectSupport() {
    }

    public static String sha256Hex(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(bytes);
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                hex.append("%02x".formatted(b & 0xff));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException exception) {
            throw new FileStorageException("SHA-256 algorithm unavailable", exception);
        }
    }

    public static String buildObjectKey(String folder, String originalFilename) {
        String normalizedFolder = folder == null || folder.isBlank()
                ? "files"
                : folder.trim()
                        .replaceAll("^/+|/+$", "")
                        .replaceAll("[^a-zA-Z0-9/_-]", "-");
        return "%s/%s%s".formatted(normalizedFolder, UUID.randomUUID(), extensionFrom(originalFilename));
    }

    public static String sanitizeFilename(String originalFilename) {
        if (originalFilename == null || originalFilename.isBlank()) {
            return "file";
        }
        String trimmed = originalFilename.trim();
        int lastSlash = Math.max(trimmed.lastIndexOf('/'), trimmed.lastIndexOf('\\'));
        if (lastSlash >= 0 && lastSlash + 1 < trimmed.length()) {
            trimmed = trimmed.substring(lastSlash + 1);
        }
        return trimmed.isBlank() ? "file" : trimmed;
    }

    public static String extensionFrom(String filename) {
        if (filename == null || filename.isBlank() || !filename.contains(".")) {
            return "";
        }
        String extension = filename.substring(filename.lastIndexOf('.')).toLowerCase();
        return extension.matches("\\.[a-z0-9]{1,10}") ? extension : "";
    }
}
