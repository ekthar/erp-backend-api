package com.none.erp.purchasing.application.dto;

import com.none.erp.shared.infrastructure.validation.Exists;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public final class PurchasingDto {

    private PurchasingDto() {
    }

    public record CreateOrderRequest(
            @NotNull @Exists(table = "stores") Long storeId,
            @NotNull @Exists(table = "parties") Long supplierId,
            @NotNull @Exists(table = "warehouses", organizationScoped = false) Long warehouseId,
            @NotNull LocalDate orderDate,
            LocalDate expectedDate,
            @NotEmpty @Valid List<OrderLine> lines) {
    }

    public record OrderLine(
            @NotNull @Exists(table = "products") Long productId,
            @NotNull @Exists(table = "product_units", organizationScoped = false) Long productUnitId,
            @NotNull @DecimalMin("0.000001") BigDecimal quantity,
            @NotNull @DecimalMin("0.00") BigDecimal unitCost) {
    }

    public record OrderResponse(
            Long id,
            Long storeId,
            Long supplierId,
            Long warehouseId,
            String orderNo,
            String status,
            Long version,
            List<OrderLineResponse> lines) {
    }

    public record OrderLineResponse(
            Long id,
            Long productId,
            Long productUnitId,
            BigDecimal orderedQty,
            BigDecimal receivedQty,
            BigDecimal unitCost) {
    }

    public record ReceiveRequest(
            @NotNull Long warehouseId,
            @NotEmpty @Valid List<ReceiptLine> lines,
            boolean overReceiptApproved,
            @Size(max = 500) String overReceiptReason,
            @DecimalMin("0.00") BigDecimal landedCostTotal,
            String landedCostTaxTreatment) {

        public ReceiveRequest(Long warehouseId, List<ReceiptLine> lines) {
            this(warehouseId, lines, false, null, BigDecimal.ZERO, "INVENTORY_COST");
        }
    }

    public record ReceiptLine(
            @NotNull Long productId,
            @NotNull Long productUnitId,
            Long batchId,
            @NotNull @DecimalMin("0.000001") BigDecimal quantity,
            @NotNull @DecimalMin("0.00") BigDecimal unitCost,
            LocalDate expiryDate,
            BigDecimal landedCost) {

        public ReceiptLine(
                Long productId,
                Long productUnitId,
                Long batchId,
                BigDecimal quantity,
                BigDecimal unitCost,
                LocalDate expiryDate) {
            this(productId, productUnitId, batchId, quantity, unitCost, expiryDate, BigDecimal.ZERO);
        }
    }

    public record InvoiceRequest(
            @NotNull Long supplierId,
            @NotNull String invoiceNo,
            @NotNull LocalDate invoiceDate,
            @NotEmpty @Valid List<InvoiceLine> lines) {
    }

    public record InvoiceLine(
            @NotNull Long productId,
            @NotNull Long productUnitId,
            @NotNull @DecimalMin("0.000001") BigDecimal quantity,
            @NotNull @DecimalMin("0.00") BigDecimal unitCost,
            @NotNull @DecimalMin("0.00") BigDecimal taxAmount,
            BigDecimal cgstAmount,
            BigDecimal sgstAmount,
            BigDecimal igstAmount,
            BigDecimal cessAmount,
            Long goodsReceiptLineId) {

        public InvoiceLine(
                Long productId,
                Long productUnitId,
                BigDecimal quantity,
                BigDecimal unitCost,
                BigDecimal taxAmount) {
            this(productId, productUnitId, quantity, unitCost, taxAmount,
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, null);
        }

        public InvoiceLine(
                Long productId,
                Long productUnitId,
                BigDecimal quantity,
                BigDecimal unitCost,
                BigDecimal taxAmount,
                BigDecimal cgstAmount,
                BigDecimal sgstAmount,
                BigDecimal igstAmount,
                BigDecimal cessAmount) {
            this(productId, productUnitId, quantity, unitCost, taxAmount,
                    cgstAmount, sgstAmount, igstAmount, cessAmount, null);
        }
    }

    public record ReturnRequest(
            @NotNull Long goodsReceiptId,
            @NotNull Long supplierId,
            @NotEmpty @Valid List<ReturnLine> lines) {
    }

    public record ReturnLine(
            @NotNull Long goodsReceiptLineId,
            @NotNull Long productId,
            @NotNull Long productUnitId,
            Long productBatchId,
            @NotNull @DecimalMin("0.000001") BigDecimal quantity,
            @NotNull @DecimalMin("0.00") BigDecimal unitCost) {
    }

    // ---- EPIC-10 read surface -------------------------------------------------

    public record ReceiptResponse(
            Long id,
            Long storeId,
            Long warehouseId,
            Long supplierId,
            Long purchaseOrderId,
            String receiptNo,
            String status,
            BigDecimal landedCostTotal,
            OffsetDateTime receivedAt,
            long lineCount) {
    }

    public record InvoiceResponse(
            Long id,
            Long storeId,
            Long supplierId,
            String invoiceNo,
            LocalDate invoiceDate,
            LocalDate dueDate,
            BigDecimal subtotal,
            BigDecimal taxAmount,
            BigDecimal grandTotal,
            String status,
            long lineCount) {
    }

    public record ReturnResponse(
            Long id,
            Long storeId,
            Long supplierId,
            String returnNo,
            String status,
            BigDecimal subtotal,
            BigDecimal taxAmount,
            BigDecimal grandTotal,
            OffsetDateTime returnedAt,
            long lineCount) {
    }

    public record PayableDocument(
            Long id,
            String documentType,
            Long documentId,
            BigDecimal debit,
            BigDecimal credit,
            BigDecimal balance,
            LocalDate dueDate) {
    }

    public record PayableBalanceResponse(
            Long supplierId,
            BigDecimal balance,
            List<PayableDocument> documents) {
    }

    public record ReceiptRow(
            Long id,
            Long storeId,
            Long warehouseId,
            Long supplierId,
            Long purchaseOrderId,
            String receiptNo,
            String status,
            BigDecimal landedCostTotal,
            OffsetDateTime receivedAt,
            long lineCount) {
    }

    public record InvoiceRow(
            Long id,
            Long storeId,
            Long supplierId,
            String invoiceNo,
            LocalDate invoiceDate,
            LocalDate dueDate,
            BigDecimal subtotal,
            BigDecimal taxAmount,
            BigDecimal grandTotal,
            String status,
            long lineCount) {
    }
}
