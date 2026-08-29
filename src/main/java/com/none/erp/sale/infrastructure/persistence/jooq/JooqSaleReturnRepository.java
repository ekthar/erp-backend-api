package com.none.erp.sale.infrastructure.persistence.jooq;

import com.none.erp.sale.domain.model.SaleReturn;
import com.none.erp.sale.domain.model.SaleReturnLine;
import com.none.erp.sale.domain.repository.SaleReturnRepository;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.Table;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.sum;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqSaleReturnRepository implements SaleReturnRepository {
    private static final Table<Record> RETURNS = table("sale_returns");
    private static final Table<Record> LINES = table("sale_return_lines");
    private final DSLContext dsl;

    public JooqSaleReturnRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<SaleReturn> findByIdempotencyKey(String key, Long organizationId) {
        return dsl.selectFrom(RETURNS)
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("idempotency_key", String.class).eq(key))
                .fetchOptional(this::mapReturn);
    }

    @Override
    @Transactional
    public void lockIdempotencyKey(Long organizationId, String idempotencyKey) {
        dsl.fetch("SELECT pg_advisory_xact_lock(hashtext(?))",
                organizationId + ":sale-return:" + idempotencyKey);
    }

    @Override
    public BigDecimal returnedQuantity(Long originalSaleLineId, Long organizationId) {
        Field<BigDecimal> total = sum(field("rl.quantity", BigDecimal.class));
        BigDecimal value = dsl.select(total)
                .from(LINES.as("rl"))
                .join(RETURNS.as("r")).on(field("r.id", Long.class).eq(field("rl.sale_return_id", Long.class)))
                .where(field("rl.original_sale_line_id", Long.class).eq(originalSaleLineId))
                .and(field("r.organization_id", Long.class).eq(organizationId))
                .and(field("r.status", String.class).eq("COMPLETED"))
                .fetchOne(total);
        return value == null ? BigDecimal.ZERO : value;
    }

    @Override
    public BigDecimal returnedRefundAmount(Long originalSaleLineId, Long organizationId) {
        Field<BigDecimal> total = sum(field("rl.refund_amount", BigDecimal.class));
        BigDecimal value = dsl.select(total)
                .from(LINES.as("rl"))
                .join(RETURNS.as("r")).on(field("r.id", Long.class).eq(field("rl.sale_return_id", Long.class)))
                .where(field("rl.original_sale_line_id", Long.class).eq(originalSaleLineId))
                .and(field("r.organization_id", Long.class).eq(organizationId))
                .and(field("r.status", String.class).eq("COMPLETED"))
                .fetchOne(total);
        return value == null ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP) : value.setScale(2, RoundingMode.HALF_UP);
    }

    @Override
    @Transactional
    public SaleReturn create(SaleReturn saleReturn) {
        Record header = dsl.insertInto(RETURNS)
                .set(field("organization_id", Long.class), saleReturn.getOrganizationId())
                .set(field("sale_id", Long.class), saleReturn.getSaleId())
                .set(field("return_no", String.class), saleReturn.getReturnNo())
                .set(field("return_reason", String.class), saleReturn.getReason())
                .set(field("status", String.class), saleReturn.getStatus())
                .set(field("returned_at", OffsetDateTime.class), saleReturn.getReturnedAt())
                .set(field("created_at", OffsetDateTime.class), saleReturn.getCreatedAt())
                .set(field("idempotency_key", String.class), saleReturn.getIdempotencyKey())
                .set(field("refund_amount", BigDecimal.class), saleReturn.getRefundAmount())
                .returning(field("id", Long.class))
                .fetchOne();
        if (header == null) {
            throw new IllegalStateException("Sale return was not created");
        }
        Long id = header.get(field("id", Long.class));
        for (SaleReturnLine line : saleReturn.getLines()) {
            dsl.insertInto(LINES)
                    .set(field("sale_return_id", Long.class), id)
                    .set(field("original_sale_line_id", Long.class), line.originalSaleLineId())
                    .set(field("product_id", Long.class), line.productId())
                    .set(field("product_batch_id", Long.class), line.productBatchId())
                    .set(field("product_unit_id", Long.class), line.productUnitId())
                    .set(field("quantity", BigDecimal.class), line.quantity())
                    .set(field("refund_amount", BigDecimal.class), line.refundAmount())
                    .set(field("created_at", OffsetDateTime.class), line.createdAt())
                    .execute();
        }
        return findByIdempotencyKey(saleReturn.getIdempotencyKey(), saleReturn.getOrganizationId())
                .orElseThrow(() -> new IllegalStateException("Created sale return could not be reloaded"));
    }

    private SaleReturn mapReturn(Record record) {
        Long id = record.get(field("id", Long.class));
        List<SaleReturnLine> lines = dsl.selectFrom(LINES)
                .where(field("sale_return_id", Long.class).eq(id))
                .orderBy(field("id", Long.class).asc())
                .fetch(this::mapLine);
        return new SaleReturn(id,
                record.get(field("organization_id", Long.class)),
                record.get(field("sale_id", Long.class)),
                record.get(field("return_no", String.class)),
                record.get(field("return_reason", String.class)),
                record.get(field("status", String.class)),
                record.get(field("returned_at", OffsetDateTime.class)),
                record.get(field("created_at", OffsetDateTime.class)),
                record.get(field("idempotency_key", String.class)),
                record.get(field("refund_amount", BigDecimal.class)),
                lines);
    }

    private SaleReturnLine mapLine(Record record) {
        return new SaleReturnLine(
                record.get(field("id", Long.class)),
                record.get(field("sale_return_id", Long.class)),
                record.get(field("original_sale_line_id", Long.class)),
                record.get(field("product_id", Long.class)),
                record.get(field("product_batch_id", Long.class)),
                record.get(field("product_unit_id", Long.class)),
                record.get(field("quantity", BigDecimal.class)),
                record.get(field("refund_amount", BigDecimal.class)),
                record.get(field("created_at", OffsetDateTime.class)));
    }
}
