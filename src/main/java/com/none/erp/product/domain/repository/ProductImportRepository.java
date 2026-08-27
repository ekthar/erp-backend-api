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

    boolean updateCategoryAssignment(Long id, Long organizationId, List<Integer> rowNumbers,
                                     Long categoryId, String categoryCode, String categoryName,
                                     Long subcategoryId, String subcategoryCode, String subcategoryName,
                                     long expectedPreviewVersion, String previewJson,
                                     int importableRows, int warningRows, int rejectedRows,
                                     long newPreviewVersion);

    boolean markFailed(Long id, Long organizationId, String status, OffsetDateTime completedAt);

    void saveOutcomes(Long importBatchId, Long organizationId, List<RowOutcome> outcomes);

    record RowOutcome(int rowNumber,
                      String outcomeStatus,
                      String outcomeCode,
                      Long createdProductId,
                      OffsetDateTime outcomeAt) {
    }

    record ImportRow(int rowNumber, String status, String sku, String name, String description, String productType,
                     boolean trackBatch, boolean trackSerial, boolean trackExpiry, String manualBarcode,
                     Long classificationCategoryId, Long categoryId, String categoryCode, String categoryName,
                     Long subcategoryId, String subcategoryCode, String subcategoryName, String categoryStatus,
                     String errorsJson, String warningsJson) {
    }

    record ImportBatch(Long id, Long organizationId, String filename, String fileHash, String commitToken,
                       String status, String previewJson, int totalRows, int importableRows, int warningRows,
                       int rejectedRows, int committedRows, int skippedRows, OffsetDateTime expiresAt,
                       long previewVersion) {
    }
}
