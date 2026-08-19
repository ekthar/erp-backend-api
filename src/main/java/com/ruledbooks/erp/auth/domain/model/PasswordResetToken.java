package com.ruledbooks.erp.auth.domain.model;

import java.time.OffsetDateTime;

public class PasswordResetToken {
    private Long id;
    private Long userId;
    private String tokenHash;
    private OffsetDateTime expiryDate;
    private boolean used;
    private OffsetDateTime createdAt;

    public PasswordResetToken() {
    }

    public static PasswordResetToken create (Long userId, String tokenHash,  OffsetDateTime expiryDate, boolean used, OffsetDateTime createdAt) {
        PasswordResetToken token = new PasswordResetToken();
        token.setUserId(userId);
        token.setTokenHash(tokenHash);
        token.setExpiryDate(expiryDate);
        token.setUsed(used);
        token.setCreatedAt(createdAt);
        return token;
    }

    // Getters and Setters
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public void setTokenHash(String tokenHash) {
        this.tokenHash = tokenHash;
    }

    public OffsetDateTime getExpiryDate() {
        return expiryDate;
    }

    public void setExpiryDate(OffsetDateTime expiryDate) {
        this.expiryDate = expiryDate;
    }

    public boolean getUsed() { return used; }

    public void setUsed(boolean used) { this.used = used; }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(OffsetDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
