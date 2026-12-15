package com.none.erp.accounting.domain.model;

import java.time.OffsetDateTime;

/** Mutable general-ledger account aggregate. */
public final class Account {
    private Long id;
    private Long organizationId;
    private Long accountGroupId;
    private String code;
    private String name;
    private String accountType;
    private String currency;
    private boolean controlAccount;
    private boolean active;
    private Long version;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
    private Long createdBy;
    private Long updatedBy;

    public Account(Long id, Long organizationId, Long accountGroupId, String code, String name,
                   String accountType, String currency, boolean controlAccount, boolean active, Long version,
                   OffsetDateTime createdAt, OffsetDateTime updatedAt, Long createdBy, Long updatedBy) {
        this.id = id;
        this.organizationId = organizationId;
        this.accountGroupId = accountGroupId;
        this.code = code;
        this.name = name;
        this.accountType = accountType;
        this.currency = currency;
        this.controlAccount = controlAccount;
        this.active = active;
        this.version = version;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.createdBy = createdBy;
        this.updatedBy = updatedBy;
    }

    public Long getId() { return id; }
    public Long getOrganizationId() { return organizationId; }
    public Long getAccountGroupId() { return accountGroupId; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public String getAccountType() { return accountType; }
    public String getCurrency() { return currency; }
    public boolean isControlAccount() { return controlAccount; }
    public boolean isActive() { return active; }
    public Long getVersion() { return version; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    public Long getCreatedBy() { return createdBy; }
    public Long getUpdatedBy() { return updatedBy; }

    public void setAccountGroupId(Long accountGroupId) { this.accountGroupId = accountGroupId; }
    public void setName(String name) { this.name = name; }
    public void setControlAccount(boolean controlAccount) { this.controlAccount = controlAccount; }
    public void setActive(boolean active) { this.active = active; }
    public void setUpdatedAt(OffsetDateTime updatedAt) { this.updatedAt = updatedAt; }
    public void setUpdatedBy(Long updatedBy) { this.updatedBy = updatedBy; }
}
