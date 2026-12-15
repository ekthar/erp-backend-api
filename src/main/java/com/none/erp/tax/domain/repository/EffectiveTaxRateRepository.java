package com.none.erp.tax.domain.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

/**
 * Resolves the authoritative, server-side GST/cess rate for a product as of a
 * business date. Rates are sourced from {@code tax_rates} (per-component rows with
 * {@code valid_from}/{@code valid_to}) via the product's {@code tax_category_id}
 * linkage, so the server never trusts client-supplied tax amounts.
 */
public interface EffectiveTaxRateRepository {

    /**
     * Resolves the effective GST and cess rate for a product's tax category as of
     * the given date, org-scoped.
     *
     * @param organizationId the tenant that owns the product/tax configuration
     * @param productId      the product whose tax category supplies the rate
     * @param asOf           the business date to evaluate {@code valid_from}/{@code valid_to} against
     * @return the effective rate when the product is linked to a category with valid
     *         rate rows, otherwise {@link Optional#empty()}
     */
    Optional<EffectiveGstRate> findEffectiveRate(Long organizationId, Long productId, LocalDate asOf);

    /**
     * The effective per-line GST rate (total of the state/central components) and cess
     * rate for a product as of a business date.
     */
    record EffectiveGstRate(BigDecimal gstRate, BigDecimal cessRate) {
    }
}
