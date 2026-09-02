package com.none.erp.sale.application.service;

import com.none.erp.sale.domain.exception.SaleExceptions;
import com.none.erp.sale.domain.model.SaleTax;
import com.none.erp.tax.application.service.GstCalculator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SaleCalculatorTest {

    private final SaleCalculator calculator = new SaleCalculator(new GstCalculator());

    @Test
    void computesAuthoritativeIntraStateLineAmountsAndTotals() {
        SaleCalculator.Input input = new SaleCalculator.Input(
                "29", "29", false,
                List.of(new SaleCalculator.LineInput(
                        1, new BigDecimal("2"), new BigDecimal("50.00"),
                        new BigDecimal("0.00"), new BigDecimal("60.00"),
                        new BigDecimal("18.00"), new BigDecimal("1.00"))));

        SaleCalculator.Result result = calculator.calculate(input);
        SaleCalculator.LineResult line = result.lines().get(0);

        assertThat(line.grossAmount()).isEqualByComparingTo("100.00");
        assertThat(line.taxableAmount()).isEqualByComparingTo("100.00");
        assertThat(line.taxAmount()).isEqualByComparingTo("19.00"); // 9 + 9 + 1
        assertThat(line.netAmount()).isEqualByComparingTo("119.00");
        assertThat(line.marginAmount()).isEqualByComparingTo("59.00"); // 119 - 60

        assertThat(result.totals().subtotal()).isEqualByComparingTo("100.00");
        assertThat(result.totals().discount()).isEqualByComparingTo("0.00");
        assertThat(result.totals().tax()).isEqualByComparingTo("19.00");
        assertThat(result.totals().grandTotal()).isEqualByComparingTo("119.00");
    }

    @Test
    void derivesTaxableFromGrossMinusDiscount() {
        SaleCalculator.Input input = new SaleCalculator.Input(
                "29", "07", false,
                List.of(new SaleCalculator.LineInput(
                        1, new BigDecimal("1"), new BigDecimal("100.00"),
                        new BigDecimal("20.00"), new BigDecimal("0.00"),
                        new BigDecimal("18.00"), null)));

        SaleCalculator.LineResult line = calculator.calculate(input).lines().get(0);

        assertThat(line.grossAmount()).isEqualByComparingTo("100.00");
        assertThat(line.taxableAmount()).isEqualByComparingTo("80.00");
        assertThat(line.taxAmount()).isEqualByComparingTo("14.40"); // inter-state IGST 18% of 80
        assertThat(line.netAmount()).isEqualByComparingTo("94.40");
    }

    @Test
    void buildsPerComponentTaxSnapshotsIntraState() {
        SaleCalculator.Input input = new SaleCalculator.Input(
                "29", "29", false,
                List.of(new SaleCalculator.LineInput(
                        1, new BigDecimal("1"), new BigDecimal("100.00"),
                        new BigDecimal("0.00"), new BigDecimal("0.00"),
                        new BigDecimal("18.00"), new BigDecimal("1.00"))));

        List<SaleTax> taxes = calculator.calculate(input).taxes();

        assertThat(taxes).extracting(SaleTax::taxComponent)
                .containsExactly("CGST", "SGST", "CESS");
        assertThat(taxes).filteredOn(t -> t.taxComponent().equals("CGST"))
                .singleElement()
                .satisfies(t -> {
                    assertThat(t.taxAmount()).isEqualByComparingTo("9.00");
                    assertThat(t.taxableAmount()).isEqualByComparingTo("100.00");
                });
        assertThat(taxes).noneMatch(t -> t.taxComponent().equals("IGST"));
    }

    @Test
    void buildsInterStateIgstSnapshotOnly() {
        SaleCalculator.Input input = new SaleCalculator.Input(
                "29", "07", false,
                List.of(new SaleCalculator.LineInput(
                        1, new BigDecimal("1"), new BigDecimal("100.00"),
                        new BigDecimal("0.00"), new BigDecimal("0.00"),
                        new BigDecimal("18.00"), null)));

        List<SaleTax> taxes = calculator.calculate(input).taxes();

        assertThat(taxes).hasSize(1);
        assertThat(taxes.get(0).taxComponent()).isEqualTo("IGST");
        assertThat(taxes.get(0).taxAmount()).isEqualByComparingTo("18.00");
    }

    @Test
    void aggregatesTotalsAndSnapshotsAcrossLines() {
        SaleCalculator.Input input = new SaleCalculator.Input(
                "29", "07", false,
                List.of(
                        new SaleCalculator.LineInput(1, new BigDecimal("1"), new BigDecimal("10.01"),
                                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("5.00"), null),
                        new SaleCalculator.LineInput(2, new BigDecimal("1"), new BigDecimal("20.02"),
                                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("12.00"), null)));

        SaleCalculator.Result result = calculator.calculate(input);

        assertThat(result.totals().subtotal()).isEqualByComparingTo("30.03");
        assertThat(result.totals().tax()).isEqualByComparingTo("2.90");
        // One snapshot per distinct rate combination, each with its own aggregated base,
        // so per-row rate * base = amount holds (5% of 10.01 and 12% of 20.02).
        assertThat(result.taxes()).hasSize(2);

        SaleTax igst5 = result.taxes().get(0);
        assertThat(igst5.taxComponent()).isEqualTo("IGST");
        assertThat(igst5.rate()).isEqualByComparingTo("5");
        assertThat(igst5.taxableAmount()).isEqualByComparingTo("10.01");
        assertThat(igst5.taxAmount()).isEqualByComparingTo("0.50");

        SaleTax igst12 = result.taxes().get(1);
        assertThat(igst12.taxComponent()).isEqualTo("IGST");
        assertThat(igst12.rate()).isEqualByComparingTo("12");
        assertThat(igst12.taxableAmount()).isEqualByComparingTo("20.02");
        assertThat(igst12.taxAmount()).isEqualByComparingTo("2.40");
    }

    @Test
    void rejectsDiscountExceedingGross() {
        SaleCalculator.Input input = new SaleCalculator.Input(
                "29", "29", false,
                List.of(new SaleCalculator.LineInput(
                        3, new BigDecimal("1"), new BigDecimal("10.00"),
                        new BigDecimal("11.00"), BigDecimal.ZERO,
                        new BigDecimal("18.00"), null)));

        assertThatThrownBy(() -> calculator.calculate(input))
                .isInstanceOf(SaleExceptions.InvalidLine.class)
                .hasMessageContaining("Discount cannot exceed gross amount for line 3");
    }

    @Test
    void failsClosedWhenGstRateUnresolved() {
        SaleCalculator.Input input = new SaleCalculator.Input(
                "29", "29", false,
                List.of(new SaleCalculator.LineInput(
                        4, new BigDecimal("1"), new BigDecimal("10.00"),
                        BigDecimal.ZERO, BigDecimal.ZERO, null, null)));

        assertThatThrownBy(() -> calculator.calculate(input))
                .isInstanceOf(SaleExceptions.InvalidLine.class)
                .hasMessageContaining("GST rate could not be resolved server-side for line 4");
    }

    @Test
    void rejectsMissingStates() {
        SaleCalculator.Input input = new SaleCalculator.Input(
                " ", "29", false,
                List.of(new SaleCalculator.LineInput(
                        1, new BigDecimal("1"), new BigDecimal("10.00"),
                        BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("18.00"), null)));

        assertThatThrownBy(() -> calculator.calculate(input))
                .isInstanceOf(SaleExceptions.Conflict.class)
                .hasMessageContaining("states are required");
    }
}
