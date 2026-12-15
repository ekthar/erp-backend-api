package com.none.erp.payment.domain.model;

import java.time.OffsetDateTime;

public class PaymentMethod {

    private final Long id;
    private final Long organizationId;
    private final String code;
    private final String name;
    private final String methodType;
    private final Long ledgerAccountId;
    private final Boolean requiresReference;
    private final Boolean isActive;
    private final OffsetDateTime createdAt;
    private final OffsetDateTime updatedAt;
    private final Long createdBy;
    private final Long updatedBy;

    public PaymentMethod(
            Long id,
            Long organizationId,
            String code,
            String name,
            String methodType,
            Long ledgerAccountId,
            Boolean requiresReference,
            Boolean isActive,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt,
            Long createdBy,
            Long updatedBy) {
        this.id = id;
        this.organizationId = organizationId;
        this.code = code;
        this.name = name;
        this.methodType = methodType;
        this.ledgerAccountId = ledgerAccountId;
        this.requiresReference = requiresReference;
        this.isActive = isActive;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.createdBy = createdBy;
        this.updatedBy = updatedBy;
    }

    public Long getId() {
        return id;
    }

    public Long getOrganizationId() {
        return organizationId;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public String getMethodType() {
        return methodType;
    }

    public Long getLedgerAccountId() {
        return ledgerAccountId;
    }

    public Boolean getRequiresReference() {
        return requiresReference;
    }

    public Boolean getIsActive() {
        return isActive;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }

    public Long getCreatedBy() {
        return createdBy;
    }

    public Long getUpdatedBy() {
        return updatedBy;
    }
}