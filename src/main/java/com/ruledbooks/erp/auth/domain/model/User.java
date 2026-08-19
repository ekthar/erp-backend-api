package com.ruledbooks.erp.auth.domain.model;

import java.time.OffsetDateTime;

public class User {

    private final Long id;
    private final Long organizationId;
    private final String username;
    private final String email;
    private final String phoneNumber;
    private String passwordHash;
    private String displayName;
    private boolean active;
    private final OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;

    public User(Long id, Long organizationId, String username, String passwordHash, String displayName, boolean active, OffsetDateTime createdAt, OffsetDateTime updatedAt, String email,String phone_number) {
        this.id = id;
        this.organizationId = organizationId;
        this.username = username;
        this.email = email;
        this.phoneNumber = phone_number;
        this.passwordHash = passwordHash;
        this.displayName = displayName;
        this.active = active;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public static User createNew(Long organizationId, String username, String passwordHash, String displayName, String email, String phone_number) {
        OffsetDateTime now = OffsetDateTime.now();
        return new User(null, organizationId, username, passwordHash, displayName, true, now, now, email, phone_number);
    }

    // Domain Behavior
    public void deactivate() {
        this.active = false;
        this.updatedAt = OffsetDateTime.now();
    }

    public void activate() {
        this.active = true;
        this.updatedAt = OffsetDateTime.now();
    }

    public void changePassword(String newPasswordHash) {
        this.passwordHash = newPasswordHash;
        this.updatedAt = OffsetDateTime.now();
    }

    // Getters
    public Long getId() { return id; }
    public Long getOrganizationId() { return organizationId; }
    public String getUsername() { return username; }
    public String getEmail() { return email; }
    public String getPhoneNumber() { return phoneNumber; }
    public String getPasswordHash() { return passwordHash; }
    public String getDisplayName() { return displayName; }
    public boolean isActive() { return active; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
}