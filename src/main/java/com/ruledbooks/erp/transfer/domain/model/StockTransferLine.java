package com.ruledbooks.erp.transfer.domain.model;

import java.math.BigDecimal;

public class StockTransferLine {

    private final Long id;
    private final Long transferId;
    private final Long productId;
    private final Long productBatchId;
    private final Long productUnitId;
    private final BigDecimal quantity;

    public StockTransferLine(
            Long id,
            Long transferId,
            Long productId,
            Long productBatchId,
            Long productUnitId,
            BigDecimal quantity
    ) {
        this.id = id;
        this.transferId = transferId;
        this.productId = productId;
        this.productBatchId = productBatchId;
        this.productUnitId = productUnitId;
        this.quantity = quantity;
    }

    public Long getId() { return id; }
    public Long getTransferId() { return transferId; }
    public Long getProductId() { return productId; }
    public Long getProductBatchId() { return productBatchId; }
    public Long getProductUnitId() { return productUnitId; }
    public BigDecimal getQuantity() { return quantity; }
}
