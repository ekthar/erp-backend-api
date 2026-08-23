package com.ruledbooks.erp.purchasing.domain.repository;

import com.ruledbooks.erp.purchasing.application.dto.PurchasingDto;
import com.ruledbooks.erp.purchasing.domain.model.PurchasingModels.Order;

import java.math.BigDecimal;
import java.util.Optional;

public interface PurchasingWorkflowRepository {
    Optional<Order> lockOrder(Long organizationId, Long orderId);
    Long createReceipt(Long organizationId, Order order, PurchasingDto.ReceiveRequest request);
    Optional<Long> findReceipt(Long organizationId, Long receiptId);
    Optional<Long> findReceiptStore(Long organizationId, Long receiptId);
    Optional<Long> findReceiptWarehouse(Long organizationId, Long receiptId);
    boolean receiptBelongsToOrder(Long organizationId, Long receiptId, Long orderId, Long supplierId);
    boolean receiptCoversInvoiceLines(Long organizationId, Long receiptId, PurchasingDto.InvoiceRequest request);
    boolean receiptCoversReturnLines(Long organizationId, Long receiptId, PurchasingDto.ReturnRequest request);
    Long createInvoice(Long organizationId, Order order, Long receiptId, PurchasingDto.InvoiceRequest request,
                      BigDecimal subtotal, BigDecimal taxAmount, BigDecimal grandTotal);
    Long createReturn(Long organizationId, Long storeId, PurchasingDto.ReturnRequest request);
}
