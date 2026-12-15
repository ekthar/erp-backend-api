package com.none.erp.accounting.application.service;

import com.none.erp.accounting.application.dto.AccountingDto;
import com.none.erp.accounting.domain.model.SubLedgerRow;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure, side-effect-free calculations over AR/AP sub-ledger rows: running balances and
 * standard aging buckets. Kept separate from persistence so it is trivially unit-testable
 * and reusable by both the receivables and payables read paths.
 *
 * <p>Aging buckets are computed from a row's outstanding {@code balance} against its
 * {@code due_date}, using days-past-due = {@code asOf - dueDate}:</p>
 * <ul>
 *   <li>CURRENT: not yet due (days past due &lt;= 0) or no due date</li>
 *   <li>1-30, 31-60, 61-90: standard 30-day tranches past due</li>
 *   <li>90+: more than 90 days past due</li>
 * </ul>
 */
public final class SubLedgerCalculator {

    private SubLedgerCalculator() { }

    /** Running balance = sum(debit) - sum(credit) over the supplied rows, scaled to 2dp. */
    public static BigDecimal runningBalance(List<SubLedgerRow> rows) {
        BigDecimal debit = BigDecimal.ZERO;
        BigDecimal credit = BigDecimal.ZERO;
        for (SubLedgerRow row : rows) {
            debit = debit.add(money(row.debit()));
            credit = credit.add(money(row.credit()));
        }
        return money(debit.subtract(credit));
    }

    /** Builds a per-party balance response from that party's rows. */
    public static AccountingDto.PartyBalanceResponse partyBalance(Long partyId, List<SubLedgerRow> rows) {
        BigDecimal debit = BigDecimal.ZERO;
        BigDecimal credit = BigDecimal.ZERO;
        int openItems = 0;
        for (SubLedgerRow row : rows) {
            debit = debit.add(money(row.debit()));
            credit = credit.add(money(row.credit()));
            if (money(row.balance()).signum() != 0) {
                openItems++;
            }
        }
        return new AccountingDto.PartyBalanceResponse(partyId, money(debit), money(credit),
                money(debit.subtract(credit)), openItems);
    }

    /**
     * Assigns each row's outstanding balance into an aging bucket relative to {@code asOf},
     * grouping by party. Returns a per-party report plus grand totals.
     */
    public static AccountingDto.AgingReportResponse aging(LocalDate asOf, List<SubLedgerRow> rows) {
        Map<Long, BigDecimal[]> byParty = new LinkedHashMap<>();
        for (SubLedgerRow row : rows) {
            BigDecimal balance = money(row.balance());
            if (balance.signum() == 0) {
                continue;
            }
            BigDecimal[] buckets = byParty.computeIfAbsent(row.partyId(), k -> zeroBuckets());
            int index = bucketIndex(asOf, row.dueDate());
            buckets[index] = buckets[index].add(balance);
        }

        List<AccountingDto.AgingBucketResponse> parties = new ArrayList<>();
        BigDecimal[] totals = zeroBuckets();
        for (Map.Entry<Long, BigDecimal[]> entry : byParty.entrySet()) {
            BigDecimal[] b = entry.getValue();
            for (int i = 0; i < b.length; i++) {
                totals[i] = totals[i].add(b[i]);
            }
            parties.add(bucketResponse(entry.getKey(), b));
        }
        return new AccountingDto.AgingReportResponse(asOf, parties, bucketResponse(null, totals));
    }

    /**
     * Returns the bucket index for a due date relative to {@code asOf}.
     * 0=CURRENT, 1=1-30, 2=31-60, 3=61-90, 4=90+.
     */
    static int bucketIndex(LocalDate asOf, LocalDate dueDate) {
        if (dueDate == null) {
            return 0;
        }
        long daysPastDue = ChronoUnit.DAYS.between(dueDate, asOf);
        if (daysPastDue <= 0) {
            return 0;
        }
        if (daysPastDue <= 30) {
            return 1;
        }
        if (daysPastDue <= 60) {
            return 2;
        }
        if (daysPastDue <= 90) {
            return 3;
        }
        return 4;
    }

    private static AccountingDto.AgingBucketResponse bucketResponse(Long partyId, BigDecimal[] b) {
        BigDecimal total = b[0].add(b[1]).add(b[2]).add(b[3]).add(b[4]);
        return new AccountingDto.AgingBucketResponse(partyId, money(b[0]), money(b[1]), money(b[2]),
                money(b[3]), money(b[4]), money(total));
    }

    private static BigDecimal[] zeroBuckets() {
        return new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO};
    }

    private static BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }
}
