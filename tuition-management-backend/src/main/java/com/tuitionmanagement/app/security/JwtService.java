package com.tuitionmanagement.app.security;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class JwtService {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final String EXPECTED_ALG = "HS256";
    private static final int MIN_SECRET_BYTES = 32;
    private static final String INSECURE_DEFAULT_SECRET = "change-me-in-production";
    private static final TypeReference<Map<String, Object>> CLAIMS_TYPE = new TypeReference<>() {
    };

    private final ObjectMapper objectMapper;
    private final String secret;
    private final long expirationMinutes;

    public JwtService(
            ObjectMapper objectMapper,
            @Value("${security.jwt.secret}") String secret,
            @Value("${security.jwt.expiration-minutes}") long expirationMinutes,
            Environment environment
    ) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("security.jwt.secret must be configured");
        }
        boolean isProd = environment != null && Arrays.asList(environment.getActiveProfiles()).contains("prod");
        if (INSECURE_DEFAULT_SECRET.equals(secret.trim())) {
            throw new IllegalStateException("Insecure default JWT secret is not allowed");
        }
        if (secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            if (isProd) {
                throw new IllegalStateException("JWT secret must be at least 32 bytes in prod profile");
            }
            throw new IllegalStateException("JWT secret must be at least 32 bytes long");
        }
        if (expirationMinutes <= 0) {
            throw new IllegalStateException("JWT expiration minutes must be positive");
        }

        this.objectMapper = objectMapper;
        this.secret = secret;
        this.expirationMinutes = expirationMinutes;
    }

    public String generateToken(AppUserDetails userDetails) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(expirationMinutes * 60);

        Map<String, Object> header = new LinkedHashMap<>();
        header.put("alg", EXPECTED_ALG);
        header.put("typ", "JWT");

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sub", userDetails.getUsername());
        payload.put("userId", userDetails.getId());
        payload.put("role", userDetails.getRole().name());
        payload.put("iat", now.getEpochSecond());
        payload.put("exp", expiresAt.getEpochSecond());

        String encodedHeader = encodeJson(header);
        String encodedPayload = encodeJson(payload);
        String unsignedToken = encodedHeader + "." + encodedPayload;

        return unsignedToken + "." + sign(unsignedToken);
    }

    public String extractUsername(String token) {
        Map<String, Object> claims = verifyAndParseClaims(token);
        Object subject = claims.get("sub");
        if (subject == null || subject.toString().isBlank()) {
            throw new IllegalArgumentException("JWT subject is missing");
        }
        return subject.toString();
    }

    public long getExpirationMinutes() {
        return expirationMinutes;
    }

    public boolean isTokenValid(String token, UserDetails userDetails) {
        if (userDetails == null
                || !userDetails.isEnabled()
                || !userDetails.isAccountNonLocked()
                || !userDetails.isAccountNonExpired()
                || !userDetails.isCredentialsNonExpired()) {
            return false;
        }
        try {
            Map<String, Object> claims = verifyAndParseClaims(token);
            Object subject = claims.get("sub");
            if (subject == null || !subject.toString().equals(userDetails.getUsername())) {
                return false;
            }
            return !isExpired(claims);
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private Map<String, Object> verifyAndParseClaims(String token) {
        String[] parts = splitToken(token);
        String unsignedToken = parts[0] + "." + parts[1];
        String expectedSignature = sign(unsignedToken);
        if (!MessageDigest.isEqual(
                expectedSignature.getBytes(StandardCharsets.UTF_8),
                parts[2].getBytes(StandardCharsets.UTF_8)
        )) {
            throw new IllegalArgumentException("Invalid JWT signature");
        }

        Map<String, Object> header = decodeJson(parts[0], "Invalid JWT header");
        if (!EXPECTED_ALG.equals(header.get("alg"))) {
            throw new IllegalArgumentException("Unsupported JWT algorithm");
        }

        return decodeJson(parts[1], "Invalid JWT payload");
    }

    private boolean isExpired(Map<String, Object> claims) {
        Object exp = claims.get("exp");
        if (exp == null) {
            return true;
        }
        long expiresAt = Long.parseLong(exp.toString());
        return Instant.now().getEpochSecond() >= expiresAt;
    }

    private Map<String, Object> decodeJson(String base64Url, String errorMessage) {
        try {
            byte[] decoded = Base64.getUrlDecoder().decode(base64Url);
            return objectMapper.readValue(decoded, CLAIMS_TYPE);
        } catch (IllegalArgumentException | IOException exception) {
            throw new IllegalArgumentException(errorMessage, exception);
        }
    }

    private String[] splitToken(String token) {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("Empty JWT token");
        }
        String[] parts = token.split("\\.");
        if (parts.length != 3) {
            throw new IllegalArgumentException("Invalid JWT format");
        }
        return parts;
    }

    private String encodeJson(Map<String, Object> value) {
        try {
            return Base64.getUrlEncoder()
                    .withoutPadding()
                    .encodeToString(objectMapper.writeValueAsBytes(value));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize JWT claims", exception);
        }
    }

    private String sign(String value) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            SecretKeySpec key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM);
            mac.init(key);
            return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to sign JWT", exception);
        }
    }
}
