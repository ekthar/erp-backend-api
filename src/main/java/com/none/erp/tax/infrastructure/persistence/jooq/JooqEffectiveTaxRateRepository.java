package com.none.erp.tax.infrastructure.persistence.jooq;

import com.none.erp.shared.infrastructure.persistence.JooqConditions;
import com.none.erp.tax.domain.repository.EffectiveTaxRateRepository;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

/**
 * jOOQ implementation that derives the effective per-line GST/cess rate for a product
 * as of a business date. It joins {@code products -> tax_categories -> tax_rates} and
 * evaluates each component's {@code valid_from}/{@code valid_to} window, summing the
 * central + state components into a single GST rate that {@code GstCalculator} splits.
 * Everything is organization-scoped through the product and its tax category.
 */
@Repository
public class JooqEffectiveTaxRateRepository implements EffectiveTaxRateRepository {

    private final DSLContext dsl;

    public JooqEffectiveTaxRateRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<EffectiveGstRate> findEffectiveRate(Long organizationId, Long productId, LocalDate asOf) {
        Long categoryId = resolveCategoryId(organizationId, productId);
        if (categoryId == null) {
            return Optional.empty();
        }
        Map<String, BigDecimal> ratesByComponent = effectiveRatesByComponent(categoryId, asOf);
        if (ratesByComponent.isEmpty()) {
            return Optional.empty();
        }

        BigDecimal cgst = componentRate(ratesByComponent, "CGST");
        BigDecimal sgst = componentRate(ratesByComponent, "SGST");
        BigDecimal igst = componentRate(ratesByComponent, "IGST");
        BigDecimal cess = componentRate(ratesByComponent, "CESS");

        BigDecimal gstRate = cgst.add(sgst);
        if (gstRate.signum() == 0) {
            gstRate = igst;
        }
        if (gstRate.signum() == 0 && cess.signum() == 0) {
            return Optional.empty();
        }
        return Optional.of(new EffectiveGstRate(gstRate, cess));
    }

    private Long resolveCategoryId(Long organizationId, Long productId) {
        return dsl.select(field("tax_category_id", Long.class))
                .from(table("products"))
                .where(field("id", Long.class).eq(productId))
                .and(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .fetchOptional(field("tax_category_id", Long.class))
                .orElse(null);
    }

    private Map<String, BigDecimal> effectiveRatesByComponent(Long categoryId, LocalDate asOf) {
        return dsl.select(field("tax_rates.component", String.class), field("tax_rates.rate", BigDecimal.class))
                .from(table("tax_rates"))
                .where(field("tax_rates.tax_category_id", Long.class).eq(categoryId))
                .and(field("tax_rates.valid_from", LocalDate.class).le(asOf))
                .and(field("tax_rates.valid_to", LocalDate.class).isNull()
                        .or(field("tax_rates.valid_to", LocalDate.class).ge(asOf)))
                .fetch()
                .stream()
                .filter(row -> row.value1() != null && row.value2() != null)
                .collect(Collectors.toMap(
                        row -> row.value1().toUpperCase(),
                        row -> row.value2(),
                        BigDecimal::add));
    }

    private BigDecimal componentRate(Map<String, BigDecimal> ratesByComponent, String component) {
        return ratesByComponent.getOrDefault(component, BigDecimal.ZERO);
    }
}
