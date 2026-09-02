package com.none.erp.sale.infrastructure.persistence.jooq;

import com.none.erp.sale.domain.repository.SalePriceRepository;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqSalePriceRepository implements SalePriceRepository {
    private final DSLContext dsl;

    public JooqSalePriceRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<BigDecimal> findCurrentPrice(Long organizationId, Long storeId, Long registerId,
                                                  Long productId, Long productUnitId, Long productBatchId,
                                                  BigDecimal quantity) {
        OffsetDateTime now = OffsetDateTime.now();
        Condition batchCondition = productBatchId == null
                ? field("pli.product_batch_id", Long.class).isNull()
                : field("pli.product_batch_id", Long.class).eq(productBatchId)
                    .or(field("pli.product_batch_id", Long.class).isNull());
        Record result = dsl.select(field("pli.price", BigDecimal.class).as("sale_price"))
                .from(table("price_list_items").as("pli"))
                .join(table("price_lists").as("pl"))
                .on(field("pl.id", Long.class).eq(field("pli.price_list_id", Long.class)))
                .join(table("registers").as("r"))
                .on(field("r.default_price_list_id", Long.class).eq(field("pl.id", Long.class)))
                .where(field("r.id", Long.class).eq(registerId))
                .and(field("r.store_id", Long.class).eq(storeId))
                .and(field("pl.organization_id", Long.class).eq(organizationId))
                .and(field("pl.is_active", Boolean.class).eq(true))
                .and(field("pl.store_id", Long.class).isNull()
                        .or(field("pl.store_id", Long.class).eq(storeId)))
                .and(field("pl.valid_from", OffsetDateTime.class).isNull()
                        .or(field("pl.valid_from", OffsetDateTime.class).le(now)))
                .and(field("pl.valid_to", OffsetDateTime.class).isNull()
                        .or(field("pl.valid_to", OffsetDateTime.class).gt(now)))
                .and(field("pli.product_id", Long.class).eq(productId))
                .and(field("pli.product_unit_id", Long.class).eq(productUnitId))
                .and(batchCondition)
                .and(field("pli.min_qty", BigDecimal.class).le(quantity))
                .and(field("pli.max_qty", BigDecimal.class).isNull()
                        .or(field("pli.max_qty", BigDecimal.class).ge(quantity)))
                .orderBy(field("pli.product_batch_id", Long.class).isNotNull().desc(),
                        field("pli.id", Long.class).desc())
                .limit(1)
                .fetchOne();
        return result == null ? Optional.empty() : Optional.ofNullable(result.get("sale_price", BigDecimal.class));
    }

    @Override
    public boolean isTaxInclusive(Long organizationId, Long storeId, Long registerId) {
        OffsetDateTime now = OffsetDateTime.now();
        Record result = dsl.select(field("pl.tax_inclusive", Boolean.class).as("tax_inclusive"))
                .from(table("price_lists").as("pl"))
                .join(table("registers").as("r"))
                .on(field("r.default_price_list_id", Long.class).eq(field("pl.id", Long.class)))
                .where(field("r.id", Long.class).eq(registerId))
                .and(field("r.store_id", Long.class).eq(storeId))
                .and(field("pl.organization_id", Long.class).eq(organizationId))
                .and(field("pl.is_active", Boolean.class).eq(true))
                .and(field("pl.store_id", Long.class).isNull()
                        .or(field("pl.store_id", Long.class).eq(storeId)))
                .and(field("pl.valid_from", OffsetDateTime.class).isNull()
                        .or(field("pl.valid_from", OffsetDateTime.class).le(now)))
                .and(field("pl.valid_to", OffsetDateTime.class).isNull()
                        .or(field("pl.valid_to", OffsetDateTime.class).gt(now)))
                .limit(1)
                .fetchOne();
        return result != null && Boolean.TRUE.equals(result.get("tax_inclusive", Boolean.class));
    }
}
