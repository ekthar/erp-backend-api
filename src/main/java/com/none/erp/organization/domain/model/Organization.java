package com.none.erp.organization.domain.model;

import java.time.OffsetDateTime;

public class Organization {

    private final Long id;
    private final String code;
    private final String name;
    private final String legalName;
    private final String baseCurrency;
    private final String timezone;
    private final Boolean isActive;
    private final OffsetDateTime createdAt;
    private final OffsetDateTime updatedAt;
    private final OffsetDateTime onboardingCompletedAt;

    public Organization(Long id, String code, String name, String legalName, String baseCurrency, String timezone, Boolean isActive, OffsetDateTime createdAt, OffsetDateTime updatedAt) {
        this(id, code, name, legalName, baseCurrency, timezone, isActive, createdAt, updatedAt, null);
    }

    public Organization(Long id, String code, String name, String legalName, String baseCurrency,
                        String timezone, Boolean isActive, OffsetDateTime createdAt,
                        OffsetDateTime updatedAt, OffsetDateTime onboardingCompletedAt) {
        this.id = id;
        this.code = code;
        this.name = name;
        this.legalName = legalName;
        this.baseCurrency = baseCurrency;
        this.timezone = timezone;
        this.isActive = isActive;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.onboardingCompletedAt = onboardingCompletedAt;
    }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public String getLegalName() { return legalName; }
    public String getBaseCurrency() { return baseCurrency; }
    public String getTimezone() { return timezone; }
    public Boolean isActive() { return isActive; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    public OffsetDateTime getOnboardingCompletedAt() { return onboardingCompletedAt; }
}
