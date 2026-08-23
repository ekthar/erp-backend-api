package com.ruledbooks.erp.purchasing.application.dto;
import jakarta.validation.Valid; import jakarta.validation.constraints.*; import java.math.BigDecimal; import java.time.LocalDate; import java.util.List;
public final class PurchasingDto { private PurchasingDto() {}
 public record CreateOrderRequest(@NotNull Long storeId,@NotNull Long supplierId,@NotNull Long warehouseId,@NotNull LocalDate orderDate,LocalDate expectedDate,@NotEmpty @Valid List<OrderLine> lines) {}
 public record OrderLine(@NotNull Long productId,@NotNull Long productUnitId,@NotNull @DecimalMin("0.000001") BigDecimal quantity,@NotNull @DecimalMin("0.00") BigDecimal unitCost) {}
 public record OrderResponse(Long id,Long storeId,Long supplierId,Long warehouseId,String orderNo,String status,Long version,List<OrderLineResponse> lines) {}
 public record OrderLineResponse(Long id,Long productId,Long productUnitId,BigDecimal orderedQty,BigDecimal receivedQty,BigDecimal unitCost) {}
 public record ReceiveRequest(@NotNull Long warehouseId,@NotEmpty @Valid List<ReceiptLine> lines) {}
 public record ReceiptLine(@NotNull Long productId,@NotNull Long productUnitId,Long batchId,@NotNull @DecimalMin("0.000001") BigDecimal quantity,@NotNull @DecimalMin("0.00") BigDecimal unitCost,LocalDate expiryDate) {}
 public record InvoiceRequest(@NotNull Long supplierId,@NotNull String invoiceNo,@NotNull LocalDate invoiceDate,@NotEmpty @Valid List<InvoiceLine> lines) {}
  public record InvoiceLine(@NotNull Long productId,@NotNull Long productUnitId,@NotNull @DecimalMin("0.000001") BigDecimal quantity,@NotNull @DecimalMin("0.00") BigDecimal unitCost,@NotNull @DecimalMin("0.00") BigDecimal taxAmount,BigDecimal cgstAmount,BigDecimal sgstAmount,BigDecimal igstAmount,BigDecimal cessAmount) { public InvoiceLine(Long productId,Long productUnitId,BigDecimal quantity,BigDecimal unitCost,BigDecimal taxAmount){this(productId,productUnitId,quantity,unitCost,taxAmount,BigDecimal.ZERO,BigDecimal.ZERO,BigDecimal.ZERO,BigDecimal.ZERO);} }
 public record ReturnRequest(@NotNull Long goodsReceiptId,@NotNull Long supplierId,@NotEmpty @Valid List<ReturnLine> lines) {}
 public record ReturnLine(@NotNull Long goodsReceiptLineId,@NotNull Long productId,@NotNull Long productUnitId,Long productBatchId,@NotNull @DecimalMin("0.000001") BigDecimal quantity,@NotNull @DecimalMin("0.00") BigDecimal unitCost) {}

}
