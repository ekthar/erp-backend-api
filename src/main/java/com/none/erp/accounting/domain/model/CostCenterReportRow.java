package com.none.erp.accounting.domain.model;

import java.math.BigDecimal;

/**
 * Immutable projected row of the cost-center ledger report: ledger-wise totals of
 * POSTED journal lines tagged with a cost center, grouped by account.
 */
public record CostCenterReportRow(Long accountId, String accountCode, String accountName,
                                  BigDecimal totalDebit, BigDecimal totalCredit) {
}
