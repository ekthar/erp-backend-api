package com.jvjhs.erp.auth.application.dto;

public record AuthTokenResponse(
        String accessToken,
        String tokenType,
        long expiresInSeconds,
        String username,
        Long userId,
        Long organizationId
) {}
