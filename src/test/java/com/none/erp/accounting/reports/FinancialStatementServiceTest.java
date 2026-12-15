package com.none.erp.accounting.reports;

import com.none.erp.accounting.domain.model.AccountingPeriod;
import com.none.erp.accounting.domain.repository.AccountingPeriodRepository;
import com.none.erp.accounting.domain.repository.FinancialStatementRepository;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FinancialStatementServiceTest {

    private static final Long ORG = 42L;
    private static final LocalDate JAN_1 = LocalDate.of(2026, 1, 1);
    private static final LocalDate MAR_31 = LocalDate.of(2026, 3, 31);

    @Mock FinancialStatementRepository statements;
    @Mock AccountingPeriodRepository periods;
    FinancialStatementService service;

    @BeforeEach
    void setUp() {
        service = new FinancialStatementService(statements, periods);
        CurrentUserContext.set(7L, ORG);
    }

    @AfterEach
    void clear() {
        CurrentUserContext.clear();
    }

    private FinancialStatementRepository.AccountBalanceRow balance(Long id, String code, String type,
                                                                   Long groupId, String debit, String credit) {
        return new FinancialStatementRepository.AccountBalanceRow(id, code, code + " name",
                groupId, type, new BigDecimal(debit), new BigDecimal(credit));
    }

    private void stubGroupTree() {
        when(statements.accountGroups(ORG)).thenReturn(List.of(
                new FinancialStatementRepository.GroupRow(4L, null, "4000", "Income"),
                new FinancialStatementRepository.GroupRow(5L, null, "5000", "Expenses"),
                new FinancialStatementRepository.GroupRow(1L, null, "1000", "Current Assets"),
                new FinancialStatementRepository.GroupRow(2L, null, "2000", "Current Liabilities"),
                new FinancialStatementRepository.GroupRow(3L, null, "3000", "Equity")));
    }

    // --- Profit and loss ------------------------------------------------------

    @Test
    void profitAndLossAggregatesNaturalBalancesWithGroupSubtotals() {
        stubGroupTree();
        when(statements.accountBalances(ORG, JAN_1, MAR_31)).thenReturn(List.of(
                balance(10L, "4000", "INCOME", 4L, "0.00", "1000.00"),
                balance(11L, "4010", "INCOME", 4L, "0.00", "250.00"),
                balance(20L, "5000", "EXPENSE", 5L, "400.00", "0.00"),
                balance(30L, "1000", "ASSET", 1L, "5000.00", "0.00")));

        var response = service.profitAndLoss(JAN_1, MAR_31);

        assertThat(response.statement()).isEqualTo("PROFIT_AND_LOSS");
        assertThat(response.netProfit()).isEqualByComparingTo("850.00");
        var revenue = response.sections().get(0);
        assertThat(revenue.section()).isEqualTo("REVENUE");
        assertThat(revenue.total()).isEqualByComparingTo("1250.00");
        assertThat(revenue.groups()).hasSize(1);
        assertThat(revenue.groups().get(0).code()).isEqualTo("4000");
        assertThat(revenue.groups().get(0).name()).isEqualTo("Income");
        assertThat(revenue.groups().get(0).subtotal()).isEqualByComparingTo("1250.00");
        assertThat(revenue.groups().get(0).accounts()).hasSize(2);
        var expenses = response.sections().get(1);
        assertThat(expenses.total()).isEqualByComparingTo("400.00");
        // The ASSET account must not leak into the P&L.
        assertThat(revenue.groups().stream().flatMap(g -> g.accounts().stream())
                .noneMatch(l -> "1000".equals(l.code()))).isTrue();
    }

    @Test
    void profitAndLossRejectsInvertedRange() {
        assertThatThrownBy(() -> service.profitAndLoss(MAR_31, JAN_1))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // --- Balance sheet --------------------------------------------------------

    @Test
    void balanceSheetAggregatesAsOfWithNaturalDirectionsAndPeriodEarnings() {
        stubGroupTree();
        when(statements.accountBalances(ORG, null, MAR_31)).thenReturn(List.of(
                balance(30L, "1000", "ASSET", 1L, "5000.00", "0.00"),
                balance(40L, "2000", "LIABILITY", 2L, "0.00", "2000.00"),
                balance(50L, "3000", "EQUITY", 3L, "0.00", "1500.00")));
        when(periods.findPeriodCovering(ORG, MAR_31)).thenReturn(Optional.of(new AccountingPeriod(
                9L, ORG, "2026-Q1", JAN_1, MAR_31, "OPEN", null, null, 0L, null, null, null, null)));
        when(statements.accountBalances(ORG, JAN_1, MAR_31)).thenReturn(List.of(
                balance(10L, "4000", "INCOME", 4L, "0.00", "900.00"),
                balance(20L, "5000", "EXPENSE", 5L, "400.00", "0.00")));

        var response = service.balanceSheet(MAR_31);

        assertThat(response.statement()).isEqualTo("BALANCE_SHEET");
        assertThat(response.totalAssets()).isEqualByComparingTo("5000.00");
        assertThat(response.totalLiabilities()).isEqualByComparingTo("2000.00");
        // Equity 1500 + current-period earnings (900 income - 400 expense) = 2000.
        assertThat(response.totalEquity()).isEqualByComparingTo("2000.00");
        assertThat(response.liabilityPlusEquity()).isEqualByComparingTo("4000.00");
        assertThat(response.netProfit()).isEqualByComparingTo("500.00");

        var equity = response.sections().get(2);
        assertThat(equity.section()).isEqualTo("EQUITY");
        assertThat(equity.groups()).hasSize(2);
        var earnings = equity.groups().stream()
                .filter(g -> "CURRENT_PERIOD_EARNINGS".equals(g.code())).findFirst().orElseThrow();
        assertThat(earnings.accounts().get(0).name()).isEqualTo("Current Period Earnings");
        assertThat(earnings.accounts().get(0).balance()).isEqualByComparingTo("500.00");
    }

    @Test
    void balanceSheetUsesFullLedgerHistoryWhenNoPeriodCoversAsOf() {
        stubGroupTree();
        when(statements.accountBalances(eq(ORG), isNull(), eq(MAR_31))).thenReturn(List.of(
                balance(30L, "1000", "ASSET", 1L, "1000.00", "0.00")));
        when(periods.findPeriodCovering(ORG, MAR_31)).thenReturn(Optional.empty());
        // Earnings window collapses to the same unbounded query.

        var response = service.balanceSheet(MAR_31);

        assertThat(response.totalAssets()).isEqualByComparingTo("1000.00");
        assertThat(response.totalLiabilities()).isEqualByComparingTo("0.00");
        assertThat(response.totalEquity()).isEqualByComparingTo("0.00");
    }

    @Test
    void ungroupedAccountsAreNeverDropped() {
        stubGroupTree();
        when(statements.accountBalances(ORG, JAN_1, MAR_31)).thenReturn(List.of(
                balance(10L, "4000", "INCOME", null, "0.00", "300.00")));

        var response = service.profitAndLoss(JAN_1, MAR_31);

        var revenue = response.sections().get(0);
        assertThat(revenue.total()).isEqualByComparingTo("300.00");
        assertThat(revenue.groups().get(0).code()).isEqualTo("UNGROUPED");
        assertThat(revenue.groups().get(0).groupId()).isNull();
    }
}
