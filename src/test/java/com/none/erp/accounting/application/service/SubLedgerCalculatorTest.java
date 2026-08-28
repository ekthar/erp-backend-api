package com.none.erp.accounting.application.service;

import com.none.erp.accounting.application.dto.AccountingDto;
import com.none.erp.accounting.domain.model.SubLedgerRow;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SubLedgerCalculatorTest {

    private SubLedgerRow row(Long party, String debit, String credit, String balance, LocalDate due) {
        return new SubLedgerRow(1L, 42L, party, "SALE_INVOICE", 1L,
                new BigDecimal(debit), new BigDecimal(credit), new BigDecimal(balance), due);
    }

    @Test
    void runningBalanceIsDebitMinusCredit() {
        var rows = List.of(
                row(1L, "100.00", "0.00", "100.00", null),
                row(1L, "0.00", "30.00", "70.00", null));
        assertThat(SubLedgerCalculator.runningBalance(rows)).isEqualByComparingTo("70.00");
    }

    @Test
    void partyBalanceCountsOpenItems() {
        var rows = List.of(
                row(1L, "100.00", "0.00", "100.00", null),
                row(1L, "50.00", "0.00", "0.00", null));
        AccountingDto.PartyBalanceResponse balance = SubLedgerCalculator.partyBalance(1L, rows);
        assertThat(balance.balance()).isEqualByComparingTo("150.00");
        assertThat(balance.openItems()).isEqualTo(1);
    }

    @Test
    void agingBucketBoundaries() {
        LocalDate asOf = LocalDate.of(2026, 1, 31);
        // 0 days past due -> CURRENT (index 0)
        assertThat(SubLedgerCalculator.bucketIndex(asOf, asOf)).isEqualTo(0);
        // future due date -> CURRENT
        assertThat(SubLedgerCalculator.bucketIndex(asOf, asOf.plusDays(5))).isEqualTo(0);
        // 30 days past due -> 1-30 (index 1)
        assertThat(SubLedgerCalculator.bucketIndex(asOf, asOf.minusDays(30))).isEqualTo(1);
        // 31 -> 31-60 (index 2)
        assertThat(SubLedgerCalculator.bucketIndex(asOf, asOf.minusDays(31))).isEqualTo(2);
        // 60 -> 31-60 (index 2)
        assertThat(SubLedgerCalculator.bucketIndex(asOf, asOf.minusDays(60))).isEqualTo(2);
        // 61 -> 61-90 (index 3)
        assertThat(SubLedgerCalculator.bucketIndex(asOf, asOf.minusDays(61))).isEqualTo(3);
        // 90 -> 61-90 (index 3)
        assertThat(SubLedgerCalculator.bucketIndex(asOf, asOf.minusDays(90))).isEqualTo(3);
        // 91 -> 90+ (index 4)
        assertThat(SubLedgerCalculator.bucketIndex(asOf, asOf.minusDays(91))).isEqualTo(4);
        // no due date -> CURRENT
        assertThat(SubLedgerCalculator.bucketIndex(asOf, null)).isEqualTo(0);
    }

    @Test
    void agingReportGroupsBalancesByPartyAndBucketAndIgnoresSettledRows() {
        LocalDate asOf = LocalDate.of(2026, 1, 31);
        var rows = List.of(
                row(1L, "100.00", "0.00", "100.00", asOf),                // party 1 CURRENT
                row(1L, "40.00", "0.00", "40.00", asOf.minusDays(45)),    // party 1 31-60
                row(2L, "200.00", "0.00", "200.00", asOf.minusDays(120)), // party 2 90+
                row(2L, "10.00", "10.00", "0.00", asOf.minusDays(5)));    // settled, ignored

        AccountingDto.AgingReportResponse report = SubLedgerCalculator.aging(asOf, rows);
        assertThat(report.parties()).hasSize(2);
        assertThat(report.totals().total()).isEqualByComparingTo("340.00");

        AccountingDto.AgingBucketResponse party1 = report.parties().stream()
                .filter(p -> p.partyId().equals(1L)).findFirst().orElseThrow();
        assertThat(party1.current()).isEqualByComparingTo("100.00");
        assertThat(party1.days31To60()).isEqualByComparingTo("40.00");

        AccountingDto.AgingBucketResponse party2 = report.parties().stream()
                .filter(p -> p.partyId().equals(2L)).findFirst().orElseThrow();
        assertThat(party2.days90Plus()).isEqualByComparingTo("200.00");
    }
}
