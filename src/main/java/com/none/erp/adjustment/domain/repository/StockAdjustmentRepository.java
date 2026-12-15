package com.none.erp.adjustment.domain.repository;

import com.none.erp.adjustment.domain.model.StockAdjustment;
import com.none.erp.adjustment.domain.model.StockAdjustmentLine;

import java.util.List;
import java.util.Optional;

public interface StockAdjustmentRepository {

    Optional<StockAdjustment> findById(Long id, Long organizationId);

    List<StockAdjustment> findAll(Long organizationId, int limit, int offset);

    long count(Long organizationId);

    Optional<StockAdjustment> create(StockAdjustment adjustment);

    Optional<StockAdjustment> updateDraft(
            StockAdjustment adjustment,
            Long organizationId,
            Long expectedVersion
    );

    Optional<StockAdjustment> approve(
            Long id,
            Long organizationId,
            Long approvedBy,
            Long expectedVersion,
            java.time.OffsetDateTime approvedAt
    );

    List<StockAdjustmentLine> findLines(Long adjustmentId, Long organizationId);

    /**
     * Deletes and re-inserts the draft lines, returning the surviving rows with
     * their newly generated ids (insertion order preserved).
     */
    List<StockAdjustmentLine> replaceDraftLines(Long adjustmentId, Long organizationId, List<StockAdjustmentLine> lines);

    Long findStoreIdForWarehouse(Long warehouseId, Long organizationId);
}
