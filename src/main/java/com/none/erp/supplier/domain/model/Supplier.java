package com.none.erp.supplier.domain.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public final class Supplier {
    private final Long id;
    private final Long organizationId;
    private final String code;
    private final String legalName;
    private final String displayName;
    private final String taxNumber;
    private final String phone;
    private final String email;
    private final String supplierCode;
    private final Integer paymentTermsDays;
    private final BigDecimal creditLimit;
    private final String supplierType;
    private final boolean billWiseEnabled;
    private final String routeCode;
    private final boolean active;
    private final Long version;
    private final OffsetDateTime createdAt;
    private final OffsetDateTime updatedAt;
    private final Long createdBy;
    private final Long updatedBy;

    public Supplier(Long id, Long organizationId, String code, String legalName, String displayName,
                    String taxNumber, String phone, String email, String supplierCode,
                    Integer paymentTermsDays, BigDecimal creditLimit, String supplierType,
                    boolean billWiseEnabled, String routeCode, boolean active, Long version,
                    OffsetDateTime createdAt, OffsetDateTime updatedAt, Long createdBy, Long updatedBy) {
        this.id = id;
        this.organizationId = organizationId;
        this.code = code;
        this.legalName = legalName;
        this.displayName = displayName;
        this.taxNumber = taxNumber;
        this.phone = phone;
        this.email = email;
        this.supplierCode = supplierCode;
        this.paymentTermsDays = paymentTermsDays;
        this.creditLimit = creditLimit;
        this.supplierType = supplierType;
        this.billWiseEnabled = billWiseEnabled;
        this.routeCode = routeCode;
        this.active = active;
        this.version = version;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.createdBy = createdBy;
        this.updatedBy = updatedBy;
    }

    public Long getId() { return id; }
    public Long getOrganizationId() { return organizationId; }
    public String getCode() { return code; }
    public String getLegalName() { return legalName; }
    public String getDisplayName() { return displayName; }
    public String getTaxNumber() { return taxNumber; }
    public String getPhone() { return phone; }
    public String getEmail() { return email; }
    public String getSupplierCode() { return supplierCode; }
    public Integer getPaymentTermsDays() { return paymentTermsDays; }
    public BigDecimal getCreditLimit() { return creditLimit; }
    public String getSupplierType() { return supplierType; }
    public boolean isBillWiseEnabled() { return billWiseEnabled; }
    public String getRouteCode() { return routeCode; }
    public boolean isActive() { return active; }
    public Long getVersion() { return version; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    public Long getCreatedBy() { return createdBy; }
    public Long getUpdatedBy() { return updatedBy; }
}
