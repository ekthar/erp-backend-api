package com.none.erp.transfer.domain.model;

import java.time.OffsetDateTime;
import java.util.List;

public class StockTransfer {

    private final Long id;
    private final Long storeId;
    private final Long toStoreId;
    private final Long fromWarehouseId;
    private final Long toWarehouseId;
    private final String transferNo;
    private final String status;
    private final OffsetDateTime shippedAt;
    private final OffsetDateTime receivedAt;
    private final Long version;
    private final OffsetDateTime createdAt;
    private final OffsetDateTime updatedAt;
    private final List<StockTransferLine> lines;

    public StockTransfer(
            Long id,
            Long storeId,
            Long toStoreId,
            Long fromWarehouseId,
            Long toWarehouseId,
            String transferNo,
            String status,
            OffsetDateTime shippedAt,
            OffsetDateTime receivedAt,
            Long version,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt,
            List<StockTransferLine> lines
    ) {
        this.id = id;
        this.storeId = storeId;
        this.toStoreId = toStoreId;
        this.fromWarehouseId = fromWarehouseId;
        this.toWarehouseId = toWarehouseId;
        this.transferNo = transferNo;
        this.status = status;
        this.shippedAt = shippedAt;
        this.receivedAt = receivedAt;
        this.version = version;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.lines = lines == null ? List.of() : List.copyOf(lines);
    }

    public Long getId() { return id; }
    public Long getStoreId() { return storeId; }
    public Long getToStoreId() { return toStoreId; }
    public Long getFromWarehouseId() { return fromWarehouseId; }
    public Long getToWarehouseId() { return toWarehouseId; }
    public String getTransferNo() { return transferNo; }
    public String getStatus() { return status; }
    public OffsetDateTime getShippedAt() { return shippedAt; }
    public OffsetDateTime getReceivedAt() { return receivedAt; }
    public Long getVersion() { return version; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    public List<StockTransferLine> getLines() { return lines; }
}
