package com.ruledbooks.erp.purchasing.infrastructure.persistence.jooq;

import com.ruledbooks.erp.purchasing.application.dto.PurchasingDto;
import com.ruledbooks.erp.purchasing.domain.model.PurchasingModels.Order;
import com.ruledbooks.erp.purchasing.domain.repository.PurchasingWorkflowRepository;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Table;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.jooq.impl.DSL.*;

@Repository
public class JooqPurchasingWorkflowRepository implements PurchasingWorkflowRepository {
    private static final Table<Record> ORDERS = table("purchase_orders");
    private static final Table<Record> RECEIPTS = table("goods_receipts");
    private static final Table<Record> RECEIPT_LINES = table("goods_receipt_lines");
    private static final Table<Record> INVOICES = table("purchase_invoices");
    private static final Table<Record> INVOICE_LINES = table("purchase_invoice_lines");
    private final DSLContext dsl;
    public JooqPurchasingWorkflowRepository(DSLContext dsl) { this.dsl = dsl; }
    @Override public Optional<Order> lockOrder(Long org, Long id) { boolean locked = dsl.select(field("id",Long.class)).from(ORDERS).where(field("organization_id",Long.class).eq(org)).and(field("id",Long.class).eq(id)).forUpdate().fetchOptional().isPresent(); return locked ? new JooqPurchasingRepository(dsl).find(org,id) : Optional.empty(); }
    @Override @Transactional public Long createReceipt(Long org, Order order, PurchasingDto.ReceiveRequest request) {
        Record r = dsl.insertInto(RECEIPTS).set(field("organization_id",Long.class),org).set(field("store_id",Long.class),order.storeId()).set(field("warehouse_id",Long.class),request.warehouseId()).set(field("supplier_id",Long.class),order.supplierId()).set(field("purchase_order_id",Long.class),order.id()).set(field("receipt_no",String.class),"GR-"+UUID.randomUUID()).set(field("received_at",OffsetDateTime.class),OffsetDateTime.now()).set(field("status",String.class),"RECEIVED").set(field("version",Long.class),0L).returning(field("id",Long.class)).fetchOne(); if(r==null)throw new IllegalStateException("Goods receipt was not created"); Long id=r.get(field("id",Long.class)); for(var x:request.lines()) { dsl.insertInto(RECEIPT_LINES).set(field("goods_receipt_id",Long.class),id).set(field("product_id",Long.class),x.productId()).set(field("product_batch_id",Long.class),x.batchId()).set(field("product_unit_id",Long.class),x.productUnitId()).set(field("received_qty",BigDecimal.class),x.quantity()).set(field("unit_cost",BigDecimal.class),x.unitCost()).set(field("expiry_date",java.time.LocalDate.class),x.expiryDate()).set(field("landed_cost",BigDecimal.class),BigDecimal.ZERO).execute(); dsl.update(table("purchase_order_lines")).set(field("received_qty",BigDecimal.class),field("received_qty",BigDecimal.class).add(x.quantity())).where(field("purchase_order_id",Long.class).eq(order.id())).and(field("product_id",Long.class).eq(x.productId())).and(field("product_unit_id",Long.class).eq(x.productUnitId())).execute(); } return id;
    }
    @Override public Optional<Long> findReceipt(Long org, Long id) { return dsl.select(field("id",Long.class)).from(RECEIPTS).where(field("organization_id",Long.class).eq(org)).and(field("id",Long.class).eq(id)).fetchOptional(field("id",Long.class)); }
    @Override public Optional<Long> findReceiptStore(Long org, Long id) { return dsl.select(field("store_id",Long.class)).from(RECEIPTS).where(field("organization_id",Long.class).eq(org)).and(field("id",Long.class).eq(id)).fetchOptional(field("store_id",Long.class)); }
    @Override @Transactional public Long createInvoice(Long org, Order order, Long receiptId, PurchasingDto.InvoiceRequest request, BigDecimal subtotal, BigDecimal tax, BigDecimal total) {
        Record r=dsl.insertInto(INVOICES).set(field("organization_id",Long.class),org).set(field("store_id",Long.class),order.storeId()).set(field("supplier_id",Long.class),request.supplierId()).set(field("purchase_order_id",Long.class),order.id()).set(field("goods_receipt_id",Long.class),receiptId).set(field("invoice_no",String.class),request.invoiceNo()).set(field("invoice_date",java.time.LocalDate.class),request.invoiceDate()).set(field("subtotal",BigDecimal.class),subtotal).set(field("tax_amount",BigDecimal.class),tax).set(field("grand_total",BigDecimal.class),total).set(field("status",String.class),"UNPAID").set(field("version",Long.class),0L).returning(field("id",Long.class)).fetchOne(); if(r==null)throw new IllegalStateException("Purchase invoice was not created"); Long id=r.get(field("id",Long.class)); for(var x:request.lines()) dsl.insertInto(INVOICE_LINES).set(field("purchase_invoice_id",Long.class),id).set(field("product_id",Long.class),x.productId()).set(field("product_unit_id",Long.class),x.productUnitId()).set(field("quantity",BigDecimal.class),x.quantity()).set(field("unit_cost",BigDecimal.class),x.unitCost()).set(field("tax_amount",BigDecimal.class),x.taxAmount()).set(field("cgst_amount",BigDecimal.class),x.cgstAmount()).set(field("sgst_amount",BigDecimal.class),x.sgstAmount()).set(field("igst_amount",BigDecimal.class),x.igstAmount()).set(field("cess_amount",BigDecimal.class),x.cessAmount()).set(field("net_amount",BigDecimal.class),x.quantity().multiply(x.unitCost()).add(x.taxAmount())).execute(); return id;
    }
    @Override @Transactional public Long createReturn(Long org, Long storeId, PurchasingDto.ReturnRequest request) {
        BigDecimal subtotal = request.lines().stream().map(x -> x.quantity().multiply(x.unitCost())).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, java.math.RoundingMode.HALF_UP);
        Record r = dsl.insertInto(table("purchase_returns")).set(field("organization_id",Long.class),org).set(field("store_id",Long.class),storeId).set(field("supplier_id",Long.class),request.supplierId()).set(field("goods_receipt_id",Long.class),request.goodsReceiptId()).set(field("return_no",String.class),"PR-"+UUID.randomUUID()).set(field("status",String.class),"POSTED").set(field("subtotal",BigDecimal.class),subtotal).set(field("grand_total",BigDecimal.class),subtotal).returning(field("id",Long.class)).fetchOne();
        if (r == null) throw new IllegalStateException("Purchase return was not created"); Long id = r.get(field("id",Long.class));
        for (var x : request.lines()) dsl.insertInto(table("purchase_return_lines")).set(field("purchase_return_id",Long.class),id).set(field("goods_receipt_line_id",Long.class),x.goodsReceiptLineId()).set(field("product_id",Long.class),x.productId()).set(field("product_batch_id",Long.class),x.productBatchId()).set(field("quantity",BigDecimal.class),x.quantity()).set(field("unit_cost",BigDecimal.class),x.unitCost()).set(field("amount",BigDecimal.class),x.quantity().multiply(x.unitCost()).setScale(2, java.math.RoundingMode.HALF_UP)).execute();
        return id;
    }
}
