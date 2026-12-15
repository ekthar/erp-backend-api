package com.none.erp.tax.application.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class GstCalculatorTest {

    private final GstCalculator calculator = new GstCalculator();

    @Test
    void calculatesIntraStateCgstSgstAndCess() {
        GstCalculator.LineTax line = calculator.calculateLine(
                new BigDecimal("100.00"), new BigDecimal("18.00"), new BigDecimal("1.00"), true, false);

        assertThat(line.taxableAmount()).isEqualByComparingTo("100.00");
        assertThat(line.cgst()).isEqualByComparingTo("9.00");
        assertThat(line.sgst()).isEqualByComparingTo("9.00");
        assertThat(line.igst()).isEqualByComparingTo("0.00");
        assertThat(line.cess()).isEqualByComparingTo("1.00");
        assertThat(line.cgstRate()).isEqualByComparingTo("9.0000");
        assertThat(line.sgstRate()).isEqualByComparingTo("9.0000");
        assertThat(line.igstRate()).isEqualByComparingTo("0.00");
        assertThat(line.totalTax()).isEqualByComparingTo("19.00");
    }

    @Test
    void calculatesInterStateIgstOnTaxInclusiveBase() {
        GstCalculator.LineTax line = calculator.calculateLine(
                new BigDecimal("118.00"), new BigDecimal("18.00"), BigDecimal.ZERO, false, true);

        assertThat(line.taxableAmount()).isEqualByComparingTo("100.00");
        assertThat(line.cgst()).isEqualByComparingTo("0.00");
        assertThat(line.sgst()).isEqualByComparingTo("0.00");
        assertThat(line.igst()).isEqualByComparingTo("18.00");
        assertThat(line.igstRate()).isEqualByComparingTo("18.0000");
        assertThat(line.totalTax()).isEqualByComparingTo("18.00");
    }

    @Test
    void extractsTaxInclusiveAmountWithCess() {
        GstCalculator.LineTax line = calculator.calculateLine(
                new BigDecimal("119.00"), new BigDecimal("18.00"), new BigDecimal("1.00"), false, true);

        assertThat(line.taxableAmount()).isEqualByComparingTo("100.00");
        assertThat(line.igst()).isEqualByComparingTo("18.00");
        assertThat(line.cess()).isEqualByComparingTo("1.00");
        assertThat(line.totalTax()).isEqualByComparingTo("19.00");
    }

    @Test
    void treatsNullCessRateAsZero() {
        GstCalculator.LineTax line = calculator.calculateLine(
                new BigDecimal("10.01"), new BigDecimal("5.00"), null, false, false);

        assertThat(line.cess()).isEqualByComparingTo("0.00");
        assertThat(line.cessRate()).isEqualByComparingTo("0.00");
        assertThat(line.igst()).isEqualByComparingTo("0.50");
    }

    @Test
    void roundsInterStateIgstPerLineHalfUp() {
        GstCalculator.LineTax first = calculator.calculateLine(
                new BigDecimal("10.01"), new BigDecimal("5.00"), null, false, false);
        GstCalculator.LineTax second = calculator.calculateLine(
                new BigDecimal("20.02"), new BigDecimal("12.00"), null, false, false);

        // 10.01 * 5% = 0.5005 -> 0.50 ; 20.02 * 12% = 2.4024 -> 2.40 ; aggregate 2.90
        assertThat(first.igst()).isEqualByComparingTo("0.50");
        assertThat(second.igst()).isEqualByComparingTo("2.40");
        assertThat(first.igst().add(second.igst())).isEqualByComparingTo("2.90");
    }

    @Test
    void taxableAmountReturnsAmountWhenNotInclusive() {
        BigDecimal taxable = calculator.taxableAmount(
                new BigDecimal("55.55"), new BigDecimal("18.00"), new BigDecimal("1.00"), false);

        assertThat(taxable).isEqualByComparingTo("55.55");
    }

    @Test
    void taxableAmountExtractsWhenInclusive() {
        BigDecimal taxable = calculator.taxableAmount(
                new BigDecimal("118.00"), new BigDecimal("18.00"), BigDecimal.ZERO, true);

        assertThat(taxable).isEqualByComparingTo("100.00");
    }
}
