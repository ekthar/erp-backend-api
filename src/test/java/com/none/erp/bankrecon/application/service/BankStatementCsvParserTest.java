package com.none.erp.bankrecon.application.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class BankStatementCsvParserTest {

    private final BankStatementCsvParser parser = new BankStatementCsvParser();

    @Test
    void parsesHeaderLessRows() {
        List<BankStatementCsvParser.ParsedRow> rows = parser.parse("""
                2026-08-01,POS SETTLEMENT,TXN-1,1500.00
                2026-08-02,BANK CHARGES,CHG-9,-250.50
                """);

        assertThat(rows).hasSize(2);
        assertThat(rows.get(0).error()).isNull();
        assertThat(rows.get(0).valueDate()).isEqualTo(LocalDate.of(2026, 8, 1));
        assertThat(rows.get(0).description()).isEqualTo("POS SETTLEMENT");
        assertThat(rows.get(0).referenceNo()).isEqualTo("TXN-1");
        assertThat(rows.get(0).amount()).isEqualByComparingTo("1500.00");
        assertThat(rows.get(1).amount()).isEqualByComparingTo("-250.50");
    }

    @Test
    void skipsHeaderRow() {
        List<BankStatementCsvParser.ParsedRow> rows = parser.parse("""
                Date,Description,Reference,Amount
                2026-08-01,DEPOSIT,REF-1,100.00
                """);

        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).referenceNo()).isEqualTo("REF-1");
    }

    @Test
    void supportsFlexibleDateAndAmountFormats() {
        List<BankStatementCsvParser.ParsedRow> rows = parser.parse("""
                01/08/2026,NEFT CREDIT,NEFT-1,"1,23,456.78"
                02-08-2026,UPI DEBIT,,(500.00)
                03.08.2026,INTEREST,,₹75.25
                """);

        assertThat(rows).hasSize(3);
        assertThat(rows.get(0).valueDate()).isEqualTo(LocalDate.of(2026, 8, 1));
        assertThat(rows.get(0).amount()).isEqualByComparingTo("123456.78");
        assertThat(rows.get(1).amount()).isEqualByComparingTo("-500.00");
        assertThat(rows.get(2).amount()).isEqualByComparingTo("75.25");
    }

    @Test
    void quotedDescriptionMayContainCommas() {
        List<BankStatementCsvParser.ParsedRow> rows = parser.parse("""
                2026-08-01,"TRANSFER, SALARY AUG",SAL-8,50000.00
                """);

        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).description()).isEqualTo("TRANSFER, SALARY AUG");
    }

    @Test
    void reportedRowErrorsNeverAbortTheImport() {
        List<BankStatementCsvParser.ParsedRow> rows = parser.parse("""
                NOT-A-DATE,BAD DATE ROW,R-1,100.00
                2026-08-01,MISSING AMOUNT,R-2,
                2026-08-02,ZERO AMOUNT,R-3,0.00
                2026-08-03,GOOD ROW,R-4,-10.00
                """);

        assertThat(rows).hasSize(4);
        assertThat(rows.get(0).error()).contains("Date");
        assertThat(rows.get(1).error()).contains("Amount is required");
        assertThat(rows.get(2).error()).contains("must not be zero");
        assertThat(rows.get(3).error()).isNull();
        assertThat(rows.get(3).amount()).isEqualByComparingTo("-10.00");
    }

    @Test
    void blankLinesAndTooFewColumnsAreHandled() {
        List<BankStatementCsvParser.ParsedRow> rows = parser.parse("""
                2026-08-01,ONLY TWO,COLS
                """);

        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).error()).contains("Expected 4 columns");
        assertThat(rows.get(0).valueDate()).isNull();
    }
}
