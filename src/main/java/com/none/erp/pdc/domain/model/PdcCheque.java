package com.none.erp.pdc.domain.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * A post-dated cheque tracked by the PDC module. A cheque sits in {@code PENDING}
 * until its {@code post_date}, when it is cleared (ledger posting through the
 * accounting posting contract), marked not cleared, or bounced (reversal posting,
 * followed optionally by resubmission as a new pending cheque).
 */
public class PdcCheque {

    public static final String DIRECTION_RECEIPT = "RECEIPT";
    public static final String DIRECTION_PAYMENT = "PAYMENT";

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_CLEARED = "CLEARED";
    public static final String STATUS_NOT_CLEARED = "NOT_CLEARED";
    public static final String STATUS_BOUNCED = "BOUNCED";

    private Long id;
    private Long organizationId;
    private String direction;
    private String chequeNo;
    private Long bankAccountId;
    private Long counterLedgerAccountId;
    private Long partyId;
    private BigDecimal amount;
    private LocalDate chequeDate;
    private LocalDate postDate;
    private String status;
    private String billNo;
    private Long resubmissionOfId;
    private OffsetDateTime clearedAt;
    private String clearNarration;
    private Long journalEntryId;
    private Long version;
    private Long createdBy;
    private Long updatedBy;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;

    public PdcCheque() {
    }

    public PdcCheque(Long id, Long organizationId, String direction, String chequeNo,
                     Long bankAccountId, Long counterLedgerAccountId, Long partyId,
                     BigDecimal amount, LocalDate chequeDate, LocalDate postDate,
                     String status, String billNo, Long resubmissionOfId,
                     OffsetDateTime clearedAt, String clearNarration, Long journalEntryId,
                     Long version, Long createdBy, Long updatedBy,
                     OffsetDateTime createdAt, OffsetDateTime updatedAt) {
        this.id = id;
        this.organizationId = organizationId;
        this.direction = direction;
        this.chequeNo = chequeNo;
        this.bankAccountId = bankAccountId;
        this.counterLedgerAccountId = counterLedgerAccountId;
        this.partyId = partyId;
        this.amount = amount;
        this.chequeDate = chequeDate;
        this.postDate = postDate;
        this.status = status;
        this.billNo = billNo;
        this.resubmissionOfId = resubmissionOfId;
        this.clearedAt = clearedAt;
        this.clearNarration = clearNarration;
        this.journalEntryId = journalEntryId;
        this.version = version;
        this.createdBy = createdBy;
        this.updatedBy = updatedBy;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public boolean isReceipt() {
        return DIRECTION_RECEIPT.equals(direction);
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

    public String getDirection() {
        return direction;
    }

    public void setDirection(String direction) {
        this.direction = direction;
    }

    public String getChequeNo() {
        return chequeNo;
    }

    public void setChequeNo(String chequeNo) {
        this.chequeNo = chequeNo;
    }

    public Long getBankAccountId() {
        return bankAccountId;
    }

    public void setBankAccountId(Long bankAccountId) {
        this.bankAccountId = bankAccountId;
    }

    public Long getCounterLedgerAccountId() {
        return counterLedgerAccountId;
    }

    public void setCounterLedgerAccountId(Long counterLedgerAccountId) {
        this.counterLedgerAccountId = counterLedgerAccountId;
    }

    public Long getPartyId() {
        return partyId;
    }

    public void setPartyId(Long partyId) {
        this.partyId = partyId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public LocalDate getChequeDate() {
        return chequeDate;
    }

    public void setChequeDate(LocalDate chequeDate) {
        this.chequeDate = chequeDate;
    }

    public LocalDate getPostDate() {
        return postDate;
    }

    public void setPostDate(LocalDate postDate) {
        this.postDate = postDate;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getBillNo() {
        return billNo;
    }

    public void setBillNo(String billNo) {
        this.billNo = billNo;
    }

    public Long getResubmissionOfId() {
        return resubmissionOfId;
    }

    public void setResubmissionOfId(Long resubmissionOfId) {
        this.resubmissionOfId = resubmissionOfId;
    }

    public OffsetDateTime getClearedAt() {
        return clearedAt;
    }

    public void setClearedAt(OffsetDateTime clearedAt) {
        this.clearedAt = clearedAt;
    }

    public String getClearNarration() {
        return clearNarration;
    }

    public void setClearNarration(String clearNarration) {
        this.clearNarration = clearNarration;
    }

    public Long getJournalEntryId() {
        return journalEntryId;
    }

    public void setJournalEntryId(Long journalEntryId) {
        this.journalEntryId = journalEntryId;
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
