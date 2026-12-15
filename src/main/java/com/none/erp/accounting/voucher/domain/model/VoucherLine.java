package com.none.erp.accounting.voucher.domain.model;

import java.math.BigDecimal;
import java.time.LocalDate;

/** One debit-XOR-credit line of a voucher. */
public class VoucherLine {

    private Long id;
    private Long voucherId;
    private Integer lineNo;
    private Long accountId;
    private BigDecimal debit;
    private BigDecimal credit;
    private Long partyId;
    private String billNo;
    private LocalDate billDate;
    private Long costCenterId;
    private String narration;

    public VoucherLine() { }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getVoucherId() { return voucherId; }
    public void setVoucherId(Long voucherId) { this.voucherId = voucherId; }
    public Integer getLineNo() { return lineNo; }
    public void setLineNo(Integer lineNo) { this.lineNo = lineNo; }
    public Long getAccountId() { return accountId; }
    public void setAccountId(Long accountId) { this.accountId = accountId; }
    public BigDecimal getDebit() { return debit; }
    public void setDebit(BigDecimal debit) { this.debit = debit; }
    public BigDecimal getCredit() { return credit; }
    public void setCredit(BigDecimal credit) { this.credit = credit; }
    public Long getPartyId() { return partyId; }
    public void setPartyId(Long partyId) { this.partyId = partyId; }
    public String getBillNo() { return billNo; }
    public void setBillNo(String billNo) { this.billNo = billNo; }
    public LocalDate getBillDate() { return billDate; }
    public void setBillDate(LocalDate billDate) { this.billDate = billDate; }
    public Long getCostCenterId() { return costCenterId; }
    public void setCostCenterId(Long costCenterId) { this.costCenterId = costCenterId; }
    public String getNarration() { return narration; }
    public void setNarration(String narration) { this.narration = narration; }
}
