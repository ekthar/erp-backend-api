package com.none.erp.accounting.application.service;

import com.none.erp.accounting.contract.AccountingReportsContract.AccountingSnapshot;
import com.none.erp.accounting.domain.model.SubLedgerRow;
import com.none.erp.accounting.domain.repository.AccountingRepository;
import com.none.erp.accounting.domain.repository.FinancialStatementRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Unit tests for the accounting reports contract (cash &amp; bank roll-up + aging reuse). */
class AccountingReportsContractImplTest {

    private static final Long ORG = 42L;
    private static final LocalDate AS_OF = LocalDate.of(2026, 9, 29);

    private AccountingRepository accountingRepository;
    private FinancialStatementRepository financialStatementRepository;
    private AccountingReportsContractImpl service;

    @BeforeEach
    void setUp() {
        accountingRepository = mock(AccountingRepository.class);
        financialStatementRepository = mock(FinancialStatementRepository.class);
        service = new AccountingReportsContractImpl(accountingRepository, financialStatementRepository);

        when(financialStatementRepository.accountGroups(ORG)).thenReturn(List.of(
                new FinancialStatementRepository.GroupRow(1L, null, "1000", "Assets"),
                new FinancialStatementRepository.GroupRow(2L, 1L, "1110", "Cash"),
                new FinancialStatementRepository.GroupRow(3L, 1L, "1120", "Bank"),
                new FinancialStatementRepository.GroupRow(4L, 1L, "1130", "Accounts Receivable")));
        when(accountingRepository.receivablesAsOf(ORG, AS_OF)).thenReturn(List.of(
                row(11L, new BigDecimal("1000.00"), BigDecimal.ZERO, AS_OF),
                row(12L, new BigDecimal("500.00"), BigDecimal.ZERO, AS_OF.minusDays(45))));
        when(accountingRepository.payablesAsOf(ORG, AS_OF)).thenReturn(List.of(
                row(21L, new BigDecimal("800.00"), BigDecimal.ZERO, AS_OF)));
    }

    private static SubLedgerRow row(Long id, BigDecimal debit, BigDecimal credit, LocalDate dueDate) {
        return new SubLedgerRow(id, ORG, 9L, "SALE_INVOICE", 1L, debit, credit,
                debit.subtract(credit), dueDate);
    }

    @Test
    void sumsNaturalBalancesOfAccountsUnderCashAndBankGroups() {
        when(financialStatementRepository.accountBalances(eq(ORG), any(), any())).thenReturn(List.of(
                new FinancialStatementRepository.AccountBalanceRow(101L, "1010", "Cash in Hand",
                        2L, "ASSET", new BigDecimal("1500000.00"), new BigDecimal("100000.00")),
                new FinancialStatementRepository.AccountBalanceRow(102L, "1020", "Bank Account",
                        3L, "ASSET", new BigDecimal("1500000.00"), new BigDecimal("340000.00")),
                new FinancialStatementRepository.AccountBalanceRow(103L, "1030", "Accounts Receivable",
                        4L, "ASSET", new BigDecimal("1472750.00"), BigDecimal.ZERO)));

        AccountingSnapshot snapshot = service.accountingSnapshot(ORG, AS_OF);

        // Cash (1.5M - 0.1M) + Bank (1.5M - 0.34M); AR group excluded.
        assertEquals(new BigDecimal("2560000.00"), snapshot.cashAndBank());
        assertEquals(new BigDecimal("1500.00"), snapshot.receivables().total());
        // 2026-08-15 is 45 days past due → 31-60 bucket
        assertEquals(new BigDecimal("1000.00"), snapshot.receivables().current());
        assertEquals(new BigDecimal("500.00"), snapshot.receivables().days31To60());
        assertEquals(new BigDecimal("800.00"), snapshot.payables().current());
    }

    @Test
    void cashAndBankIsZeroWhenNoGroupsMatch() {
        when(financialStatementRepository.accountGroups(ORG)).thenReturn(List.of(
                new FinancialStatementRepository.GroupRow(1L, null, "1000", "Assets")));
        when(financialStatementRepository.accountBalances(eq(ORG), any(), any())).thenReturn(List.of(
                new FinancialStatementRepository.AccountBalanceRow(101L, "1010", "Cash in Hand",
                        2L, "ASSET", new BigDecimal("999.00"), BigDecimal.ZERO)));

        AccountingSnapshot snapshot = service.accountingSnapshot(ORG, AS_OF);

        assertEquals(new BigDecimal("0.00"), snapshot.cashAndBank());
    }
}
