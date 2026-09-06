package com.none.erp.bankrecon.domain.model;

import java.time.OffsetDateTime;

/**
 * An imported bank statement for one bank ledger account. Lifecycle:
 * OPEN (lines can be matched, ignored and posted) -> RECONCILED (final).
 */
public class BankStatement {

    public static final String STATUS_OPEN = "OPEN";
    public static final String STATUS_RECONCILED = "RECONCILED";

    private Long id;
    private Long organizationId;
    private Long bankAccountId;
    private String statementRef;
    private java.time.LocalDate fromDate;
    private java.time.LocalDate toDate;
    private Long importedBy;
    private OffsetDateTime importedAt;
    private String status;
    private Long version;
    private Long createdBy;
    private Long updatedBy;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;

    public BankStatement() {
    }

    public BankStatement(Long id, Long organizationId, Long bankAccountId, String statementRef,
                         java.time.LocalDate fromDate, java.time.LocalDate toDate,
                         Long importedBy, OffsetDateTime importedAt, String status, Long version,
                         Long createdBy, Long updatedBy, OffsetDateTime createdAt, OffsetDateTime updatedAt) {
        this.id = id;
        this.organizationId = organizationId;
        this.bankAccountId = bankAccountId;
        this.statementRef = statementRef;
        this.fromDate = fromDate;
        this.toDate = toDate;
        this.importedBy = importedBy;
        this.importedAt = importedAt;
        this.status = status;
        this.version = version;
        this.createdBy = createdBy;
        this.updatedBy = updatedBy;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public boolean isOpen() {
        return STATUS_OPEN.equals(status);
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getOrganizationId() {
        return organizationId;
    }

    public void setOrganizationId(Long organizationId) {
        this.organizationId = organizationId;
    }

    public Long getBankAccountId() {
        return bankAccountId;
    }

    public void setBankAccountId(Long bankAccountId) {
        this.bankAccountId = bankAccountId;
    }

    public String getStatementRef() {
        return statementRef;
    }

    public void setStatementRef(String statementRef) {
        this.statementRef = statementRef;
    }

    public java.time.LocalDate getFromDate() {
        return fromDate;
    }

    public void setFromDate(java.time.LocalDate fromDate) {
        this.fromDate = fromDate;
    }

    public java.time.LocalDate getToDate() {
        return toDate;
    }

    public void setToDate(java.time.LocalDate toDate) {
        this.toDate = toDate;
    }

    public Long getImportedBy() {
        return importedBy;
    }

    public void setImportedBy(Long importedBy) {
        this.importedBy = importedBy;
    }

    public OffsetDateTime getImportedAt() {
        return importedAt;
    }

    public void setImportedAt(OffsetDateTime importedAt) {
        this.importedAt = importedAt;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Long getVersion() {
        return version;
    }

    public void setVersion(Long version) {
        this.version = version;
    }

    public Long getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(Long createdBy) {
        this.createdBy = createdBy;
    }

    public Long getUpdatedBy() {
        return updatedBy;
    }

    public void setUpdatedBy(Long updatedBy) {
        this.updatedBy = updatedBy;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(OffsetDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(OffsetDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
