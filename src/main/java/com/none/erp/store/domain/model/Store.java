package com.none.erp.store.domain.model;

import java.time.OffsetDateTime;

public class Store {

    private final Long id;
    private final Long organizationId;
    private final String code;
    private final String name;
    private final String gstin;
    private final String phone;
    private final String email;
    private final Long addressId;
    private final Long businessUnitId;
    private final Boolean isActive;
    private final OffsetDateTime createdAt;
    private final OffsetDateTime updatedAt;
    private final Long createdBy;
    private final Long updatedBy;

    /** Legacy constructor — creates an unassigned (null business unit) store. */
    public Store(Long id, Long organizationId, String code, String name, String gstin,
                 String phone, String email, Long addressId, Boolean isActive,
                 OffsetDateTime createdAt, OffsetDateTime updatedAt,
                 Long createdBy, Long updatedBy) {
        this(id, organizationId, code, name, gstin, phone, email, addressId, null,
                isActive, createdAt, updatedAt, createdBy, updatedBy);
    }

    public Store(Long id, Long organizationId, String code, String name, String gstin,
                 String phone, String email, Long addressId, Long businessUnitId,
                 Boolean isActive, OffsetDateTime createdAt, OffsetDateTime updatedAt,
                 Long createdBy, Long updatedBy) {
        this.id = id;
        this.organizationId = organizationId;
        this.code = code;
        this.name = name;
        this.gstin = gstin;
        this.phone = phone;
        this.email = email;
        this.addressId = addressId;
        this.businessUnitId = businessUnitId;
        this.isActive = isActive;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.createdBy = createdBy;
        this.updatedBy = updatedBy;
    }

    public Long getId() { return id; }
    public Long getOrganizationId() { return organizationId; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public String getGstin() { return gstin; }
    public String getPhone() { return phone; }
    public String getEmail() { return email; }
    public Long getAddressId() { return addressId; }
    /** Nullable: the business unit (franchise/brand group) this store belongs to, if any. */
    public Long getBusinessUnitId() { return businessUnitId; }
    public Boolean isActive() { return isActive; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    public Long getCreatedBy() { return createdBy; }
    public Long getUpdatedBy() { return updatedBy; }
}