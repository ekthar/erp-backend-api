package com.none.erp.tax.application.service;

import com.none.erp.tax.application.dto.TaxDto;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

@Service
public class TaxService {

    private final GstCalculator gstCalculator = new GstCalculator();

    @Transactional(readOnly = true)
    public TaxDto.CalculateResponse calculate(TaxDto.CalculateRequest request) {
        validateStates(request);

        List<TaxDto.LineResult> lineResults = new ArrayList<>();
        BigDecimal taxableAmount = zero();
        BigDecimal cgst = zero();
        BigDecimal sgst = zero();
        BigDecimal igst = zero();
        BigDecimal cess = zero();
        boolean intraState = request.registrationState().trim()
                .equalsIgnoreCase(request.placeOfSupplyState().trim());

        for (TaxDto.Line line : request.lines()) {
            GstCalculator.LineTax lineTax = gstCalculator.calculateLine(
                    line.taxableAmount(),
                    line.gstRate(),
                    line.cessRate(),
                    intraState,
                    request.taxInclusive());

            lineResults.add(new TaxDto.LineResult(
                    line.productId(),
                    line.hsnSac(),
                    line.categoryCode(),
                    lineTax.taxableAmount(),
                    lineTax.cgstRate(),
                    lineTax.cgst(),
                    lineTax.sgstRate(),
                    lineTax.sgst(),
                    lineTax.igstRate(),
                    lineTax.igst(),
                    lineTax.cessRate(),
                    lineTax.cess()));

            taxableAmount = taxableAmount.add(lineTax.taxableAmount());
            cgst = cgst.add(lineTax.cgst());
            sgst = sgst.add(lineTax.sgst());
            igst = igst.add(lineTax.igst());
            cess = cess.add(lineTax.cess());
        }

        BigDecimal totalTax = cgst.add(sgst).add(igst).add(cess);
        return new TaxDto.CalculateResponse(
                money(taxableAmount),
                money(cgst),
                money(sgst),
                money(igst),
                money(cess),
                money(totalTax),
                lineResults);
    }

    private void validateStates(TaxDto.CalculateRequest request) {
        if (request.registrationState().isBlank() || request.placeOfSupplyState().isBlank()) {
            throw new IllegalArgumentException("Registration and place-of-supply states are required");
        }
    }

    private BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal zero() {
        return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }
}
