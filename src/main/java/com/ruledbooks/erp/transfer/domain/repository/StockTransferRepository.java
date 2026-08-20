package com.ruledbooks.erp.transfer.domain.repository;

import com.ruledbooks.erp.transfer.domain.model.StockTransfer;
import com.ruledbooks.erp.transfer.domain.model.StockTransferLine;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface StockTransferRepository {

    Optional<StockTransfer> findById(Long id, Long organizationId);

    List<StockTransfer> findAll(Long organizationId, int limit, int offset);

    long count(Long organizationId);

    Optional<StockTransfer> create(StockTransfer transfer);

    Optional<StockTransfer> updateDraft(
            StockTransfer transfer,
            Long organizationId,
            Long expectedVersion
    );

    Optional<StockTransfer> markShipped(
            Long id,
            Long organizationId,
            Long expectedVersion,
            OffsetDateTime shippedAt
    );

    Optional<StockTransfer> markReceived(
            Long id,
            Long organizationId,
            Long expectedVersion,
            OffsetDateTime receivedAt
    );

    List<StockTransferLine> findLines(Long transferId, Long organizationId);

    void replaceDraftLines(Long transferId, Long organizationId, List<StockTransferLine> lines);

    Long findStoreIdForWarehouse(Long warehouseId, Long organizationId);
}
