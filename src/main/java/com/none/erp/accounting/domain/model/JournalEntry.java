package com.none.erp.accounting.domain.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Mutable journal-entry aggregate (header + lines). Constructed by the
 * {@code JournalPostingEngine} before persistence; the lines hold their resolved
 * account and debit/credit amounts.
 */
public final class JournalEntry {
    private Long id;
    private Long organizationId;
    private Long storeId;
    private String entryNo;
    private LocalDate entryDate;
    private String sourceType;
    private Long sourceId;
    private String narration;
    private String status;
    private OffsetDateTime postedAt;
    private final List<Line> lines = new ArrayList<>();

    public JournalEntry(Long organizationId, Long storeId, LocalDate entryDate, String sourceType,
                        Long sourceId, String narration, String status) {
        this.organizationId = organizationId;
        this.storeId = storeId;
        this.entryDate = entryDate;
        this.sourceType = sourceType;
        this.sourceId = sourceId;
        this.narration = narration;
        this.status = status;
    }

    public Long getId() { return id; }
    public Long getOrganizationId() { return organizationId; }
    public Long getStoreId() { return storeId; }
    public String getEntryNo() { return entryNo; }
    public LocalDate getEntryDate() { return entryDate; }
    public String getSourceType() { return sourceType; }
    public Long getSourceId() { return sourceId; }
    public String getNarration() { return narration; }
    public String getStatus() { return status; }
    public OffsetDateTime getPostedAt() { return postedAt; }
    public List<Line> getLines() { return lines; }

    public void setId(Long id) { this.id = id; }
    public void setEntryNo(String entryNo) { this.entryNo = entryNo; }
    public void setPostedAt(OffsetDateTime postedAt) { this.postedAt = postedAt; }
    public void addLine(Line line) { this.lines.add(line); }

    /** A single balanced-journal line. */
    public static final class Line {
        private Long id;
        private Long accountId;
        private BigDecimal debit;
        private BigDecimal credit;
        private Long partyId;
        private Long costCenterId;
        private String referenceNo;
        private String narration;

        public Line(Long accountId, BigDecimal debit, BigDecimal credit, Long partyId,
                    Long costCenterId, String referenceNo, String narration) {
            this.accountId = accountId;
            this.debit = debit;
            this.credit = credit;
            this.partyId = partyId;
            this.costCenterId = costCenterId;
            this.referenceNo = referenceNo;
            this.narration = narration;
        }

        public Long getId() { return id; }
        public Long getAccountId() { return accountId; }
        public BigDecimal getDebit() { return debit; }
        public BigDecimal getCredit() { return credit; }
        public Long getPartyId() { return partyId; }
        public Long getCostCenterId() { return costCenterId; }
        public String getReferenceNo() { return referenceNo; }
        public String getNarration() { return narration; }

        public void setId(Long id) { this.id = id; }
    }
}
