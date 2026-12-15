package com.none.erp.tax.application.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Standalone, stateless GST calculator holding the single source of truth for
 * India GST math (CGST/SGST/IGST/CESS) used across the platform. It has no
 * dependencies and no state, so it can be reused freely on the server.
 *
 * <p>Rounding rules mirror the historical {@code TaxService} exactly: money is
 * scaled to 2 decimals HALF_UP, intra-state tax splits over 200 while inter-state
 * and cess divide over 100 (both at an 8-decimal intermediate HALF_UP before being
 * scaled to money), and tax-inclusive amounts are extracted at scale 2 HALF_UP.
 */
@org.springframework.stereotype.Component
public final class GstCalculator {

    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");
    private static final BigDecimal TWO_HUNDRED = new BigDecimal("200");

    /**
     * Computes the taxable base and per-component tax for a single line.
     *
     * @param amount       the taxable base (tax-exclusive) or the gross tax-inclusive amount
     * @param gstRate      the total GST percentage (e.g. 18.00)
     * @param cessRate     the cess percentage (may be {@code null}, treated as zero)
     * @param intraState   {@code true} to split CGST/SGST, {@code false} for IGST
     * @param taxInclusive {@code true} when {@code amount} already contains GST + cess
     */
    public LineTax calculateLine(BigDecimal amount,
                                 BigDecimal gstRate,
                                 BigDecimal cessRate,
                                 boolean intraState,
                                 boolean taxInclusive) {
        BigDecimal normalizedGstRate = normalizeRate(gstRate);
        BigDecimal normalizedCessRate = normalizeRate(cessRate);
        BigDecimal taxable = taxableAmount(amount, normalizedGstRate, normalizedCessRate, taxInclusive);

        BigDecimal cgst = intraState ? halfTax(taxable, normalizedGstRate) : zero();
        BigDecimal sgst = intraState ? cgst : zero();
        BigDecimal igst = intraState ? zero() : fullTax(taxable, normalizedGstRate);
        BigDecimal cess = cess(taxable, normalizedCessRate);
        BigDecimal halfRate = halfRate(normalizedGstRate);

        return new LineTax(
                money(taxable),
                intraState ? halfRate : zero(),
                cgst,
                intraState ? halfRate : zero(),
                sgst,
                intraState ? zero() : normalizedGstRate,
                igst,
                normalizedCessRate,
                cess);
    }

    /**
     * Resolves the taxable base, extracting GST + cess when the amount is tax-inclusive.
     */
    public BigDecimal taxableAmount(BigDecimal amount,
                                    BigDecimal gstRate,
                                    BigDecimal cessRate,
                                    boolean taxInclusive) {
        if (!taxInclusive) {
            return amount;
        }
        BigDecimal gstFraction = fraction(normalizeRate(gstRate));
        BigDecimal cessFraction = fraction(normalizeRate(cessRate));
        return amount.divide(BigDecimal.ONE.add(gstFraction).add(cessFraction), 2, RoundingMode.HALF_UP);
    }

    private BigDecimal halfTax(BigDecimal taxable, BigDecimal gstRate) {
        return money(taxable.multiply(gstRate).divide(TWO_HUNDRED, 8, RoundingMode.HALF_UP));
    }

    private BigDecimal fullTax(BigDecimal taxable, BigDecimal gstRate) {
        return money(taxable.multiply(gstRate).divide(ONE_HUNDRED, 8, RoundingMode.HALF_UP));
    }

    private BigDecimal cess(BigDecimal taxable, BigDecimal cessRate) {
        return money(taxable.multiply(cessRate).divide(ONE_HUNDRED, 8, RoundingMode.HALF_UP));
    }

    private BigDecimal halfRate(BigDecimal gstRate) {
        return gstRate.divide(BigDecimal.valueOf(2), 4, RoundingMode.HALF_UP);
    }

    private BigDecimal fraction(BigDecimal rate) {
        return rate.divide(ONE_HUNDRED, 8, RoundingMode.HALF_UP);
    }

    private BigDecimal normalizeRate(BigDecimal rate) {
        return rate == null ? zero() : rate.setScale(4, RoundingMode.UNNECESSARY);
    }

    private BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal zero() {
        return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Immutable result of a single-line GST calculation.
     */
    public record LineTax(
            BigDecimal taxableAmount,
            BigDecimal cgstRate,
            BigDecimal cgst,
            BigDecimal sgstRate,
            BigDecimal sgst,
            BigDecimal igstRate,
            BigDecimal igst,
            BigDecimal cessRate,
            BigDecimal cess) {

        /** Total tax across all components for this line. */
        public BigDecimal totalTax() {
            return cgst.add(sgst).add(igst).add(cess).setScale(2, RoundingMode.HALF_UP);
        }
    }
}
