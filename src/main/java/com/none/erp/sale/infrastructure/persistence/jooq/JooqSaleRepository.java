package com.none.erp.sale.infrastructure.persistence.jooq;

import com.none.erp.sale.domain.model.Sale;
import com.none.erp.sale.domain.model.SaleLine;
import com.none.erp.sale.domain.repository.SaleRepository;
import com.none.erp.shared.infrastructure.persistence.JooqConditions;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Table;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.noCondition;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqSaleRepository implements SaleRepository {
    private static final Table<Record> SALES = table("sales");
    private static final Table<Record> LINES = table("sale_lines");
    private final DSLContext dsl;

    public JooqSaleRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Sale create(Sale sale) {
        OffsetDateTime now = OffsetDateTime.now();
        Record header = dsl.insertInto(SALES)
                .set(field("organization_id", Long.class), sale.getOrganizationId())
                .set(field("store_id", Long.class), sale.getStoreId())
                .set(field("register_id", Long.class), sale.getRegisterId())
                .set(field("register_session_id", Long.class), sale.getRegisterSessionId())
                .set(field("sale_no", String.class), sale.getSaleNo())
                .set(field("sale_type", String.class), sale.getSaleType())
                .set(field("status", String.class), sale.getStatus())
                .set(field("customer_id", Long.class), sale.getCustomerId())
                .set(field("employee_id", Long.class), sale.getEmployeeId())
                .set(field("business_date", LocalDate.class), sale.getBusinessDate())
                .set(field("sold_at", OffsetDateTime.class), sale.getSoldAt())
                .set(field("subtotal", BigDecimal.class), sale.getSubtotal())
                .set(field("discount_amount", BigDecimal.class), sale.getDiscountAmount())
                .set(field("tax_amount", BigDecimal.class), sale.getTaxAmount())
                .set(field("rounding_amount", BigDecimal.class), sale.getRoundingAmount())
                .set(field("grand_total", BigDecimal.class), sale.getGrandTotal())
                .set(field("currency", String.class), sale.getCurrency())
                .set(field("original_sale_id", Long.class), sale.getOriginalSaleId())
                .set(field("idempotency_key", String.class), sale.getIdempotencyKey())
                .set(field("version", Long.class), 0L)
                .set(field("created_at", OffsetDateTime.class), now)
                .set(field("updated_at", OffsetDateTime.class), now)
                .returning(field("id", Long.class))
                .fetchOne();

        if (header == null) {
            throw new IllegalStateException("Sale was not created");
        }
        Long id = header.get(field("id", Long.class));
        insertLines(id, sale.getLines());
        return findById(id, sale.getOrganizationId())
                .orElseThrow(() -> new IllegalStateException("Created sale could not be reloaded"));
    }

    private void insertLines(Long saleId, List<SaleLine> lines) {
        for (SaleLine line : lines) {
            dsl.insertInto(LINES)
                    .set(field("sale_id", Long.class), saleId)
                    .set(field("line_no", Integer.class), line.getLineNo())
                    .set(field("product_id", Long.class), line.getProductId())
                    .set(field("product_variant_id", Long.class), line.getProductVariantId())
                    .set(field("product_batch_id", Long.class), line.getProductBatchId())
                    .set(field("product_unit_id", Long.class), line.getProductUnitId())
                    .set(field("barcode", String.class), line.getBarcode())
                    .set(field("quantity", BigDecimal.class), line.getQuantity())
                    .set(field("free_quantity", BigDecimal.class), line.getFreeQuantity())
                    .set(field("unit_price", BigDecimal.class), line.getUnitPrice())
                    .set(field("gross_amount", BigDecimal.class), line.getGrossAmount())
                    .set(field("discount_amount", BigDecimal.class), line.getDiscountAmount())
                    .set(field("taxable_amount", BigDecimal.class), line.getTaxableAmount())
                    .set(field("tax_amount", BigDecimal.class), line.getTaxAmount())
                    .set(field("net_amount", BigDecimal.class), line.getNetAmount())
                    .set(field("cost_amount", BigDecimal.class), line.getCostAmount())
                    .set(field("margin_amount", BigDecimal.class), line.getMarginAmount())
                    .set(field("created_at", OffsetDateTime.class), OffsetDateTime.now())
                    .execute();
        }
    }

    @Override
    public Optional<Sale> findById(Long id, Long organizationId) {
        return dsl.selectFrom(SALES)
                .where(field("id", Long.class).eq(id))
                .and(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .fetchOptional(this::mapSale);
    }

    @Override
    public void lockForUpdate(Long id, Long organizationId) {
        dsl.select(field("id", Long.class)).from(SALES)
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .forUpdate()
                .fetch();
    }

    @Override
    public void lockIdempotencyKey(Long organizationId, String idempotencyKey) {
        dsl.fetch("SELECT pg_advisory_xact_lock(hashtext(?))",
                organizationId + ":sale:" + idempotencyKey);
    }

    @Override
    public Optional<Sale> findByIdempotencyKey(String key, Long organizationId) {
        return dsl.selectFrom(SALES)
                .where(field("idempotency_key", String.class).eq(key))
                .and(field("organization_id", Long.class).eq(organizationId))
                .fetchOptional(this::mapSale);
    }

    @Override
    public Optional<Sale> updateStatus(Long id, Long organizationId, String status,
                                       Long expectedVersion, OffsetDateTime updatedAt) {
        int updated = dsl.update(SALES)
                .set(field("status", String.class), status)
                .set(field("updated_at", OffsetDateTime.class), updatedAt)
                .set(field("version", Long.class), field("version", Long.class).add(1L))
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute();
        return updated == 0 ? Optional.empty() : findById(id, organizationId);
    }

    @Override
    public Optional<Sale> updateTotals(Long id, Long organizationId, BigDecimal subtotal,
                                       BigDecimal discountAmount, BigDecimal taxAmount,
                                       BigDecimal grandTotal, Long expectedVersion,
                                       OffsetDateTime updatedAt) {
        int updated = dsl.update(SALES)
                .set(field("subtotal", BigDecimal.class), subtotal)
                .set(field("discount_amount", BigDecimal.class), discountAmount)
                .set(field("tax_amount", BigDecimal.class), taxAmount)
                .set(field("grand_total", BigDecimal.class), grandTotal)
                .set(field("updated_at", OffsetDateTime.class), updatedAt)
                .set(field("version", Long.class), field("version", Long.class).add(1L))
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute();
        return updated == 0 ? Optional.empty() : findById(id, organizationId);
    }

    @Override
    public List<Sale> findAll(Long organizationId, String status, Long storeId, Long registerId,
                              Long employeeId, LocalDate businessDate, String search,
                              int limit, int offset) {
        return dsl.selectFrom(SALES)
                .where(buildCondition(organizationId, status, storeId, registerId, employeeId, businessDate, search))
                .orderBy(field("id", Long.class).desc())
                .limit(limit)
                .offset(offset)
                .fetch(this::mapSale);
    }

    @Override
    public List<Sale> findAllAfter(Long organizationId, String status, Long storeId, Long registerId,
                                   Long employeeId, LocalDate businessDate, String search,
                                   Long afterId, int limit) {
        Condition cursor = field("id", Long.class).lt(afterId);
        return dsl.selectFrom(SALES)
                .where(buildCondition(organizationId, status, storeId, registerId, employeeId, businessDate, search)
                        .and(cursor))
                .orderBy(field("id", Long.class).desc())
                .limit(limit)
                .fetch(this::mapSale);
    }

    @Override
    public long count(Long organizationId, String status, Long storeId, Long registerId,
                      Long employeeId, LocalDate businessDate, String search) {
        Long count = dsl.selectCount()
                .from(SALES)
                .where(buildCondition(organizationId, status, storeId, registerId, employeeId, businessDate, search))
                .fetchOne(0, Long.class);
        return count == null ? 0L : count;
    }

    private Condition buildCondition(Long organizationId, String status, Long storeId, Long registerId,
                                     Long employeeId, LocalDate businessDate, String search) {
        Condition condition = noCondition().and(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId));
        if (status != null && !status.isBlank()) {
            condition = condition.and(field("status", String.class).eq(status));
        }
        if (storeId != null) {
            condition = condition.and(field("store_id", Long.class).eq(storeId));
        }
        if (registerId != null) {
            condition = condition.and(field("register_id", Long.class).eq(registerId));
        }
        if (employeeId != null) {
            condition = condition.and(field("employee_id", Long.class).eq(employeeId));
        }
        if (businessDate != null) {
            condition = condition.and(field("business_date", LocalDate.class).eq(businessDate));
        }
        if (search != null && !search.isBlank()) {
            String pattern = likePattern(search);
            condition = condition.and(field("sale_no", String.class).likeIgnoreCase(pattern)
                    .or(field("idempotency_key", String.class).likeIgnoreCase(pattern)));
        }
        return condition;
    }

    private String likePattern(String search) {
        String escaped = search.trim()
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        return "%" + escaped + "%";
    }

    private Sale mapSale(Record record) {
        Long id = record.get(field("id", Long.class));
        List<SaleLine> lines = dsl.selectFrom(LINES)
                .where(field("sale_id", Long.class).eq(id))
                .orderBy(field("line_no", Integer.class).asc())
                .fetch(this::mapLine);
        return new Sale(
                id,
                record.get(field("organization_id", Long.class)),
                record.get(field("store_id", Long.class)),
                record.get(field("register_id", Long.class)),
                record.get(field("register_session_id", Long.class)),
                record.get(field("sale_no", String.class)),
                record.get(field("sale_type", String.class)),
                record.get(field("status", String.class)),
                record.get(field("customer_id", Long.class)),
                record.get(field("employee_id", Long.class)),
                // Name+type overload: RETURNING records carry java.sql.Date, and the
                // Field-typed getter would throw ClassCastException instead of converting.
                record.get("business_date", LocalDate.class),
                record.get(field("sold_at", OffsetDateTime.class)),
                record.get(field("subtotal", BigDecimal.class)),
                record.get(field("discount_amount", BigDecimal.class)),
                record.get(field("tax_amount", BigDecimal.class)),
                record.get(field("rounding_amount", BigDecimal.class)),
                record.get(field("grand_total", BigDecimal.class)),
                record.get(field("currency", String.class)),
                record.get(field("original_sale_id", Long.class)),
                record.get(field("idempotency_key", String.class)),
                record.get(field("version", Long.class)),
                record.get(field("created_at", OffsetDateTime.class)),
                record.get(field("updated_at", OffsetDateTime.class)),
                lines
        );
    }

    private SaleLine mapLine(Record record) {
        return new SaleLine(
                record.get(field("id", Long.class)),
                record.get(field("sale_id", Long.class)),
                record.get(field("line_no", Integer.class)),
                record.get(field("product_id", Long.class)),
                record.get(field("product_variant_id", Long.class)),
                record.get(field("product_batch_id", Long.class)),
                record.get(field("product_unit_id", Long.class)),
                record.get(field("barcode", String.class)),
                record.get(field("quantity", BigDecimal.class)),
                record.get(field("free_quantity", BigDecimal.class)),
                record.get(field("unit_price", BigDecimal.class)),
                record.get(field("gross_amount", BigDecimal.class)),
                record.get(field("discount_amount", BigDecimal.class)),
                record.get(field("taxable_amount", BigDecimal.class)),
                record.get(field("tax_amount", BigDecimal.class)),
                record.get(field("net_amount", BigDecimal.class)),
                record.get(field("cost_amount", BigDecimal.class)),
                record.get(field("margin_amount", BigDecimal.class)),
                record.get(field("created_at", OffsetDateTime.class))
        );
    }
}
