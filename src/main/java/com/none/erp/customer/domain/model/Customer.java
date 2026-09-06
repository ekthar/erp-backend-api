package com.none.erp.customer.domain.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public final class Customer {
    private final Long id;
    private final Long organizationId;
    private final String code;
    private final String legalName;
    private final String displayName;
    private final String taxNumber;
    private final String phone;
    private final String email;
    private final Long customerGroupId;
    private final BigDecimal creditLimit;
    private final Integer creditDays;
    private final String customerType;
    private final boolean billWiseEnabled;
    private final String routeCode;
    private final boolean ecommerceFlag;
    private final boolean active;
    private final Long version;
    private final OffsetDateTime createdAt;
    private final OffsetDateTime updatedAt;
    private final Long createdBy;
    private final Long updatedBy;
    private final List<CustomerAddress> addresses;

    public Customer(Long id, Long organizationId, String code, String legalName, String displayName,
                    String taxNumber, String phone, String email, Long customerGroupId,
                    BigDecimal creditLimit, Integer creditDays, String customerType,
                    boolean billWiseEnabled, String routeCode, boolean ecommerceFlag,
                    boolean active, Long version, OffsetDateTime createdAt, OffsetDateTime updatedAt,
                    Long createdBy, Long updatedBy, List<CustomerAddress> addresses) {
        this.id = id; this.organizationId = organizationId; this.code = code; this.legalName = legalName;
        this.displayName = displayName; this.taxNumber = taxNumber; this.phone = phone; this.email = email;
        this.customerGroupId = customerGroupId; this.creditLimit = creditLimit; this.creditDays = creditDays;
        this.customerType = customerType; this.billWiseEnabled = billWiseEnabled; this.routeCode = routeCode;
        this.ecommerceFlag = ecommerceFlag; this.active = active; this.version = version;
        this.createdAt = createdAt; this.updatedAt = updatedAt; this.createdBy = createdBy;
        this.updatedBy = updatedBy;
        this.addresses = addresses == null ? List.of() : List.copyOf(addresses);
    }
    public Long getId() { return id; }
    public Long getOrganizationId() { return organizationId; }
    public String getCode() { return code; }
    public String getLegalName() { return legalName; }
    public String getDisplayName() { return displayName; }
    public String getTaxNumber() { return taxNumber; }
    public String getPhone() { return phone; }
    public String getEmail() { return email; }
    public Long getCustomerGroupId() { return customerGroupId; }
    public BigDecimal getCreditLimit() { return creditLimit; }
    public Integer getCreditDays() { return creditDays; }
    public String getCustomerType() { return customerType; }
    public boolean isBillWiseEnabled() { return billWiseEnabled; }
    public String getRouteCode() { return routeCode; }
    public boolean isEcommerceFlag() { return ecommerceFlag; }
    public boolean isActive() { return active; }
    public Long getVersion() { return version; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    public Long getCreatedBy() { return createdBy; }
    public Long getUpdatedBy() { return updatedBy; }
    public List<CustomerAddress> getAddresses() { return addresses; }
}
