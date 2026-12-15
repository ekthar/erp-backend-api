package com.none.erp.sale.application.service;

import com.none.erp.sale.domain.exception.SaleExceptions;
import com.none.erp.sale.domain.model.Sale;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Registers a default, fail-closed {@link SaleTaxContextResolver}. Until a
 * repository-backed resolver is wired (FEAT-005), the server cannot source
 * authoritative tax rates, so recalculation fails closed rather than silently
 * trusting client tax values.
 *
 * <p>The bean is {@link ConditionalOnMissingBean}, so a real resolver can replace
 * it without any change to {@link SaleRecalculationService}.
 */
@Configuration
public class UnresolvedSaleTaxContextResolver {

    @Bean
    @ConditionalOnMissingBean(SaleTaxContextResolver.class)
    public SaleTaxContextResolver failClosedSaleTaxContextResolver() {
        return (Long organizationId, Sale sale) -> {
            throw new SaleExceptions.Conflict(
                    "Server-side tax rates are not configured for sale recalculation");
        };
    }
}
