package com.none.erp.accounting.reports;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Response shapes for the financial statements. Sections carry group subtotals rolled up
 * through the account_groups tree; each account line shows the aggregated debit/credit and
 * the natural-direction balance. {@code netProfit} is populated on the profit-and-loss
 * statement; the balance-sheet totals (with current-period earnings folded into equity)
 * are populated on the balance sheet and {@code liabilityPlusEquity} must equal
 * {@code totalAssets} for a healthy ledger.
 */
public final class FinancialStatementDto {
    private FinancialStatementDto() { }

    /** One account's aggregated contribution: raw debit/credit plus the natural-direction balance. */
    public record StatementLine(
            Long accountId, String code, String name,
            BigDecimal debit, BigDecimal credit, BigDecimal balance
    ) { }

    /** One account group with the subtotal of its member accounts' natural balances. */
    public record StatementGroup(
            Long groupId, String code, String name, BigDecimal subtotal, List<StatementLine> accounts
    ) { }

    /** One statement section (REVENUE, EXPENSE, ASSET, LIABILITY, EQUITY) with group subtotals. */
    public record StatementSection(
            String section, List<StatementGroup> groups, BigDecimal total
    ) { }

    public record FinancialStatementResponse(
            String statement, LocalDate from, LocalDate to,
            List<StatementSection> sections,
            BigDecimal netProfit,
            BigDecimal totalAssets, BigDecimal totalLiabilities, BigDecimal totalEquity,
            BigDecimal liabilityPlusEquity
    ) { }
}
