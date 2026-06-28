package com.tuitionmanagement.app.dto.auth;

public record AuthResponse(
        String accessToken,
        String tokenType,
        long expiresInMinutes,
        AuthUserResponse user
) {
}
