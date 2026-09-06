package com.none.erp.accounting.voucher.domain.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Read model backing the printable voucher view: the header fields plus the
 * organization display data and the resolved account codes/names for every line.
 */
public record VoucherPrintData(
        Long id,
        String voucherNo,
        String voucherType,
        LocalDate voucherDate,
        LocalDate referenceDate,
        String narration,
        String chequeNumber,
        boolean billWise,
        BigDecimal totalAmount,
        String status,
        String orgName,
        String orgCode,
        Long cashBankAccountId,
        String cashBankAccountName,
        List<VoucherLinePrintRow> lines
) {
    /** One printable line with its resolved ledger account. */
    public record VoucherLinePrintRow(
            Integer lineNo,
            Long accountId,
            String accountCode,
            String accountName,
            BigDecimal debit,
            BigDecimal credit,
            Long partyId,
            String billNo,
            LocalDate billDate,
            Long costCenterId,
            String narration
    ) { }
}
