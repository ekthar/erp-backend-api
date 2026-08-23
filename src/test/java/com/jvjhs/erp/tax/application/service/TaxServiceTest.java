package com.jvjhs.erp.tax.application.service;

import com.jvjhs.erp.tax.application.dto.TaxDto;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TaxServiceTest {

    private final TaxService service = new TaxService();

    @Test
    void calculatesIntraStateCgstSgstAndCess() {
        TaxDto.CalculateResponse response = service.calculate(new TaxDto.CalculateRequest(
                "29",
                "29",
                false,
                List.of(new TaxDto.Line(
                        1L,
                        "1001",
                        "GST18",
                        new BigDecimal("100.00"),
                        new BigDecimal("18.00"),
                        new BigDecimal("1.00")))));

        assertThat(response.cgst()).isEqualByComparingTo("9.00");
        assertThat(response.sgst()).isEqualByComparingTo("9.00");
        assertThat(response.igst()).isEqualByComparingTo("0.00");
        assertThat(response.cess()).isEqualByComparingTo("1.00");
        assertThat(response.totalTax()).isEqualByComparingTo("19.00");
    }

    @Test
    void calculatesInterStateTaxInclusiveBase() {
        TaxDto.CalculateResponse response = service.calculate(new TaxDto.CalculateRequest(
                "29",
                "07",
                true,
                List.of(new TaxDto.Line(
                        2L,
                        "2001",
                        "GST18",
                        new BigDecimal("118.00"),
                        new BigDecimal("18.00"),
                        BigDecimal.ZERO))));

        assertThat(response.taxableAmount()).isEqualByComparingTo("100.00");
        assertThat(response.igst()).isEqualByComparingTo("18.00");
        assertThat(response.totalTax()).isEqualByComparingTo("18.00");
    }

    @Test
    void calculatesEachLineAndAggregatesRoundedTotals() {
        TaxDto.CalculateResponse response = service.calculate(new TaxDto.CalculateRequest(
                "29",
                "07",
                false,
                List.of(
                        new TaxDto.Line(1L, "1001", "GST5", new BigDecimal("10.01"), new BigDecimal("5.00"), null),
                        new TaxDto.Line(2L, "1002", "GST12", new BigDecimal("20.02"), new BigDecimal("12.00"), null))));

        assertThat(response.lines()).hasSize(2);
        assertThat(response.taxableAmount()).isEqualByComparingTo("30.03");
        assertThat(response.igst()).isEqualByComparingTo("2.90");
        assertThat(response.totalTax()).isEqualByComparingTo("2.90");
    }

    @Test
    void extractsTaxInclusiveAmountWithCess() {
        TaxDto.CalculateResponse response = service.calculate(new TaxDto.CalculateRequest(
                "29",
                "07",
                true,
                List.of(new TaxDto.Line(
                        3L,
                        "3001",
                        "GST18CESS",
                        new BigDecimal("119.00"),
                        new BigDecimal("18.00"),
                        new BigDecimal("1.00")))));

        assertThat(response.taxableAmount()).isEqualByComparingTo("100.00");
        assertThat(response.igst()).isEqualByComparingTo("18.00");
        assertThat(response.cess()).isEqualByComparingTo("1.00");
        assertThat(response.totalTax()).isEqualByComparingTo("19.00");
    }

    @Test
    void rejectsBlankStateCodes() {
        assertThatThrownBy(() -> service.calculate(new TaxDto.CalculateRequest(
                " ",
                "29",
                false,
                List.of())))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("states are required");
    }
}
