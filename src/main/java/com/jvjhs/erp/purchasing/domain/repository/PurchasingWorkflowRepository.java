package com.jvjhs.erp.purchasing.domain.repository;

import com.jvjhs.erp.purchasing.application.dto.PurchasingDto;
import com.jvjhs.erp.purchasing.domain.model.PurchasingModels.Order;

import java.math.BigDecimal;
import java.util.Optional;

public interface PurchasingWorkflowRepository {
    Optional<Order> lockOrder(Long organizationId, Long orderId);
    Long createReceipt(Long organizationId, Order order, PurchasingDto.ReceiveRequest request, boolean overReceiptApproved, Long approvedBy, String overReceiptReason);
    Optional<Long> findReceipt(Long organizationId, Long receiptId);
    Optional<Long> findReceiptStore(Long organizationId, Long receiptId);
    Optional<Long> findReceiptWarehouse(Long organizationId, Long receiptId);
    Optional<BigDecimal> findReceiptInventoryUnitCost(Long organizationId, Long receiptId, Long goodsReceiptLineId);
    boolean receiptBelongsToOrder(Long organizationId, Long receiptId, Long orderId, Long supplierId);
    boolean invoiceNumberExists(Long organizationId, Long supplierId, String invoiceNo);
    boolean receiptCoversInvoiceLines(Long organizationId, Long receiptId, PurchasingDto.InvoiceRequest request);
    boolean receiptCoversReturnLines(Long organizationId, Long receiptId, PurchasingDto.ReturnRequest request);
    Long createInvoice(Long organizationId, Order order, Long receiptId, PurchasingDto.InvoiceRequest request,
                      BigDecimal subtotal, BigDecimal taxAmount, BigDecimal grandTotal);
    Optional<ReturnAmounts> findReturnAmounts(Long organizationId, Long returnId);
    Long createReturn(Long organizationId, Long storeId, PurchasingDto.ReturnRequest request);
    record ReturnAmounts(BigDecimal subtotal, BigDecimal tax, BigDecimal cgst, BigDecimal sgst, BigDecimal igst, BigDecimal cess, BigDecimal total) {}
}
