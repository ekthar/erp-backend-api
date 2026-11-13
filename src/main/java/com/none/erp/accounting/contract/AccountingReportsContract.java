package com.none.erp.accounting.contract;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Cross-module read port for accounting-owned figures behind the operational dashboard,
 * owned by the accounting module. The reporting module depends on this contract instead
 * of reaching into the accounting sub-ledger or ledger tables (same boundary pattern as
 * {@link ChartOfAccountsProvisioningContract}).
 */
public interface AccountingReportsContract {

    /**
     * Snapshots the dashboard's accounting figures for an organization as of a date:
     * the posted cash &amp; bank balance (standard chart group codes 1110 Cash / 1120 Bank)
     * and AR/AP outstanding totals split by the standard days-past-due aging buckets.
     *
     * @param organizationId the organization to read (explicit, never the caller's tenant)
     * @param asOf           aging reference date; {@code null} means today
     */
    AccountingSnapshot accountingSnapshot(Long organizationId, LocalDate asOf);

    /** Accounting figures behind the dashboard KPI tiles. */
    record AccountingSnapshot(BigDecimal cashAndBank, AgingSnapshot receivables, AgingSnapshot payables) { }

    /**
     * Outstanding total split by days-past-due buckets (CURRENT, 1-30, 31-60, 61-90, 90+),
     * mirroring the sub-ledger aging convention.
     */
    record AgingSnapshot(BigDecimal total, BigDecimal current, BigDecimal days1To30,
                         BigDecimal days31To60, BigDecimal days61To90, BigDecimal days90Plus) { }
}
