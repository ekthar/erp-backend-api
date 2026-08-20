package com.ruledbooks.erp.adjustment.domain.model;

import java.math.BigDecimal;

public class StockAdjustmentLine {

    private final Long id;
    private final Long adjustmentId;
    private final Long productId;
    private final Long productBatchId;
    private final Long productUnitId;
    private final BigDecimal systemQuantity;
    private final BigDecimal countedQuantity;
    private final BigDecimal varianceQuantity;
    private final BigDecimal unitCost;

    public StockAdjustmentLine(
            Long id,
            Long adjustmentId,
            Long productId,
            Long productBatchId,
            Long productUnitId,
            BigDecimal systemQuantity,
            BigDecimal countedQuantity,
            BigDecimal varianceQuantity,
            BigDecimal unitCost
    ) {
        this.id = id;
        this.adjustmentId = adjustmentId;
        this.productId = productId;
        this.productBatchId = productBatchId;
        this.productUnitId = productUnitId;
        this.systemQuantity = systemQuantity;
        this.countedQuantity = countedQuantity;
        this.varianceQuantity = varianceQuantity;
        this.unitCost = unitCost;
    }

    public Long getId() { return id; }
    public Long getAdjustmentId() { return adjustmentId; }
    public Long getProductId() { return productId; }
    public Long getProductBatchId() { return productBatchId; }
    public Long getProductUnitId() { return productUnitId; }
    public BigDecimal getSystemQuantity() { return systemQuantity; }
    public BigDecimal getCountedQuantity() { return countedQuantity; }
    public BigDecimal getVarianceQuantity() { return varianceQuantity; }
    public BigDecimal getUnitCost() { return unitCost; }
}
