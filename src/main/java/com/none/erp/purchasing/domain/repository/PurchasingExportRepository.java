package com.none.erp.purchasing.domain.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface PurchasingExportRepository {
    List<PurchaseOrderExportRow> findPurchaseOrders(Long organizationId, Long storeId, Long supplierId, String status);

    List<GoodsReceiptExportRow> findGoodsReceipts(Long organizationId, Long storeId, Long supplierId, String status);

    List<PurchaseInvoiceExportRow> findPurchaseInvoices(Long organizationId, Long storeId, Long supplierId, String status);

    List<PurchaseReturnExportRow> findPurchaseReturns(Long organizationId, Long storeId, Long supplierId, String status);

    record GoodsReceiptExportRow(Long receiptId, Long storeId, Long warehouseId, Long supplierId, Long purchaseOrderId,
                                  String receiptNo, java.time.OffsetDateTime receivedAt, String status, Long lineId,
                                  Long productId, Long batchId, Long productUnitId, BigDecimal receivedQty,
                                  BigDecimal unitCost, LocalDate expiryDate, BigDecimal landedCost) {
    }

    record PurchaseInvoiceExportRow(Long invoiceId, Long storeId, Long supplierId, String invoiceNo, LocalDate invoiceDate,
                                    LocalDate dueDate, BigDecimal subtotal, BigDecimal taxAmount, BigDecimal grandTotal,
                                    String status, Long lineId, Long productId, Long batchId, BigDecimal quantity,
                                    BigDecimal unitCost, BigDecimal discountAmount, BigDecimal lineTaxAmount,
                                    BigDecimal netAmount) {
    }

    record PurchaseReturnExportRow(Long returnId, Long storeId, Long supplierId, Long invoiceId, Long receiptId,
                                   String returnNo, String status, BigDecimal subtotal, BigDecimal taxAmount,
                                   BigDecimal grandTotal, java.time.OffsetDateTime createdAt, Long lineId,
                                   Long receiptLineId, Long productId, Long batchId, BigDecimal quantity,
                                   BigDecimal unitCost, BigDecimal amount) {
    }

    record PurchaseOrderExportRow(
            Long orderId,
            Long storeId,
            Long supplierId,
            Long warehouseId,
            String orderNo,
            LocalDate orderDate,
            LocalDate expectedDate,
            String status,
            Long version,
            Long lineId,
            Long productId,
            Long productUnitId,
            BigDecimal orderedQty,
            BigDecimal receivedQty,
            BigDecimal unitCost
    ) {
    }
}
