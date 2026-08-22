package com.ruledbooks.erp.purchasing.domain.model;
import java.math.BigDecimal; import java.time.LocalDate; import java.util.List;
public final class PurchasingModels { private PurchasingModels() {}
 public record Order(Long id,Long organizationId,Long storeId,Long supplierId,Long warehouseId,String orderNo,String status,Long version,LocalDate orderDate,LocalDate expectedDate,List<Line> lines) {}
 public record Line(Long id,Long orderId,Long productId,Long productUnitId,BigDecimal orderedQty,BigDecimal receivedQty,BigDecimal unitCost) {}
}
