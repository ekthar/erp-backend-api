package com.none.erp.sale.application.service;

import com.none.erp.sale.domain.model.Sale;

/**
 * Resolves the authoritative, server-side tax context for a sale so tax is never
 * trusted from client input. Implementations source the registration state, the
 * place-of-supply state, and per-line GST/cess rates from the tax configuration
 * repositories (see {@code TaxRegistrationRepository}, {@code TaxCategoryRepository},
 * {@code TaxRateRepository}).
 *
 * <p>This is a seam so the concrete repository-backed resolver can be wired in a
 * later feature without changing {@link SaleCalculator} or {@link SaleRecalculationService}.
 * Implementations must fail closed (throw) when a rate/state cannot be resolved.
 */
@FunctionalInterface
public interface SaleTaxContextResolver {

    /**
     * Resolves the sale-level states, inclusivity flag, and per-line GST/cess rates
     * for the given sale, org-scoped.
     *
     * @param organizationId the tenant that owns the sale
     * @param sale           the sale whose lines require rates
     * @return a fully-resolved {@link SaleCalculator.Input} with authoritative rates
     */
    SaleCalculator.Input resolve(Long organizationId, Sale sale);
}
