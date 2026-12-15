package com.none.erp.purchasing.infrastructure.persistence.jooq;

import com.none.erp.purchasing.domain.repository.PurchasingExportRepository;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqPurchasingExportRepository implements PurchasingExportRepository {
    private final DSLContext dsl;

    public JooqPurchasingExportRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public List<PurchaseOrderExportRow> findPurchaseOrders(Long organizationId, Long storeId, Long supplierId, String status) {
        var condition = filter("po", organizationId, storeId, supplierId, status);
        return dsl.select(
                        field("po.id", Long.class), field("po.store_id", Long.class), field("po.supplier_id", Long.class),
                        field("po.warehouse_id", Long.class), field("po.order_no", String.class), field("po.order_date", LocalDate.class),
                        field("po.expected_date", LocalDate.class), field("po.status", String.class), field("po.version", Long.class),
                        field("pol.id", Long.class), field("pol.product_id", Long.class), field("pol.product_unit_id", Long.class),
                        field("pol.ordered_qty", BigDecimal.class), field("pol.received_qty", BigDecimal.class), field("pol.unit_cost", BigDecimal.class))
                .from(table("purchase_orders").as("po"))
                .leftJoin(table("purchase_order_lines").as("pol"))
                .on(field("pol.purchase_order_id", Long.class).eq(field("po.id", Long.class)))
                .where(condition)
                .orderBy(field("po.id", Long.class).asc(), field("pol.id", Long.class).asc())
                .fetch(this::mapPurchaseOrder);
    }

    @Override
    public List<GoodsReceiptExportRow> findGoodsReceipts(Long organizationId, Long storeId, Long supplierId, String status) {
        var condition = filter("gr", organizationId, storeId, supplierId, status);
        return dsl.select(
                        field("gr.id", Long.class), field("gr.store_id", Long.class), field("gr.warehouse_id", Long.class),
                        field("gr.supplier_id", Long.class), field("gr.purchase_order_id", Long.class), field("gr.receipt_no", String.class),
                        field("gr.received_at", OffsetDateTime.class), field("gr.status", String.class), field("grl.id", Long.class),
                        field("grl.product_id", Long.class), field("grl.product_batch_id", Long.class), field("grl.product_unit_id", Long.class),
                        field("grl.received_qty", BigDecimal.class), field("grl.unit_cost", BigDecimal.class),
                        field("grl.expiry_date", LocalDate.class), field("grl.landed_cost", BigDecimal.class))
                .from(table("goods_receipts").as("gr"))
                .leftJoin(table("goods_receipt_lines").as("grl"))
                .on(field("grl.goods_receipt_id", Long.class).eq(field("gr.id", Long.class)))
                .where(condition)
                .orderBy(field("gr.id", Long.class).asc(), field("grl.id", Long.class).asc())
                .fetch(this::mapGoodsReceipt);
    }

    @Override
    public List<PurchaseInvoiceExportRow> findPurchaseInvoices(Long organizationId, Long storeId, Long supplierId, String status) {
        var condition = filter("pi", organizationId, storeId, supplierId, status);
        return dsl.select(
                        field("pi.id", Long.class), field("pi.store_id", Long.class), field("pi.supplier_id", Long.class),
                        field("pi.invoice_no", String.class), field("pi.invoice_date", LocalDate.class), field("pi.due_date", LocalDate.class),
                        field("pi.subtotal", BigDecimal.class), field("pi.tax_amount", BigDecimal.class), field("pi.grand_total", BigDecimal.class),
                        field("pi.status", String.class), field("pil.id", Long.class), field("pil.product_id", Long.class),
                        field("pil.product_batch_id", Long.class), field("pil.quantity", BigDecimal.class), field("pil.unit_cost", BigDecimal.class),
                        field("pil.discount_amount", BigDecimal.class), field("pil.tax_amount", BigDecimal.class), field("pil.net_amount", BigDecimal.class))
                .from(table("purchase_invoices").as("pi"))
                .leftJoin(table("purchase_invoice_lines").as("pil"))
                .on(field("pil.purchase_invoice_id", Long.class).eq(field("pi.id", Long.class)))
                .where(condition)
                .orderBy(field("pi.id", Long.class).asc(), field("pil.id", Long.class).asc())
                .fetch(this::mapPurchaseInvoice);
    }

    @Override
    public List<PurchaseReturnExportRow> findPurchaseReturns(Long organizationId, Long storeId, Long supplierId, String status) {
        var condition = filter("pr", organizationId, storeId, supplierId, status);
        return dsl.select(
                        field("pr.id", Long.class), field("pr.store_id", Long.class), field("pr.supplier_id", Long.class),
                        field("pr.purchase_invoice_id", Long.class), field("pr.goods_receipt_id", Long.class), field("pr.return_no", String.class),
                        field("pr.status", String.class), field("pr.subtotal", BigDecimal.class), field("pr.tax_amount", BigDecimal.class),
                        field("pr.grand_total", BigDecimal.class), field("pr.created_at", OffsetDateTime.class), field("prl.id", Long.class),
                        field("prl.goods_receipt_line_id", Long.class), field("prl.product_id", Long.class), field("prl.product_batch_id", Long.class),
                        field("prl.quantity", BigDecimal.class), field("prl.unit_cost", BigDecimal.class), field("prl.amount", BigDecimal.class))
                .from(table("purchase_returns").as("pr"))
                .leftJoin(table("purchase_return_lines").as("prl"))
                .on(field("prl.purchase_return_id", Long.class).eq(field("pr.id", Long.class)))
                .where(condition)
                .orderBy(field("pr.id", Long.class).asc(), field("prl.id", Long.class).asc())
                .fetch(this::mapPurchaseReturn);
    }

    private Condition filter(String alias, Long organizationId, Long storeId, Long supplierId, String status) {
        var condition = field(alias + ".organization_id", Long.class).eq(organizationId);
        if (storeId != null) condition = condition.and(field(alias + ".store_id", Long.class).eq(storeId));
        if (supplierId != null) condition = condition.and(field(alias + ".supplier_id", Long.class).eq(supplierId));
        if (status != null && !status.isBlank()) condition = condition.and(field(alias + ".status", String.class).eq(status.trim().toUpperCase()));
        return condition;
    }

    private PurchaseOrderExportRow mapPurchaseOrder(Record r) {
        return new PurchaseOrderExportRow(r.get(field("po.id", Long.class)), r.get(field("po.store_id", Long.class)),
                r.get(field("po.supplier_id", Long.class)), r.get(field("po.warehouse_id", Long.class)), r.get(field("po.order_no", String.class)),
                // get(name, type) converts the driver's java.sql.Date to LocalDate.
                r.get("po.order_date", LocalDate.class), r.get("po.expected_date", LocalDate.class), r.get(field("po.status", String.class)),
                r.get(field("po.version", Long.class)), r.get(field("pol.id", Long.class)), r.get(field("pol.product_id", Long.class)),
                r.get(field("pol.product_unit_id", Long.class)), r.get(field("pol.ordered_qty", BigDecimal.class)),
                r.get(field("pol.received_qty", BigDecimal.class)), r.get(field("pol.unit_cost", BigDecimal.class)));
    }

    private GoodsReceiptExportRow mapGoodsReceipt(Record r) {
        return new GoodsReceiptExportRow(r.get(field("gr.id", Long.class)), r.get(field("gr.store_id", Long.class)),
                r.get(field("gr.warehouse_id", Long.class)), r.get(field("gr.supplier_id", Long.class)), r.get(field("gr.purchase_order_id", Long.class)),
                r.get(field("gr.receipt_no", String.class)), r.get(field("gr.received_at", OffsetDateTime.class)), r.get(field("gr.status", String.class)),
                r.get(field("grl.id", Long.class)), r.get(field("grl.product_id", Long.class)), r.get(field("grl.product_batch_id", Long.class)),
                r.get(field("grl.product_unit_id", Long.class)), r.get(field("grl.received_qty", BigDecimal.class)),
                r.get(field("grl.unit_cost", BigDecimal.class)), r.get("grl.expiry_date", LocalDate.class),
                r.get(field("grl.landed_cost", BigDecimal.class)));
    }

    private PurchaseInvoiceExportRow mapPurchaseInvoice(Record r) {
        return new PurchaseInvoiceExportRow(r.get(field("pi.id", Long.class)), r.get(field("pi.store_id", Long.class)),
                r.get(field("pi.supplier_id", Long.class)), r.get(field("pi.invoice_no", String.class)), r.get("pi.invoice_date", LocalDate.class),
                r.get("pi.due_date", LocalDate.class), r.get(field("pi.subtotal", BigDecimal.class)), r.get(field("pi.tax_amount", BigDecimal.class)),
                r.get(field("pi.grand_total", BigDecimal.class)), r.get(field("pi.status", String.class)), r.get(field("pil.id", Long.class)),
                r.get(field("pil.product_id", Long.class)), r.get(field("pil.product_batch_id", Long.class)), r.get(field("pil.quantity", BigDecimal.class)),
                r.get(field("pil.unit_cost", BigDecimal.class)), r.get(field("pil.discount_amount", BigDecimal.class)),
                r.get(field("pil.tax_amount", BigDecimal.class)), r.get(field("pil.net_amount", BigDecimal.class)));
    }

    private PurchaseReturnExportRow mapPurchaseReturn(Record r) {
        return new PurchaseReturnExportRow(r.get(field("pr.id", Long.class)), r.get(field("pr.store_id", Long.class)),
                r.get(field("pr.supplier_id", Long.class)), r.get(field("pr.purchase_invoice_id", Long.class)), r.get(field("pr.goods_receipt_id", Long.class)),
                r.get(field("pr.return_no", String.class)), r.get(field("pr.status", String.class)), r.get(field("pr.subtotal", BigDecimal.class)),
                r.get(field("pr.tax_amount", BigDecimal.class)), r.get(field("pr.grand_total", BigDecimal.class)), r.get(field("pr.created_at", OffsetDateTime.class)),
                r.get(field("prl.id", Long.class)), r.get(field("prl.goods_receipt_line_id", Long.class)), r.get(field("prl.product_id", Long.class)),
                r.get(field("prl.product_batch_id", Long.class)), r.get(field("prl.quantity", BigDecimal.class)),
                r.get(field("prl.unit_cost", BigDecimal.class)), r.get(field("prl.amount", BigDecimal.class)));
    }
}
