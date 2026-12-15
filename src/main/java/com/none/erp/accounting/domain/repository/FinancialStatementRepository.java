package com.none.erp.accounting.domain.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Read port behind the financial statements (P&amp;L and balance sheet). Aggregates POSTED
 * journal lines per account — with the account's group and type so the service can map the
 * flat balances through the account_groups tree — mirroring the trial-balance projection.
 */
public interface FinancialStatementRepository {

    /**
     * Aggregated posted debit/credit per account for the org. {@code from} and {@code to}
     * are each optional (null = unbounded), so the balance sheet can aggregate everything
     * up to and including {@code to} while the P&amp;L uses a closed range.
     */
    List<AccountBalanceRow> accountBalances(Long organizationId, LocalDate from, LocalDate to);

    /** All account groups of the org (id/parent/code/name) for in-memory tree roll-up. */
    List<GroupRow> accountGroups(Long organizationId);

    /** Aggregated posted debit/credit for one account; code/name/group/type included. */
    record AccountBalanceRow(Long accountId, String code, String name, Long accountGroupId,
                             String accountType, BigDecimal totalDebit, BigDecimal totalCredit) { }

    /** One node of the account_groups tree. */
    record GroupRow(Long id, Long parentId, String code, String name) { }
}
