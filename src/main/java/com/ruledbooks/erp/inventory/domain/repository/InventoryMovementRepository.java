package com.ruledbooks.erp.inventory.domain.repository;

import com.ruledbooks.erp.inventory.domain.model.InventoryMovement;
import com.ruledbooks.erp.inventory.domain.model.InventoryScope;

import java.util.List;
import java.util.Optional;

public interface InventoryMovementRepository {

    Optional<InventoryMovement> findById(Long id, Long organizationId);

    Optional<InventoryMovement> findByIdempotencyKey(String idempotencyKey, Long organizationId);

    Optional<InventoryMovement> findReversalOf(Long originalMovementId, Long organizationId);

    List<InventoryMovement> findAll(
            Long warehouseId,
            Long productId,
            Long organizationId,
            int limit,
            int offset
    );

    long count(Long warehouseId, Long productId, Long organizationId);

    List<InventoryMovement> findByReference(String referenceType, Long referenceId, Long organizationId);

    InventoryMovement create(InventoryMovement movement);

    boolean warehouseExists(Long warehouseId, Long organizationId);

    boolean productExists(Long productId, Long organizationId);

    boolean productUnitBelongsToProduct(Long productUnitId, Long productId, Long organizationId);

    boolean productBatchBelongsToProduct(Long productBatchId, Long productId, Long organizationId);

    Optional<InventoryScope> findScope(
            Long warehouseId,
            Long productId,
            Long productBatchId,
            Long productUnitId,
            Long organizationId
    );

    void lockIdempotencyKey(Long organizationId, String idempotencyKey);

    void lockMovement(Long movementId, Long organizationId);
}
