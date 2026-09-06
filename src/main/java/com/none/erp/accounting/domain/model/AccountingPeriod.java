package com.none.erp.accounting.domain.model;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/** Mutable accounting-period aggregate (an org-scoped fiscal posting window). */
public final class AccountingPeriod {

    public static final String STATUS_OPEN = "OPEN";
    public static final String STATUS_CLOSED = "CLOSED";
    public static final String STATUS_LOCKED = "LOCKED";

    private Long id;
    private Long organizationId;
    private String periodName;
    private LocalDate startDate;
    private LocalDate endDate;
    private String status;
    private Long closedBy;
    private OffsetDateTime closedAt;
    private Long version;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
    private Long createdBy;
    private Long updatedBy;

    public AccountingPeriod(Long id, Long organizationId, String periodName, LocalDate startDate,
                            LocalDate endDate, String status, Long closedBy, OffsetDateTime closedAt,
                            Long version, OffsetDateTime createdAt, OffsetDateTime updatedAt,
                            Long createdBy, Long updatedBy) {
        this.id = id;
        this.organizationId = organizationId;
        this.periodName = periodName;
        this.startDate = startDate;
        this.endDate = endDate;
        this.status = status;
        this.closedBy = closedBy;
        this.closedAt = closedAt;
        this.version = version;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.createdBy = createdBy;
        this.updatedBy = updatedBy;
    }

    public Long getId() { return id; }
    public Long getOrganizationId() { return organizationId; }
    public String getPeriodName() { return periodName; }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getEndDate() { return endDate; }
    public String getStatus() { return status; }
    public Long getClosedBy() { return closedBy; }
    public OffsetDateTime getClosedAt() { return closedAt; }
    public Long getVersion() { return version; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    public Long getCreatedBy() { return createdBy; }
    public Long getUpdatedBy() { return updatedBy; }

    public void setClosedBy(Long closedBy) { this.closedBy = closedBy; }
    public void setClosedAt(OffsetDateTime closedAt) { this.closedAt = closedAt; }
    public void setUpdatedAt(OffsetDateTime updatedAt) { this.updatedAt = updatedAt; }
    public void setUpdatedBy(Long updatedBy) { this.updatedBy = updatedBy; }
}
