package com.none.erp.party.domain.model;

import java.time.OffsetDateTime;

public final class Party {
    private final Long id;
    private final Long organizationId;
    private final String partyType;
    private final String code;
    private final String legalName;
    private final String displayName;
    private final String taxNumber;
    private final String phone;
    private final String email;
    private final boolean active;
    private final OffsetDateTime createdAt;
    private final OffsetDateTime updatedAt;
    private final Long createdBy;
    private final Long updatedBy;

    public Party(Long id, Long organizationId, String partyType, String code, String legalName,
                 String displayName, String taxNumber, String phone, String email, boolean active,
                 OffsetDateTime createdAt, OffsetDateTime updatedAt, Long createdBy, Long updatedBy) {
        this.id = id;
        this.organizationId = organizationId;
        this.partyType = partyType;
        this.code = code;
        this.legalName = legalName;
        this.displayName = displayName;
        this.taxNumber = taxNumber;
        this.phone = phone;
        this.email = email;
        this.active = active;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.createdBy = createdBy;
        this.updatedBy = updatedBy;
    }

    public Long getId() { return id; }
    public Long getOrganizationId() { return organizationId; }
    public String getPartyType() { return partyType; }
    public String getCode() { return code; }
    public String getLegalName() { return legalName; }
    public String getDisplayName() { return displayName; }
    public String getTaxNumber() { return taxNumber; }
    public String getPhone() { return phone; }
    public String getEmail() { return email; }
    public boolean isActive() { return active; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    public Long getCreatedBy() { return createdBy; }
    public Long getUpdatedBy() { return updatedBy; }
}
