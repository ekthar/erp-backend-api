package com.none.erp.auth.application.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;

/**
 * Login request accepting either the modern {@code identifier} field (username, email, or phone)
 * or the legacy {@code username} field. Backward compatible with clients that still send
 * {@code {"username": ..., "password": ...}} bodies.
 */
public record LoginRequest(
        String identifier,

        String username,

        @NotBlank(message = "Password is required")
        String password) {

    /**
     * At least one of {@code identifier} or {@code username} must be provided.
     */
    @AssertTrue(message = "An identifier (username, email, or phone) is required")
    public boolean hasIdentifier() {
        return (identifier != null && !identifier.isBlank())
                || (username != null && !username.isBlank());
    }

    /**
     * Resolves the effective login identifier, preferring the modern {@code identifier}
     * field and falling back to the legacy {@code username} field.
     */
    public String resolveIdentifier() {
        if (identifier != null && !identifier.isBlank()) {
            return identifier;
        }
        return username;
    }
}
