package com.none.erp.tax.infrastructure.persistence.jooq;

import com.none.erp.tax.domain.model.TaxRate;
import com.none.erp.tax.domain.repository.TaxRateRepository;
import com.none.erp.shared.infrastructure.persistence.JooqConditions;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqTaxRateRepository implements TaxRateRepository {

    private final DSLContext dsl;

    public JooqTaxRateRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public TaxRate create(Long categoryId, String component, BigDecimal rate, LocalDate validFrom, LocalDate validTo) {
        Record record = dsl.insertInto(table("tax_rates"))
                .set(field("tax_category_id", Long.class), categoryId)
                .set(field("component", String.class), component)
                .set(field("rate", BigDecimal.class), rate.setScale(4, RoundingMode.HALF_UP))
                .set(field("valid_from", LocalDate.class), validFrom)
                .set(field("valid_to", LocalDate.class), validTo)
                .set(field("version", Long.class), 0L)
                .set(field("created_by", Long.class), CurrentUserContext.getCurrentUserId().orElse(null))
                .set(field("updated_by", Long.class), CurrentUserContext.getCurrentUserId().orElse(null))
                .returning(field("id", Long.class))
                .fetchOne();
        if (record == null) {
            throw new IllegalStateException("Tax rate was not created");
        }
        return findById(record.get(field("id", Long.class))).orElseThrow();
    }

    @Override
    public Optional<TaxRate> findById(Long id) {
        return dsl.select()
                .from(table("tax_rates"))
                .where(field("id", Long.class).eq(id))
                .fetchOptional(this::map);
    }

    @Override
    public List<TaxRate> findByCategoryId(Long organizationId, Long categoryId) {
        return dsl.select()
                .from(table("tax_rates"))
                .join(table("tax_categories"))
                .on(field("tax_rates.tax_category_id", Long.class)
                        .eq(field("tax_categories.id", Long.class)))
                .where(JooqConditions.organizationScope(field("tax_categories.organization_id", Long.class), organizationId))
                .and(field("tax_categories.id", Long.class).eq(categoryId))
                .orderBy(field("tax_rates.id", Long.class).desc())
                .fetch(this::mapJoined);
    }

    @Override
    public List<TaxRate> findAll(Long organizationId) {
        return dsl.select()
                .from(table("tax_rates"))
                .join(table("tax_categories"))
                .on(field("tax_rates.tax_category_id", Long.class)
                        .eq(field("tax_categories.id", Long.class)))
                .where(JooqConditions.organizationScope(field("tax_categories.organization_id", Long.class), organizationId))
                .orderBy(field("tax_rates.id", Long.class).desc())
                .fetch(this::mapJoined);
    }

    @Override
    public boolean overlaps(Long categoryId, String component, LocalDate validFrom, LocalDate validTo) {
        LocalDate exclusiveEnd = validTo == null ? LocalDate.MAX : validTo;
        return dsl.fetchExists(dsl.selectOne()
                .from(table("tax_rates"))
                .where(field("tax_category_id", Long.class).eq(categoryId))
                .and(field("component", String.class).eq(component))
                .and(field("valid_from", LocalDate.class).lt(exclusiveEnd))
                .and(field("valid_to", LocalDate.class).isNull()
                        .or(field("valid_to", LocalDate.class).gt(validFrom))));
    }

    private TaxRate map(Record record) {
        return new TaxRate(
                record.get(field("id", Long.class)),
                record.get(field("tax_category_id", Long.class)),
                record.get(field("component", String.class)),
                record.get(field("rate", BigDecimal.class)),
                record.get(field("valid_from", LocalDate.class)),
                record.get(field("valid_to", LocalDate.class)),
                record.get(field("version", Long.class)),
                record.get(field("created_by", Long.class)),
                record.get(field("updated_by", Long.class)));
    }

    private TaxRate mapJoined(Record record) {
        // NOTE: select-star join rows carry unqualified names; tax_rates is the FROM table so
        // plain lookups resolve to its columns. Qualified lookups throw (HTTP 500).
        return new TaxRate(
                record.get(field("id", Long.class)),
                record.get(field("tax_category_id", Long.class)),
                record.get(field("component", String.class)),
                record.get(field("rate", BigDecimal.class)),
                record.get(field("valid_from", LocalDate.class)),
                record.get(field("valid_to", LocalDate.class)),
                record.get(field("version", Long.class)),
                record.get(field("created_by", Long.class)),
                record.get(field("updated_by", Long.class)));
    }
}
