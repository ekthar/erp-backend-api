package com.none.erp.accounting.domain.model;

import java.time.OffsetDateTime;

/**
 * Mutable posting-rule aggregate. Maps a semantic ledger role (e.g. REVENUE, RECEIVABLE,
 * OUTPUT_CGST) for a given source document type (e.g. SALE, PURCHASE) to a concrete
 * organization-owned account, so posting logic never hardcodes account ids.
 */
public final class PostingRule {
    private Long id;
    private Long organizationId;
    private String sourceType;
    private String ruleKey;
    private Long accountId;
    private boolean active;
    private Long version;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
    private Long createdBy;
    private Long updatedBy;

    public PostingRule(Long id, Long organizationId, String sourceType, String ruleKey, Long accountId,
                       boolean active, Long version, OffsetDateTime createdAt, OffsetDateTime updatedAt,
                       Long createdBy, Long updatedBy) {
        this.id = id;
        this.organizationId = organizationId;
        this.sourceType = sourceType;
        this.ruleKey = ruleKey;
        this.accountId = accountId;
        this.active = active;
        this.version = version;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.createdBy = createdBy;
        this.updatedBy = updatedBy;
    }

    public Long getId() { return id; }
    public Long getOrganizationId() { return organizationId; }
    public String getSourceType() { return sourceType; }
    public String getRuleKey() { return ruleKey; }
    public Long getAccountId() { return accountId; }
    public boolean isActive() { return active; }
    public Long getVersion() { return version; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    public Long getCreatedBy() { return createdBy; }
    public Long getUpdatedBy() { return updatedBy; }

    public void setAccountId(Long accountId) { this.accountId = accountId; }
    public void setActive(boolean active) { this.active = active; }
    public void setUpdatedAt(OffsetDateTime updatedAt) { this.updatedAt = updatedAt; }
    public void setUpdatedBy(Long updatedBy) { this.updatedBy = updatedBy; }
}
