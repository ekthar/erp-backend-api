package com.ruledbooks.erp.tax.application.service;

import com.ruledbooks.erp.tax.application.dto.TaxDto;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TaxServiceTest {
    private final TaxService service = new TaxService();

    @Test void calculatesIntraStateCgstSgstAndCess() {
        var response = service.calculate(new TaxDto.CalculateRequest("29", "29", false,
                List.of(new TaxDto.Line(1L, "1001", "GST18", new BigDecimal("100.00"), new BigDecimal("18.00"), new BigDecimal("1.00")))));
        assertThat(response.cgst()).isEqualByComparingTo("9.00");
        assertThat(response.sgst()).isEqualByComparingTo("9.00");
        assertThat(response.igst()).isEqualByComparingTo("0.00");
        assertThat(response.cess()).isEqualByComparingTo("1.00");
        assertThat(response.totalTax()).isEqualByComparingTo("19.00");
    }

    @Test void calculatesInterStateTaxInclusiveBase() {
        var response = service.calculate(new TaxDto.CalculateRequest("29", "07", true,
                List.of(new TaxDto.Line(2L, "2001", "GST18", new BigDecimal("118.00"), new BigDecimal("18.00"), BigDecimal.ZERO))));
        assertThat(response.taxableAmount()).isEqualByComparingTo("100.00");
        assertThat(response.igst()).isEqualByComparingTo("18.00");
        assertThat(response.totalTax()).isEqualByComparingTo("18.00");
    }
}
