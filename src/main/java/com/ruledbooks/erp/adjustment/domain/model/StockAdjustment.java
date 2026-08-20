package com.ruledbooks.erp.adjustment.domain.model;

import java.time.OffsetDateTime;
import java.util.List;

public class StockAdjustment {

    private final Long id;
    private final Long storeId;
    private final Long warehouseId;
    private final String adjustmentNo;
    private final String reason;
    private final String status;
    private final Long createdBy;
    private final Long approvedBy;
    private final Long version;
    private final OffsetDateTime createdAt;
    private final OffsetDateTime updatedAt;
    private final List<StockAdjustmentLine> lines;

    public StockAdjustment(
            Long id,
            Long storeId,
            Long warehouseId,
            String adjustmentNo,
            String reason,
            String status,
            Long createdBy,
            Long approvedBy,
            Long version,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt,
            List<StockAdjustmentLine> lines
    ) {
        this.id = id;
        this.storeId = storeId;
        this.warehouseId = warehouseId;
        this.adjustmentNo = adjustmentNo;
        this.reason = reason;
        this.status = status;
        this.createdBy = createdBy;
        this.approvedBy = approvedBy;
        this.version = version;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.lines = lines == null ? List.of() : List.copyOf(lines);
    }

    public Long getId() { return id; }
    public Long getStoreId() { return storeId; }
    public Long getWarehouseId() { return warehouseId; }
    public String getAdjustmentNo() { return adjustmentNo; }
    public String getReason() { return reason; }
    public String getStatus() { return status; }
    public Long getCreatedBy() { return createdBy; }
    public Long getApprovedBy() { return approvedBy; }
    public Long getVersion() { return version; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    public List<StockAdjustmentLine> getLines() { return lines; }
}
