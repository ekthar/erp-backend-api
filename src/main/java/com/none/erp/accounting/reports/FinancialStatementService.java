package com.none.erp.accounting.reports;

import com.none.erp.accounting.domain.model.AccountingPeriod;
import com.none.erp.accounting.domain.repository.AccountingPeriodRepository;
import com.none.erp.accounting.domain.repository.FinancialStatementRepository;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Profit-and-loss and balance-sheet computation from POSTED journal lines.
 *
 * <p>Aggregation mirrors the trial balance: posted debit/credit summed per account, then
 * mapped through the account_groups tree in memory — each account contributes its
 * natural-direction balance (credit-negative accounts like INCOME/LIABILITY/EQUITY use
 * credit minus debit; debit-natured accounts like EXPENSE/ASSET use debit minus credit)
 * to its direct group's subtotal. The balance sheet additionally folds the current-period
 * earnings (net INCOME minus EXPENSE from the covering period's start — or the beginning
 * of the ledger when no period row covers the date — up to and including {@code asOf})
 * into Equity as 'Current Period Earnings'. A null account group collects its accounts
 * under an UNGROUPED pseudo group so balances are never dropped.</p>
 */
@Service
public class FinancialStatementService {

    static final String TYPE_INCOME = "INCOME";
    static final String TYPE_EXPENSE = "EXPENSE";
    static final String TYPE_ASSET = "ASSET";
    static final String TYPE_LIABILITY = "LIABILITY";
    static final String TYPE_EQUITY = "EQUITY";

    private static final String UNGROUPED_CODE = "UNGROUPED";

    private final FinancialStatementRepository statements;
    private final AccountingPeriodRepository periods;

    public FinancialStatementService(FinancialStatementRepository statements, AccountingPeriodRepository periods) {
        this.statements = statements;
        this.periods = periods;
    }

    /** Revenue and expenses with group subtotals and the resulting net profit. */
    @Transactional(readOnly = true)
    public FinancialStatementDto.FinancialStatementResponse profitAndLoss(LocalDate from, LocalDate to) {
        if (to.isBefore(from)) {
            throw new IllegalArgumentException("Profit-and-loss end date must not precede start date");
        }
        Long org = effectiveOrganizationId();
        List<FinancialStatementRepository.AccountBalanceRow> balances =
                statements.accountBalances(org, from, to);
        Map<Long, FinancialStatementRepository.GroupRow> groups = groupTree(org);

        Aggregator income = section(balances, TYPE_INCOME, false, groups);
        Aggregator expense = section(balances, TYPE_EXPENSE, true, groups);
        BigDecimal netProfit = money(income.total.subtract(expense.total));

        List<FinancialStatementDto.StatementSection> sections = List.of(
                income.toSection("REVENUE"), expense.toSection("EXPENSE"));
        return new FinancialStatementDto.FinancialStatementResponse("PROFIT_AND_LOSS", from, to,
                sections, netProfit, null, null, null, null);
    }

    /**
     * Assets, liabilities, and equity as of (and including) {@code asOf}, plus the
     * current-period earnings line under Equity.
     */
    @Transactional(readOnly = true)
    public FinancialStatementDto.FinancialStatementResponse balanceSheet(LocalDate asOf) {
        Long org = effectiveOrganizationId();
        List<FinancialStatementRepository.AccountBalanceRow> balances =
                statements.accountBalances(org, null, asOf);
        Map<Long, FinancialStatementRepository.GroupRow> groups = groupTree(org);

        Aggregator assets = section(balances, TYPE_ASSET, true, groups);
        Aggregator liabilities = section(balances, TYPE_LIABILITY, false, groups);
        Aggregator equity = section(balances, TYPE_EQUITY, false, groups);

        // Current-period earnings: net income/expense from the covering period's start (or
        // the beginning of the ledger when the org has no period row over the date).
        LocalDate earningsFrom = periods.findPeriodCovering(org, asOf)
                .map(AccountingPeriod::getStartDate).orElse(null);
        List<FinancialStatementRepository.AccountBalanceRow> pAndLBalances =
                statements.accountBalances(org, earningsFrom, asOf);
        BigDecimal incomeNet = section(pAndLBalances, TYPE_INCOME, false, groups).total;
        BigDecimal expenseNet = section(pAndLBalances, TYPE_EXPENSE, true, groups).total;
        BigDecimal earnings = money(incomeNet.subtract(expenseNet));

        equity.addSyntheticLine("CURRENT_PERIOD_EARNINGS", "Current Period Earnings", earnings);

        BigDecimal totalEquity = equity.total;
        BigDecimal liabilityPlusEquity = money(liabilities.total.add(totalEquity));
        List<FinancialStatementDto.StatementSection> sections = List.of(
                assets.toSection("ASSET"), liabilities.toSection("LIABILITY"), equity.toSection("EQUITY"));
        return new FinancialStatementDto.FinancialStatementResponse("BALANCE_SHEET", null, asOf,
                sections, earnings, assets.total, liabilities.total, totalEquity, liabilityPlusEquity);
    }

    // --- Aggregation ----------------------------------------------------------

    /** All groups of the org keyed by id for group code/name resolution. */
    private Map<Long, FinancialStatementRepository.GroupRow> groupTree(Long org) {
        Map<Long, FinancialStatementRepository.GroupRow> groups = new LinkedHashMap<>();
        for (FinancialStatementRepository.GroupRow group : statements.accountGroups(org)) {
            groups.put(group.id(), group);
        }
        return groups;
    }

    /**
     * Folds the rows of one account type into group subtotals. {@code debitNatured} picks
     * the natural-direction balance: debit minus credit for ASSET/EXPENSE, credit minus
     * debit for everything else.
     */
    private Aggregator section(List<FinancialStatementRepository.AccountBalanceRow> balances,
                               String accountType, boolean debitNatured,
                               Map<Long, FinancialStatementRepository.GroupRow> groups) {
        Aggregator aggregator = new Aggregator(groups);
        for (FinancialStatementRepository.AccountBalanceRow row : balances) {
            if (!accountType.equals(row.accountType())) {
                continue;
            }
            BigDecimal debit = money(row.totalDebit());
            BigDecimal credit = money(row.totalCredit());
            BigDecimal balance = debitNatured ? debit.subtract(credit) : credit.subtract(debit);
            aggregator.add(row, balance);
        }
        return aggregator;
    }

    /** In-memory tree roll-up: direct-group subtotals with a stable, deterministic order. */
    private static final class Aggregator {

        private final Map<Long, FinancialStatementRepository.GroupRow> groups;
        private final Map<Long, List<FinancialStatementDto.StatementLine>> linesByGroup = new LinkedHashMap<>();
        // Synthetic lines (e.g. current-period earnings) carry their own group label.
        private final Map<Long, FinancialStatementRepository.GroupRow> syntheticGroups = new LinkedHashMap<>();
        private BigDecimal total = BigDecimal.ZERO;

        private Aggregator(Map<Long, FinancialStatementRepository.GroupRow> groups) {
            this.groups = groups;
        }

        void add(FinancialStatementRepository.AccountBalanceRow row, BigDecimal balance) {
            Long groupId = row.accountGroupId() == null ? -1L : row.accountGroupId();
            linesByGroup.computeIfAbsent(groupId, k -> new ArrayList<>())
                    .add(new FinancialStatementDto.StatementLine(row.accountId(), row.code(), row.name(),
                            money(row.totalDebit()), money(row.totalCredit()), balance));
            total = total.add(balance);
        }

        void addSyntheticLine(String code, String name, BigDecimal balance) {
            syntheticGroups.putIfAbsent(-2L, new FinancialStatementRepository.GroupRow(null, null, code, name));
            linesByGroup.computeIfAbsent(-2L, k -> new ArrayList<>())
                    .add(new FinancialStatementDto.StatementLine(null, code, name,
                            balance.signum() > 0 ? null : balance.negate(),
                            balance.signum() > 0 ? balance : null, balance));
            total = total.add(balance);
        }

        List<FinancialStatementDto.StatementGroup> groups() {
        List<FinancialStatementDto.StatementGroup> result = new ArrayList<>();
        for (Map.Entry<Long, List<FinancialStatementDto.StatementLine>> entry : linesByGroup.entrySet()) {
            BigDecimal subtotal = entry.getValue().stream()
                    .map(FinancialStatementDto.StatementLine::balance)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            // Group code/name resolved from the account_groups tree; accounts without a
            // group (or the synthetic earnings line) get stable pseudo labels.
            FinancialStatementRepository.GroupRow meta = groups.get(entry.getKey());
            if (meta == null) {
                meta = syntheticGroups.get(entry.getKey());
            }
            String code = meta == null ? UNGROUPED_CODE : meta.code();
            String name = meta == null ? "Ungrouped accounts" : meta.name();
            result.add(new FinancialStatementDto.StatementGroup(
                    entry.getKey() < 0 ? null : entry.getKey(), code, name, money(subtotal),
                    List.copyOf(entry.getValue())));
        }
        return result;
        }

        FinancialStatementDto.StatementSection toSection(String sectionName) {
            return new FinancialStatementDto.StatementSection(sectionName, groups(), money(total));
        }
    }

    private static BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }

    private Long effectiveOrganizationId() {
        return CurrentUserContext.getEffectiveOrganizationId() != null
                ? CurrentUserContext.getEffectiveOrganizationId()
                : CurrentUserContext.getCurrentOrganizationId().orElseThrow(MissingOrganizationContextException::new);
    }
}
