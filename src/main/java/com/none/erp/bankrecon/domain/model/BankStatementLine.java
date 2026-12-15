package com.none.erp.bankrecon.domain.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * One movement on an imported bank statement.
 *
 * <p><b>Sign convention</b>: {@code amount > 0} is money INTO the bank (deposit,
 * receipt, interest credit) and corresponds to a DEBIT journal line on the bank
 * ledger account (asset increase); {@code amount < 0} is money OUT of the bank
 * (payment, charge, fee) and corresponds to a CREDIT journal line. This matches
 * the system's posting convention (captured customer payments debit cash/bank;
 * PDC receipt clearing debits the bank account).</p>
 *
 * <p>Match lifecycle: UNMATCHED -> MATCHED (match_type AUTO when found by
 * auto-match, MANUAL when matched by a user to an existing POSTED journal
 * entry, POSTED when the line itself was posted from this module) or
 * UNMATCHED -> IGNORED.</p>
 */
public class BankStatementLine {

    public static final String MATCH_UNMATCHED = "UNMATCHED";
    public static final String MATCH_MATCHED = "MATCHED";
    public static final String MATCH_IGNORED = "IGNORED";

    public static final String TYPE_AUTO = "AUTO";
    public static final String TYPE_MANUAL = "MANUAL";
    public static final String TYPE_POSTED = "POSTED";

    private Long id;
    private Long organizationId;
    private Long statementId;
    private Integer lineNo;
    private LocalDate valueDate;
    private String description;
    private String referenceNo;
    private BigDecimal amount;
    private String matchStatus;
    private Long matchedJournalEntryId;
    private OffsetDateTime matchedAt;
    private Long matchedBy;
    private String matchType;
    private Long postedJournalEntryId;
    private Long version;
    private Long createdBy;
    private Long updatedBy;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;

    public BankStatementLine() {
    }

    public BankStatementLine(Long id, Long organizationId, Long statementId, Integer lineNo,
                             LocalDate valueDate, String description, String referenceNo,
                             BigDecimal amount, String matchStatus, Long matchedJournalEntryId,
                             OffsetDateTime matchedAt, Long matchedBy, String matchType,
                             Long postedJournalEntryId, Long version, Long createdBy, Long updatedBy,
                             OffsetDateTime createdAt, OffsetDateTime updatedAt) {
        this.id = id;
        this.organizationId = organizationId;
        this.statementId = statementId;
        this.lineNo = lineNo;
        this.valueDate = valueDate;
        this.description = description;
        this.referenceNo = referenceNo;
        this.amount = amount;
        this.matchStatus = matchStatus;
        this.matchedJournalEntryId = matchedJournalEntryId;
        this.matchedAt = matchedAt;
        this.matchedBy = matchedBy;
        this.matchType = matchType;
        this.postedJournalEntryId = postedJournalEntryId;
        this.version = version;
        this.createdBy = createdBy;
        this.updatedBy = updatedBy;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    /** Signed amount from the bank's ledger perspective: debit on the bank account minus credit. */
    public boolean isMoneyIn() {
        return amount != null && amount.signum() > 0;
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

    public Long getStatementId() {
        return statementId;
    }

    public void setStatementId(Long statementId) {
        this.statementId = statementId;
    }

    public Integer getLineNo() {
        return lineNo;
    }

    public void setLineNo(Integer lineNo) {
        this.lineNo = lineNo;
    }

    public LocalDate getValueDate() {
        return valueDate;
    }

    public void setValueDate(LocalDate valueDate) {
        this.valueDate = valueDate;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getReferenceNo() {
        return referenceNo;
    }

    public void setReferenceNo(String referenceNo) {
        this.referenceNo = referenceNo;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public String getMatchStatus() {
        return matchStatus;
    }

    public void setMatchStatus(String matchStatus) {
        this.matchStatus = matchStatus;
    }

    public Long getMatchedJournalEntryId() {
        return matchedJournalEntryId;
    }

    public void setMatchedJournalEntryId(Long matchedJournalEntryId) {
        this.matchedJournalEntryId = matchedJournalEntryId;
    }

    public OffsetDateTime getMatchedAt() {
        return matchedAt;
    }

    public void setMatchedAt(OffsetDateTime matchedAt) {
        this.matchedAt = matchedAt;
    }

    public Long getMatchedBy() {
        return matchedBy;
    }

    public void setMatchedBy(Long matchedBy) {
        this.matchedBy = matchedBy;
    }

    public String getMatchType() {
        return matchType;
    }

    public void setMatchType(String matchType) {
        this.matchType = matchType;
    }

    public Long getPostedJournalEntryId() {
        return postedJournalEntryId;
    }

    public void setPostedJournalEntryId(Long postedJournalEntryId) {
        this.postedJournalEntryId = postedJournalEntryId;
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
