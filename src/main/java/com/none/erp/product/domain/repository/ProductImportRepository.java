package com.none.erp.product.domain.repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface ProductImportRepository {
    Long createPreview(Long organizationId, Long createdBy, String filename, String fileHash, String commitToken,
                       String previewJson, int totalRows, int importableRows, int warningRows, int rejectedRows,
                       OffsetDateTime createdAt, OffsetDateTime expiresAt);

    void saveRows(Long importBatchId, List<ImportRow> rows);

    Optional<ImportBatch> findByIdAndOrganizationId(Long id, Long organizationId);

    boolean markCommitted(Long id, Long organizationId, int committedRows, int skippedRows, OffsetDateTime completedAt);

    boolean markFailed(Long id, Long organizationId, String status, OffsetDateTime completedAt);

    record ImportRow(int rowNumber, String status, String sku, String name, String description, String productType,
                     boolean trackBatch, boolean trackSerial, boolean trackExpiry, String manualBarcode,
                     String errorsJson, String warningsJson) {
    }

    record ImportBatch(Long id, Long organizationId, String filename, String fileHash, String commitToken,
                       String status, String previewJson, int totalRows, int importableRows, int warningRows,
                       int rejectedRows, int committedRows, int skippedRows, OffsetDateTime expiresAt) {
    }
}
