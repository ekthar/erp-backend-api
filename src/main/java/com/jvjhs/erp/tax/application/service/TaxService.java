package com.jvjhs.erp.tax.application.service;

import com.jvjhs.erp.tax.application.dto.TaxDto;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

@Service
public class TaxService {

    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");
    private static final BigDecimal TWO_HUNDRED = new BigDecimal("200");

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
            BigDecimal gstRate = line.gstRate().setScale(4, RoundingMode.UNNECESSARY);
            BigDecimal cessRate = line.cessRate() == null
                    ? zero()
                    : line.cessRate().setScale(4, RoundingMode.UNNECESSARY);
            BigDecimal lineTaxableAmount = taxableAmount(line, request.taxInclusive(), gstRate, cessRate);

            BigDecimal lineCgst = intraState
                    ? money(lineTaxableAmount.multiply(gstRate)
                    .divide(TWO_HUNDRED, 8, RoundingMode.HALF_UP))
                    : zero();
            BigDecimal lineSgst = intraState ? lineCgst : zero();
            BigDecimal lineIgst = intraState
                    ? zero()
                    : money(lineTaxableAmount.multiply(gstRate)
                    .divide(ONE_HUNDRED, 8, RoundingMode.HALF_UP));
            BigDecimal lineCess = money(lineTaxableAmount.multiply(cessRate)
                    .divide(ONE_HUNDRED, 8, RoundingMode.HALF_UP));
            BigDecimal halfRate = gstRate.divide(BigDecimal.valueOf(2), 4, RoundingMode.HALF_UP);

            lineResults.add(new TaxDto.LineResult(
                    line.productId(),
                    line.hsnSac(),
                    line.categoryCode(),
                    money(lineTaxableAmount),
                    intraState ? halfRate : zero(),
                    lineCgst,
                    intraState ? halfRate : zero(),
                    lineSgst,
                    intraState ? zero() : gstRate,
                    lineIgst,
                    cessRate,
                    lineCess));

            taxableAmount = taxableAmount.add(lineTaxableAmount);
            cgst = cgst.add(lineCgst);
            sgst = sgst.add(lineSgst);
            igst = igst.add(lineIgst);
            cess = cess.add(lineCess);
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

    private BigDecimal taxableAmount(
            TaxDto.Line line,
            boolean taxInclusive,
            BigDecimal gstRate,
            BigDecimal cessRate) {
        if (!taxInclusive) {
            return line.taxableAmount();
        }
        BigDecimal gstFraction = gstRate.divide(ONE_HUNDRED, 8, RoundingMode.HALF_UP);
        BigDecimal cessFraction = cessRate.divide(ONE_HUNDRED, 8, RoundingMode.HALF_UP);
        return line.taxableAmount()
                .divide(BigDecimal.ONE.add(gstFraction).add(cessFraction), 2, RoundingMode.HALF_UP);
    }

    private BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal zero() {
        return BigDecimal.ZERO.setScale(2);
    }
}
