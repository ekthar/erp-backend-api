package com.none.erp.purchasing.infrastructure.persistence.jooq;

import com.none.erp.purchasing.application.dto.PurchasingDto;
import com.none.erp.purchasing.domain.repository.PurchasingReadRepository;
import com.none.erp.shared.infrastructure.persistence.JooqConditions;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Result;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.select;
import static org.jooq.impl.DSL.table;
import static org.jooq.impl.DSL.count;

@Repository
public class JooqPurchasingReadRepository implements PurchasingReadRepository {

    private final DSLContext dsl;

    public JooqPurchasingReadRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    private Condition storeScope(Long organizationId, String storeAlias) {
        return field(storeAlias + ".store_id", Long.class).in(
                select(field("id", Long.class)).from(table("stores"))
                        .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
        );
    }

    @Override
    public List<PurchasingDto.ReceiptRow> listReceipts(Long organizationId, int limit, int offset) {
        Result<Record> heads = dsl.select().from(table("goods_receipts").as("r"))
                .where(storeScope(organizationId, "r"))
                .orderBy(field("r.id", Long.class).desc())
                .limit(limit).offset(offset)
                .fetch();
        if (heads.isEmpty()) {
            return List.of();
        }
        List<Long> ids = heads.map(r -> r.get("id", Long.class));
        Map<Long, Long> lineCounts = lineCounts("goods_receipt_lines", "goods_receipt_id", ids);
        return heads.stream().map(head -> new PurchasingDto.ReceiptRow(
                head.get("id", Long.class),
                head.get("store_id", Long.class),
                head.get("warehouse_id", Long.class),
                head.get("supplier_id", Long.class),
                head.get("purchase_order_id", Long.class),
                head.get("receipt_no", String.class),
                head.get("status", String.class),
                head.get("landed_cost_total", BigDecimal.class),
                head.get("received_at", OffsetDateTime.class),
                lineCounts.getOrDefault(head.get("id", Long.class), 0L)
        )).toList();
    }

    @Override
    public long countReceipts(Long organizationId) {
        Long count = dsl.selectCount().from(table("goods_receipts").as("r"))
                .where(storeScope(organizationId, "r"))
                .fetchOne(0, Long.class);
        return count == null ? 0L : count;
    }
@Override
    public List<PurchasingDto.InvoiceRow> listInvoices(Long organizationId, Long supplierId, int limit, int offset) {
        Condition condition = storeScope(organizationId, "i");
        if (supplierId != null) {
            condition = condition.and(field("i.supplier_id", Long.class).eq(supplierId));
        }
        Result<Record> heads = dsl.select().from(table("purchase_invoices").as("i"))
                .where(condition)
                .orderBy(field("i.id", Long.class).desc())
                .limit(limit).offset(offset)
                .fetch();
        if (heads.isEmpty()) {
            return List.of();
        }
        List<Long> ids = heads.map(r -> r.get("id", Long.class));
        Map<Long, Long> lineCounts = lineCounts("purchase_invoice_lines", "purchase_invoice_id", ids);
        return heads.stream().map(head -> new PurchasingDto.InvoiceRow(
                head.get("id", Long.class),
                head.get("store_id", Long.class),
                head.get("supplier_id", Long.class),
                head.get("invoice_no", String.class),
                head.get("invoice_date", LocalDate.class),
                head.get("due_date", LocalDate.class),
                head.get("subtotal", BigDecimal.class),
                head.get("tax_amount", BigDecimal.class),
                head.get("grand_total", BigDecimal.class),
                head.get("status", String.class),
                lineCounts.getOrDefault(head.get("id", Long.class), 0L)
        )).toList();
    }

    @Override
    public long countInvoices(Long organizationId, Long supplierId) {
        Condition condition = storeScope(organizationId, "i");
        if (supplierId != null) {
            condition = condition.and(field("i.supplier_id", Long.class).eq(supplierId));
        }
        Long count = dsl.selectCount().from(table("purchase_invoices").as("i"))
                .where(condition).fetchOne(0, Long.class);
        return count == null ? 0L : count;
    }

    @Override
    public List<PurchasingDto.PayableDocument> findPayableDocuments(Long organizationId, Long supplierId) {
        return dsl.select().from(table("accounts_payable").as("ap"))
                .where(field("ap.supplier_id", Long.class).eq(supplierId))
                .and(field("ap.supplier_id", Long.class).in(
                        select(field("id", Long.class)).from(table("parties"))
                                .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                ))
                .orderBy(field("ap.created_at", OffsetDateTime.class).asc())
                .fetch().map(record -> new PurchasingDto.PayableDocument(
                        record.get("id", Long.class),
                        record.get("document_type", String.class),
                        record.get("document_id", Long.class),
                        record.get("debit", BigDecimal.class),
                        record.get("credit", BigDecimal.class),
                        record.get("balance", BigDecimal.class),
                        record.get("due_date", LocalDate.class)
                ));
    }

    @Override
    public Optional<Long> storeIdForOrganization(Long organizationId, Long storeId) {
        return dsl.select(field("id", Long.class)).from(table("stores"))
                .where(field("id", Long.class).eq(storeId))
                .and(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .fetchOptional(0, Long.class);
    }

    private Map<Long, Long> lineCounts(String tableName, String fkColumn, List<Long> parentIds) {
        return dsl.select(field(fkColumn, Long.class), count().as("c"))
                .from(table(tableName))
                .where(field(fkColumn, Long.class).in(parentIds))
                .groupBy(field(fkColumn, Long.class))
                .fetchMap(field(fkColumn, Long.class), r -> r.get("c", Long.class));
    }
}