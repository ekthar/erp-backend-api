package com.none.erp.accounting.voucher.application.service;

import com.none.erp.accounting.voucher.domain.model.VoucherType;
import org.springframework.stereotype.Component;

/**
 * Pure voucher-number formatter: {@code <PREFIX>-<YEAR>/<5-digit counter>}, e.g.
 * {@code CP-2026/00042}. The counter is the per-(organization, voucher type) value
 * allocated from {@code voucher_sequences}; this class only owns the formatting and
 * is trivially unit-testable.
 */
@Component
public class VoucherNumberGenerator {

    public String generate(VoucherType type, int year, long counter) {
        if (counter < 1) {
            throw new IllegalArgumentException("Voucher counter must be positive: " + counter);
        }
        return "%s-%d/%05d".formatted(type.prefix(), year, counter);
    }
}
