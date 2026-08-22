package com.ruledbooks.erp.tax.application.service;

import com.ruledbooks.erp.tax.application.dto.TaxDto;
import com.ruledbooks.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.ruledbooks.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

@Service
public class TaxService {
    @Transactional(readOnly = true)
    public TaxDto.CalculateResponse calculate(TaxDto.CalculateRequest request) {
        if (request.registrationState().isBlank() || request.placeOfSupplyState().isBlank()) throw new IllegalArgumentException("Registration and place-of-supply states are required");
        List<TaxDto.LineResult> out = new ArrayList<>(); BigDecimal taxable = z(), cgst = z(), sgst = z(), igst = z(), cess = z();
        boolean intra = request.registrationState().trim().equalsIgnoreCase(request.placeOfSupplyState().trim());
        for (TaxDto.Line line : request.lines()) {
            BigDecimal rate = line.gstRate().setScale(4, RoundingMode.UNNECESSARY), cRate = line.cessRate() == null ? z() : line.cessRate().setScale(4, RoundingMode.UNNECESSARY);
            BigDecimal base = line.taxableAmount(); if (request.taxInclusive()) base = base.divide(BigDecimal.ONE.add(rate.divide(new BigDecimal("100"), 8, RoundingMode.HALF_UP)).add(cRate.divide(new BigDecimal("100"), 8, RoundingMode.HALF_UP)), 2, RoundingMode.HALF_UP);
            BigDecimal c = intra ? money(base.multiply(rate).divide(new BigDecimal("200"), 8, RoundingMode.HALF_UP)) : z(); BigDecimal s = intra ? c : z(); BigDecimal i = intra ? z() : money(base.multiply(rate).divide(new BigDecimal("100"), 8, RoundingMode.HALF_UP)); BigDecimal ce = money(base.multiply(cRate).divide(new BigDecimal("100"), 8, RoundingMode.HALF_UP));
            out.add(new TaxDto.LineResult(line.productId(), line.hsnSac(), line.categoryCode(), money(base), intra ? rate.divide(new BigDecimal("2"), 4, RoundingMode.HALF_UP) : z(), c, intra ? rate.divide(new BigDecimal("2"), 4, RoundingMode.HALF_UP) : z(), s, intra ? z() : rate, i, cRate, ce)); taxable = taxable.add(base); cgst = cgst.add(c); sgst = sgst.add(s); igst = igst.add(i); cess = cess.add(ce);
        }
        return new TaxDto.CalculateResponse(money(taxable), money(cgst), money(sgst), money(igst), money(cess), money(cgst.add(sgst).add(igst).add(cess)), out);
    }
    private BigDecimal money(BigDecimal v) { return v.setScale(2, RoundingMode.HALF_UP); }
    private BigDecimal z() { return BigDecimal.ZERO.setScale(2); }
}
