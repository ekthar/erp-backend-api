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

    /**
     * Server-side filtered, sorted, paginated query over the persisted import rows
     * ({@code product_import_rows}) instead of the serialized preview blob. The
     * duplicate groups and aggregate counters are computed in SQL over the same
     * filtered set, so the result is consistent regardless of import size.
     *
     * @param importBatchId batch whose rows are queried (already verified to belong
     *                      to {@code organizationId} by the caller)
     * @param organizationId tenant scope joined against product_import_batches
     * @param status       case-insensitive "contains" filter on the row status, or null
     * @param sku          case-insensitive "contains" filter on the SKU, or null
     * @param name         case-insensitive "contains" filter on the name, or null
     * @param categoryStatus case-insensitive "contains" filter on category_status, or null
     * @param sortBy       column to sort by (rowNumber/sku/name/status/categoryStatus/categoryName/subcategoryName)
     * @param descending   true for DESC ordering (nulls first), false/null-safe for ASC (nulls last)
     * @param offset       zero-based row offset
     * @param limit        maximum number of rows to return
     */
    RowPage queryRows(Long importBatchId, Long organizationId, String status, String sku, String name,
                      String categoryStatus, String sortBy, boolean descending, long offset, int limit);

    /** One persisted import row with its validation issues, read from product_import_rows. */
    record QueryRow(int rowNumber, String status, String sku, String name, String description, String productType,
                    boolean trackBatch, boolean trackSerial, boolean trackExpiry, String manualBarcode,
                    Long classificationCategoryId, Long categoryId, String categoryCode, String categoryName,
                    Long subcategoryId, String subcategoryCode, String subcategoryName, String categoryStatus,
                    List<RowIssue> errors, List<RowIssue> warnings) {
    }

    /** Validation issue attached to a queried row. */
    record RowIssue(int rowNumber, String column, String code, String message) {
    }

    /** SQL-computed group of rows sharing a duplicated normalized value. */
    record DuplicateGroup(String type, String normalizedValue, List<Integer> rowNumbers) {
    }

    /** Aggregate result of {@link #queryRows}: one page plus filtered totals and duplicate groups. */
    record RowPage(List<QueryRow> rows, long totalRows, long importableRows, long warningRows,
                   List<DuplicateGroup> duplicateGroups) {
    }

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
