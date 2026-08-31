package com.none.erp.accounting.domain.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface TrialBalanceRepository {

    List<TrialBalanceRow> trialBalance(Long organizationId, LocalDate from, LocalDate to);

    /** Aggregated posted debit/credit per account for the trial balance. */
    record TrialBalanceRow(Long accountId, String code, String name,
                           BigDecimal totalDebit, BigDecimal totalCredit) { }
}
