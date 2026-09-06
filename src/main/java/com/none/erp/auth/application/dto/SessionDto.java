package com.none.erp.auth.application.dto;

import java.time.OffsetDateTime;

/** Read models for the session-management endpoints. */
public final class SessionDto {

    private SessionDto() {
    }

    /**
     * One active refresh session of the current user. {@code current} marks the session the
     * presented access token was minted with (matched via the {@code sid} claim); it is false
     * for tokens issued before the claim existed.
     */
    public record SessionView(
            Long id,
            String deviceName,
            String deviceInfo,
            String ipAddress,
            OffsetDateTime createdAt,
            OffsetDateTime lastUsedAt,
            OffsetDateTime expiresAt,
            boolean current) {
    }
}
