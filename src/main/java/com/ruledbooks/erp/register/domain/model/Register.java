package com.ruledbooks.erp.register.domain.model;

import com.ruledbooks.erp.store.domain.model.Store;
import java.time.OffsetDateTime;

public class Register {

    private final Long id;
    private final Long storeId;
    private final Store store; // Embedded option if loaded via join
    private final String code;
    private final String name;
    private final Long warehouseId;
    private final Long cashAccountId;
    private final Long defaultPriceListId;
    private final String deviceId;
    private final Boolean isActive;
    private final OffsetDateTime createdAt;
    private final OffsetDateTime updatedAt;

    public Register(Long id, Long storeId, Store store, String code, String name,
                    Long warehouseId, Long cashAccountId, Long defaultPriceListId,
                    String deviceId, Boolean isActive, OffsetDateTime createdAt, OffsetDateTime updatedAt) {
        this.id = id;
        this.storeId = storeId;
        this.store = store;
        this.code = code;
        this.name = name;
        this.warehouseId = warehouseId;
        this.cashAccountId = cashAccountId;
        this.defaultPriceListId = defaultPriceListId;
        this.deviceId = deviceId;
        this.isActive = isActive;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public Long getId() { return id; }
    public Long getStoreId() { return storeId; }
    public Store getStore() { return store; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public Long getWarehouseId() { return warehouseId; }
    public Long getCashAccountId() { return cashAccountId; }
    public Long getDefaultPriceListId() { return defaultPriceListId; }
    public String getDeviceId() { return deviceId; }
    public Boolean isActive() { return isActive; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
}