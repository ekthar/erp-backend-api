package com.ruledbooks.erp.inventory.domain.repository;

import com.ruledbooks.erp.inventory.domain.model.InventoryBalance;
import com.ruledbooks.erp.inventory.domain.model.InventoryScope;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface InventoryBalanceRepository {

    Optional<InventoryBalance> findById(Long id, Long organizationId);

    Optional<InventoryBalance> findByKey(InventoryScope scope);

    boolean warehouseExists(Long warehouseId, Long organizationId);

    List<InventoryBalance> findAll(
            Long warehouseId,
            Long productId,
            Long productBatchId,
            Long productUnitId,
            Long organizationId,
            int limit,
            int offset
    );

    long count(
            Long warehouseId,
            Long productId,
            Long productBatchId,
            Long productUnitId,
            Long organizationId
    );

    void lockScope(InventoryScope scope);

    Optional<InventoryBalance> create(InventoryBalance balance);

    Optional<InventoryBalance> applyDelta(
            InventoryBalance balance,
            BigDecimal delta,
            Long organizationId,
            Long expectedVersion,
            boolean allowNegativeStock
    );

    Optional<InventoryBalance> changeReservedQuantity(
            InventoryScope scope,
            BigDecimal delta,
            boolean allowNegativeStock
    );

    Optional<InventoryBalance> consumeReservedQuantity(
            InventoryScope scope,
            BigDecimal quantity,
            boolean allowNegativeStock
    );
}
