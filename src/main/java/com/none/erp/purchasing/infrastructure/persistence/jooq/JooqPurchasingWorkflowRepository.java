package com.none.erp.purchasing.infrastructure.persistence.jooq;

import static org.jooq.impl.DSL.*;

import com.none.erp.purchasing.application.dto.PurchasingDto;
import com.none.erp.purchasing.domain.model.GoodsReceiptStatus;
import com.none.erp.purchasing.domain.model.PurchaseOrder;
import com.none.erp.purchasing.domain.model.PurchaseReturnStatus;
import com.none.erp.purchasing.domain.repository.PurchasingWorkflowRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Table;
import org.springframework.stereotype.Repository;

@Repository
public class JooqPurchasingWorkflowRepository implements PurchasingWorkflowRepository {
  private static final Table<Record> ORDERS = table("purchase_orders");
  private static final Table<Record> RECEIPTS = table("goods_receipts");
  private static final Table<Record> RECEIPT_LINES = table("goods_receipt_lines");
  private static final Table<Record> INVOICES = table("purchase_invoices");
  private static final Table<Record> INVOICE_LINES = table("purchase_invoice_lines");
  private final DSLContext dsl;

  public JooqPurchasingWorkflowRepository(DSLContext dsl) {
    this.dsl = dsl;
  }

  @Override
  public Optional<PurchaseOrder> lockOrder(Long org, Long id) {
    boolean locked =
        dsl.select(field("id", Long.class))
            .from(ORDERS)
            .where(field("organization_id", Long.class).eq(org))
            .and(field("id", Long.class).eq(id))
            .forUpdate()
            .fetchOptional()
            .isPresent();
    return locked ? new JooqPurchasingRepository(dsl).find(org, id) : Optional.empty();
  }

  @Override
  public Long createReceipt(
      Long org,
      PurchaseOrder order,
      PurchasingDto.ReceiveRequest request,
      boolean overReceiptApproved,
      Long approvedBy,
      String overReceiptReason) {
    BigDecimal totalBasis =
        request.lines().stream()
            .map(x -> x.quantity().multiply(x.unitCost()))
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    BigDecimal landedTotal =
        request.landedCostTotal() == null
            ? BigDecimal.ZERO
            : request.landedCostTotal().setScale(2, java.math.RoundingMode.HALF_UP);
    if (landedTotal.signum() > 0 && totalBasis.signum() <= 0)
      throw new IllegalArgumentException("Landed cost requires a positive receipt cost basis");
    Record r =
        dsl.insertInto(RECEIPTS)
            .set(field("organization_id", Long.class), org)
            .set(field("store_id", Long.class), order.storeId())
            .set(field("warehouse_id", Long.class), request.warehouseId())
            .set(field("supplier_id", Long.class), order.supplierId())
            .set(field("purchase_order_id", Long.class), order.id())
            .set(field("receipt_no", String.class), "GR-" + UUID.randomUUID())
            .set(field("received_at", OffsetDateTime.class), OffsetDateTime.now())
            .set(field("status", String.class), GoodsReceiptStatus.RECEIVED.code())
            .set(field("over_receipt_approved", Boolean.class), overReceiptApproved)
            .set(
                field("over_receipt_approved_by", Long.class),
                overReceiptApproved ? approvedBy : null)
            .set(
                field("over_receipt_reason", String.class),
                overReceiptApproved ? overReceiptReason : null)
            .set(field("landed_cost_total", BigDecimal.class), landedTotal)
            .set(
                field("landed_cost_tax_treatment", String.class),
                request.landedCostTaxTreatment() == null
                    ? "INVENTORY_COST"
                    : request.landedCostTaxTreatment())
            .set(field("version", Long.class), 0L)
            .returning(field("id", Long.class))
            .fetchOne();
    if (r == null) throw new IllegalStateException("Goods receipt was not created");
    Long id = r.get(field("id", Long.class));
    BigDecimal allocated = BigDecimal.ZERO;
    for (int i = 0; i < request.lines().size(); i++) {
      var x = request.lines().get(i);
      BigDecimal lineBasis = x.quantity().multiply(x.unitCost());
      BigDecimal lineLanded =
          i == request.lines().size() - 1
              ? landedTotal.subtract(allocated)
              : landedTotal
                  .multiply(lineBasis)
                  .divide(totalBasis, 6, java.math.RoundingMode.HALF_UP);
      allocated = allocated.add(lineLanded);
      dsl.insertInto(RECEIPT_LINES)
          .set(field("goods_receipt_id", Long.class), id)
          .set(field("product_id", Long.class), x.productId())
          .set(field("product_batch_id", Long.class), x.batchId())
          .set(field("product_unit_id", Long.class), x.productUnitId())
          .set(field("received_qty", BigDecimal.class), x.quantity())
          .set(field("unit_cost", BigDecimal.class), x.unitCost())
          .set(field("expiry_date", java.time.LocalDate.class), x.expiryDate())
          .set(field("landed_cost", BigDecimal.class), lineLanded)
          .execute();
      dsl.update(table("purchase_order_lines"))
          .set(
              field("received_qty", BigDecimal.class),
              field("received_qty", BigDecimal.class).add(x.quantity()))
          .where(field("purchase_order_id", Long.class).eq(order.id()))
          .and(field("product_id", Long.class).eq(x.productId()))
          .and(field("product_unit_id", Long.class).eq(x.productUnitId()))
          .execute();
    }
    return id;
  }

  @Override
  public boolean lockReceipt(Long org, Long receiptId) {
    boolean locked =
        dsl.select(field("id", Long.class))
            .from(RECEIPTS)
            .where(field("organization_id", Long.class).eq(org))
            .and(field("id", Long.class).eq(receiptId))
            .forUpdate()
            .fetchOptional()
            .isPresent();
    if (!locked) return false;
    // Lock the receipt lines too so concurrent returns of the same receipt serialize
    // before the check-then-act coverage validation in receiptCoversReturnLines.
    dsl.select(field("id", Long.class))
        .from(RECEIPT_LINES)
        .where(field("goods_receipt_id", Long.class).eq(receiptId))
        .forUpdate()
        .fetch();
    return true;
  }

  @Override
  public Optional<Long> findReceipt(Long org, Long id) {
    return dsl.select(field("id", Long.class))
        .from(RECEIPTS)
        .where(field("organization_id", Long.class).eq(org))
        .and(field("id", Long.class).eq(id))
        .fetchOptional(field("id", Long.class));
  }

  @Override
  public Optional<Long> findReceiptStore(Long org, Long id) {
    return dsl.select(field("store_id", Long.class))
        .from(RECEIPTS)
        .where(field("organization_id", Long.class).eq(org))
        .and(field("id", Long.class).eq(id))
        .fetchOptional(field("store_id", Long.class));
  }

  @Override
  public Optional<Long> findReceiptWarehouse(Long org, Long id) {
    return dsl.select(field("warehouse_id", Long.class))
        .from(RECEIPTS)
        .where(field("organization_id", Long.class).eq(org))
        .and(field("id", Long.class).eq(id))
        .fetchOptional(field("warehouse_id", Long.class));
  }

  @Override
  public Optional<BigDecimal> findReceiptInventoryUnitCost(
      Long org, Long receiptId, Long goodsReceiptLineId) {
    var unitCost = field("unit_cost", BigDecimal.class);
    var landedCost = field("landed_cost", BigDecimal.class);
    var qty = field("received_qty", BigDecimal.class);
    return dsl.select(unitCost.add(landedCost.div(qty)).as("inventory_unit_cost"))
        .from(RECEIPT_LINES)
        .join(RECEIPTS)
        .on(
            field("goods_receipt_lines.goods_receipt_id", Long.class)
                .eq(field("goods_receipts.id", Long.class)))
        .where(field("goods_receipts.organization_id", Long.class).eq(org))
        .and(field("goods_receipts.id", Long.class).eq(receiptId))
        .and(field("goods_receipt_lines.id", Long.class).eq(goodsReceiptLineId))
        .fetchOptional(field("inventory_unit_cost", BigDecimal.class));
  }

  @Override
  public boolean receiptBelongsToOrder(Long org, Long receiptId, Long orderId, Long supplierId) {
    return dsl.fetchExists(
        dsl.selectOne()
            .from(RECEIPTS)
            .where(field("organization_id", Long.class).eq(org))
            .and(field("id", Long.class).eq(receiptId))
            .and(field("purchase_order_id", Long.class).eq(orderId))
            .and(field("supplier_id", Long.class).eq(supplierId)));
  }

  @Override
  public boolean invoiceNumberExists(Long org, Long supplierId, String invoiceNo) {
    return dsl.fetchExists(
        dsl.selectOne()
            .from(INVOICES)
            .where(field("organization_id", Long.class).eq(org))
            .and(field("supplier_id", Long.class).eq(supplierId))
            .and(field("invoice_no", String.class).eq(invoiceNo)));
  }

  @Override
  public boolean receiptCoversInvoiceLines(
      Long org, Long receiptId, PurchasingDto.InvoiceRequest request) {
    if (!dsl.fetchExists(
        dsl.selectOne()
            .from(RECEIPTS)
            .where(field("organization_id", Long.class).eq(org))
            .and(field("id", Long.class).eq(receiptId)))) {
      return false;
    }

    for (var line : request.lines()) {
      var receivedField = field("coalesce(sum(received_qty), 0)", BigDecimal.class);
      var minCostField = field("min(unit_cost)", BigDecimal.class);
      var maxCostField = field("max(unit_cost)", BigDecimal.class);
      Record receipt =
          dsl.select(receivedField, minCostField, maxCostField)
              .from(RECEIPT_LINES)
              .where(field("goods_receipt_id", Long.class).eq(receiptId))
              .and(field("id", Long.class).eq(line.goodsReceiptLineId()))
              .and(field("product_id", Long.class).eq(line.productId()))
              .and(field("product_unit_id", Long.class).eq(line.productUnitId()))
              .fetchOne();
      if (receipt == null) {
        return false;
      }

      BigDecimal received = receipt.get(receivedField);
      BigDecimal alreadyInvoiced =
          dsl.select(field("coalesce(sum(quantity), 0)", BigDecimal.class))
              .from(INVOICE_LINES)
              .where(field("goods_receipt_line_id", Long.class).eq(line.goodsReceiptLineId()))
              .fetchOne(field("coalesce(sum(quantity), 0)", BigDecimal.class));
      BigDecimal minCost = receipt.get(minCostField);
      BigDecimal maxCost = receipt.get(maxCostField);
      BigDecimal invoiced = alreadyInvoiced == null ? BigDecimal.ZERO : alreadyInvoiced;
      if (received == null
          || line.quantity().add(invoiced).compareTo(received) > 0
          || minCost == null
          || maxCost == null
          || line.unitCost().compareTo(minCost) != 0
          || line.unitCost().compareTo(maxCost) != 0) {
        return false;
      }
    }
    return true;
  }

  @Override
  public boolean receiptCoversReturnLines(
      Long org, Long receiptId, PurchasingDto.ReturnRequest request) {
    if (!dsl.fetchExists(
        dsl.selectOne()
            .from(RECEIPTS)
            .where(field("organization_id", Long.class).eq(org))
            .and(field("id", Long.class).eq(receiptId))
            .and(field("supplier_id", Long.class).eq(request.supplierId())))) return false;
    for (var line : request.lines()) {
      Record receiptLine =
          dsl.select(field("received_qty", BigDecimal.class), field("unit_cost", BigDecimal.class))
              .from(RECEIPT_LINES)
              .where(field("goods_receipt_id", Long.class).eq(receiptId))
              .and(field("id", Long.class).eq(line.goodsReceiptLineId()))
              .and(field("product_id", Long.class).eq(line.productId()))
              .and(field("product_unit_id", Long.class).eq(line.productUnitId()))
              .fetchOne();
      if (receiptLine == null
          || line.unitCost().compareTo(receiptLine.get(field("unit_cost", BigDecimal.class))) != 0)
        return false;
      BigDecimal alreadyReturned =
          dsl.select(field("coalesce(sum(quantity), 0)", BigDecimal.class))
              .from(table("purchase_return_lines"))
              .where(field("goods_receipt_line_id", Long.class).eq(line.goodsReceiptLineId()))
              .fetchOne(field("coalesce(sum(quantity), 0)", BigDecimal.class));
      BigDecimal available =
          receiptLine
              .get(field("received_qty", BigDecimal.class))
              .subtract(alreadyReturned == null ? BigDecimal.ZERO : alreadyReturned);
      if (line.quantity().compareTo(available) > 0) return false;
    }
    return true;
  }

  @Override
  public Long createInvoice(
      Long org,
      PurchaseOrder order,
      Long receiptId,
      PurchasingDto.InvoiceRequest request,
      BigDecimal subtotal,
      BigDecimal tax,
      BigDecimal total) {
    Record r =
        dsl.insertInto(INVOICES)
            .set(field("organization_id", Long.class), org)
            .set(field("store_id", Long.class), order.storeId())
            .set(field("supplier_id", Long.class), request.supplierId())
            .set(field("purchase_order_id", Long.class), order.id())
            .set(field("goods_receipt_id", Long.class), receiptId)
            .set(field("invoice_no", String.class), request.invoiceNo().trim())
            .set(field("invoice_date", java.time.LocalDate.class), request.invoiceDate())
            .set(field("subtotal", BigDecimal.class), subtotal)
            .set(field("tax_amount", BigDecimal.class), tax)
            .set(field("grand_total", BigDecimal.class), total)
            .set(field("status", String.class), "UNPAID")
            .set(field("version", Long.class), 0L)
            .returning(field("id", Long.class))
            .fetchOne();
    if (r == null) throw new IllegalStateException("Purchase invoice was not created");
    Long id = r.get(field("id", Long.class));
    for (var x : request.lines())
      dsl.insertInto(INVOICE_LINES)
          .set(field("purchase_invoice_id", Long.class), id)
          .set(field("product_id", Long.class), x.productId())
          .set(field("product_unit_id", Long.class), x.productUnitId())
          .set(field("goods_receipt_line_id", Long.class), x.goodsReceiptLineId())
          .set(field("quantity", BigDecimal.class), x.quantity())
          .set(field("unit_cost", BigDecimal.class), x.unitCost())
          .set(field("tax_amount", BigDecimal.class), x.taxAmount())
          .set(field("cgst_amount", BigDecimal.class), x.cgstAmount())
          .set(field("sgst_amount", BigDecimal.class), x.sgstAmount())
          .set(field("igst_amount", BigDecimal.class), x.igstAmount())
          .set(field("cess_amount", BigDecimal.class), x.cessAmount())
          .set(
              field("net_amount", BigDecimal.class),
              x.quantity().multiply(x.unitCost()).add(x.taxAmount()))
          .execute();
    return id;
  }

  @Override
  public Optional<ReturnAmounts> findReturnAmounts(Long org, Long returnId) {
    var subtotal = field("subtotal", BigDecimal.class);
    var tax = field("tax_amount", BigDecimal.class);
    var total = field("grand_total", BigDecimal.class);
    var cgst =
        field(
            "coalesce((select sum(cgst_amount) from purchase_return_lines where purchase_return_id"
                + " = purchase_returns.id), 0)",
            BigDecimal.class);
    var sgst =
        field(
            "coalesce((select sum(sgst_amount) from purchase_return_lines where purchase_return_id"
                + " = purchase_returns.id), 0)",
            BigDecimal.class);
    var igst =
        field(
            "coalesce((select sum(igst_amount) from purchase_return_lines where purchase_return_id"
                + " = purchase_returns.id), 0)",
            BigDecimal.class);
    var cess =
        field(
            "coalesce((select sum(cess_amount) from purchase_return_lines where purchase_return_id"
                + " = purchase_returns.id), 0)",
            BigDecimal.class);
    return dsl.select(subtotal, tax, cgst, sgst, igst, cess, total)
        .from(table("purchase_returns"))
        .where(field("organization_id", Long.class).eq(org))
        .and(field("id", Long.class).eq(returnId))
        .fetchOptional(
            r ->
                new ReturnAmounts(
                    r.get(subtotal),
                    r.get(tax),
                    r.get(cgst),
                    r.get(sgst),
                    r.get(igst),
                    r.get(cess),
                    r.get(total)));
  }

  @Override
  public Long createReturn(Long org, Long storeId, PurchasingDto.ReturnRequest request) {
    BigDecimal subtotal = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    BigDecimal taxTotal = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    Long invoiceId = null;
    List<ReturnTaxSnapshot> snapshots = new ArrayList<>();
    for (var line : request.lines()) {
      // Aggregate every invoice line that covered this receipt line. With split
      // invoicing a single (receipt line, product, unit) can appear on several
      // invoice lines, so prorating against the latest one alone can exceed 1.
      var qtyField = field("coalesce(sum(quantity), 0)", BigDecimal.class);
      var taxField = field("coalesce(sum(tax_amount), 0)", BigDecimal.class);
      var cgstField = field("coalesce(sum(cgst_amount), 0)", BigDecimal.class);
      var sgstField = field("coalesce(sum(sgst_amount), 0)", BigDecimal.class);
      var igstField = field("coalesce(sum(igst_amount), 0)", BigDecimal.class);
      var cessField = field("coalesce(sum(cess_amount), 0)", BigDecimal.class);
      Record covered =
          dsl.select(
                  field("max(purchase_invoice_id)", Long.class).as("invoice_id"),
                  qtyField,
                  taxField,
                  cgstField,
                  sgstField,
                  igstField,
                  cessField)
              .from(INVOICE_LINES)
              .where(field("goods_receipt_line_id", Long.class).eq(line.goodsReceiptLineId()))
              .and(field("product_id", Long.class).eq(line.productId()))
              .and(field("product_unit_id", Long.class).eq(line.productUnitId()))
              .fetchOne();
      if (covered == null || covered.get(qtyField).signum() <= 0)
        throw new IllegalStateException("Purchase return requires a posted purchase invoice line");
      Long coveredInvoiceId = covered.get(field("invoice_id", Long.class));
      if (invoiceId == null) invoiceId = coveredInvoiceId;
      BigDecimal sourceQty = covered.get(qtyField);
      BigDecimal ratio = line.quantity().divide(sourceQty, 8, java.math.RoundingMode.HALF_UP);
      if (ratio.compareTo(BigDecimal.ONE) > 0) ratio = BigDecimal.ONE;
      BigDecimal tax =
          covered
              .get(taxField)
              .multiply(ratio)
              .setScale(2, java.math.RoundingMode.HALF_UP);
      BigDecimal cgst =
          covered
              .get(cgstField)
              .multiply(ratio)
              .setScale(2, java.math.RoundingMode.HALF_UP);
      BigDecimal sgst =
          covered
              .get(sgstField)
              .multiply(ratio)
              .setScale(2, java.math.RoundingMode.HALF_UP);
      BigDecimal igst =
          covered
              .get(igstField)
              .multiply(ratio)
              .setScale(2, java.math.RoundingMode.HALF_UP);
      BigDecimal cess =
          covered
              .get(cessField)
              .multiply(ratio)
              .setScale(2, java.math.RoundingMode.HALF_UP);
      snapshots.add(new ReturnTaxSnapshot(line, tax, cgst, sgst, igst, cess));
      subtotal =
          subtotal
              .add(line.quantity().multiply(line.unitCost()))
              .setScale(2, java.math.RoundingMode.HALF_UP);
      taxTotal = taxTotal.add(tax).setScale(2, java.math.RoundingMode.HALF_UP);
    }
    Record r =
        dsl.insertInto(table("purchase_returns"))
            .set(field("organization_id", Long.class), org)
            .set(field("store_id", Long.class), storeId)
            .set(field("supplier_id", Long.class), request.supplierId())
            .set(field("purchase_invoice_id", Long.class), invoiceId)
            .set(field("goods_receipt_id", Long.class), request.goodsReceiptId())
            .set(field("return_no", String.class), "PR-" + UUID.randomUUID())
            .set(field("status", String.class), PurchaseReturnStatus.POSTED.code())
            .set(field("subtotal", BigDecimal.class), subtotal)
            .set(field("tax_amount", BigDecimal.class), taxTotal)
            .set(
                field("grand_total", BigDecimal.class),
                subtotal.add(taxTotal).setScale(2, java.math.RoundingMode.HALF_UP))
            .returning(field("id", Long.class))
            .fetchOne();
    if (r == null) throw new IllegalStateException("Purchase return was not created");
    Long id = r.get(field("id", Long.class));
    for (var snapshot : snapshots) {
      var x = snapshot.line();
      dsl.insertInto(table("purchase_return_lines"))
          .set(field("purchase_return_id", Long.class), id)
          .set(field("goods_receipt_line_id", Long.class), x.goodsReceiptLineId())
          .set(field("product_id", Long.class), x.productId())
          .set(field("product_unit_id", Long.class), x.productUnitId())
          .set(field("product_batch_id", Long.class), x.productBatchId())
          .set(field("quantity", BigDecimal.class), x.quantity())
          .set(field("unit_cost", BigDecimal.class), x.unitCost())
          .set(
              field("amount", BigDecimal.class),
              x.quantity().multiply(x.unitCost()).setScale(2, java.math.RoundingMode.HALF_UP))
          .set(field("tax_amount", BigDecimal.class), snapshot.tax())
          .set(field("cgst_amount", BigDecimal.class), snapshot.cgst())
          .set(field("sgst_amount", BigDecimal.class), snapshot.sgst())
          .set(field("igst_amount", BigDecimal.class), snapshot.igst())
          .set(field("cess_amount", BigDecimal.class), snapshot.cess())
          .execute();
    }
    return id;
  }

  private record ReturnTaxSnapshot(
      PurchasingDto.ReturnLine line,
      BigDecimal tax,
      BigDecimal cgst,
      BigDecimal sgst,
      BigDecimal igst,
      BigDecimal cess) {}
}
