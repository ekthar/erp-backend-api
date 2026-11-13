package com.none.erp.accounting.application.service;

import com.none.erp.accounting.application.dto.AccountingDto;
import com.none.erp.accounting.contract.AccountingReportsContract;
import com.none.erp.accounting.domain.repository.AccountingRepository;
import com.none.erp.accounting.domain.repository.FinancialStatementRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Default implementation of the cross-module accounting reports contract. Reads ONLY the
 * accounting-owned tables (via {@link AccountingRepository} sub-ledger ports and the
 * {@link FinancialStatementRepository} posted-ledger aggregation) so the reporting module
 * never touches accounting persistence directly.
 *
 * <p>Cash &amp; bank sums the natural (debit &minus; credit) posted balances of the accounts that
 * sit directly under the standard chart group codes 1110 (Cash) and 1120 (Bank) provisioned
 * by {@code ChartOfAccountsProvisioningContractImpl}. Aging reuses {@link SubLedgerCalculator}
 * so the dashboard shows exactly the same buckets as the accounting aging reports.
 */
@Service
public class AccountingReportsContractImpl implements AccountingReportsContract {

    /** Standard baseline group codes for cash and bank (see the V525 provisioning spec). */
    private static final Set<String> CASH_AND_BANK_GROUP_CODES = Set.of("1110", "1120");

    private final AccountingRepository accountingRepository;
    private final FinancialStatementRepository financialStatementRepository;

    public AccountingReportsContractImpl(AccountingRepository accountingRepository,
                                         FinancialStatementRepository financialStatementRepository) {
        this.accountingRepository = accountingRepository;
        this.financialStatementRepository = financialStatementRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public AccountingSnapshot accountingSnapshot(Long organizationId, LocalDate asOf) {
        LocalDate effectiveAsOf = asOf == null ? LocalDate.now() : asOf;
        AccountingDto.AgingReportResponse receivables = SubLedgerCalculator.aging(
                effectiveAsOf, accountingRepository.receivablesAsOf(organizationId, effectiveAsOf));
        AccountingDto.AgingReportResponse payables = SubLedgerCalculator.aging(
                effectiveAsOf, accountingRepository.payablesAsOf(organizationId, effectiveAsOf));
        return new AccountingSnapshot(cashAndBank(organizationId),
                snapshot(receivables.totals()), snapshot(payables.totals()));
    }

    private AgingSnapshot snapshot(AccountingDto.AgingBucketResponse totals) {
        return new AgingSnapshot(totals.total(), totals.current(), totals.days1To30(),
                totals.days31To60(), totals.days61To90(), totals.days90Plus());
    }

    private BigDecimal cashAndBank(Long organizationId) {
        Set<Long> cashGroupIds = financialStatementRepository.accountGroups(organizationId).stream()
                .filter(group -> CASH_AND_BANK_GROUP_CODES.contains(group.code()))
                .map(FinancialStatementRepository.GroupRow::id)
                .collect(Collectors.toSet());
        BigDecimal balance = BigDecimal.ZERO;
        for (FinancialStatementRepository.AccountBalanceRow row
                : financialStatementRepository.accountBalances(organizationId, null, null)) {
            if (row.accountGroupId() != null && cashGroupIds.contains(row.accountGroupId())) {
                balance = balance.add(nvl(row.totalDebit())).subtract(nvl(row.totalCredit()));
            }
        }
        return balance.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal nvl(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
