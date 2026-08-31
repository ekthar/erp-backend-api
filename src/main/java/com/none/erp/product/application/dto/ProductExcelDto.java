package com.none.erp.product.application.dto;

import com.none.erp.product.domain.model.CategoryResolutionStatus;
import com.none.erp.product.domain.model.ImportRowStatus;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public final class ProductExcelDto {
    private ProductExcelDto() {
    }

    public record RowIssue(
            int rowNumber,
            String column,
            String code,
            String message
    ) {
    }

    public record RowResult(
            int rowNumber,
            String status,
            String sku,
            String name,
            String description,
            String productType,
            Boolean trackBatch,
            Boolean trackSerial,
            Boolean trackExpiry,
            String manualBarcode,
            List<RowIssue> errors,
            List<RowIssue> warnings,
            Long classificationCategoryId,
            Long categoryId,
            String categoryCode,
            String categoryName,
            Long subcategoryId,
            String subcategoryCode,
            String subcategoryName,
            String categoryStatus
    ) {
        public RowResult(int rowNumber, String status, String sku, String name, String description,
                         String productType, Boolean trackBatch, Boolean trackSerial, Boolean trackExpiry,
                         String manualBarcode, List<RowIssue> errors, List<RowIssue> warnings) {
            this(rowNumber, status, sku, name, description, productType, trackBatch, trackSerial, trackExpiry,
                    manualBarcode, errors, warnings, null, null, null, null, null, null, null,
                    CategoryResolutionStatus.MISSING.code());
        }

        public boolean importable() {
            return ImportRowStatus.IMPORTABLE.code().equals(status)
                    || ImportRowStatus.IMPORTABLE_WITH_WARNING.code().equals(status);
        }
    }

    public record DuplicateGroup(
            String type,
            String normalizedValue,
            List<Integer> rowNumbers
    ) {
    }

    public record PreviewResponse(
            Long importBatchId,
            String status,
            String fileHash,
            String commitToken,
            int totalRows,
            int importableRows,
            int warningRows,
            int rejectedRows,
            List<RowResult> rows,
            List<DuplicateGroup> duplicateGroups,
            long previewVersion
    ) {
        public PreviewResponse(Long importBatchId, String status, String fileHash, String commitToken,
                               int totalRows, int importableRows, int warningRows, int rejectedRows,
                               List<RowResult> rows, List<DuplicateGroup> duplicateGroups) {
            this(importBatchId, status, fileHash, commitToken, totalRows, importableRows, warningRows,
                    rejectedRows, rows, duplicateGroups, 0L);
        }

        public PreviewResponse withImportBatchId(Long id) {
            return new PreviewResponse(id, status, fileHash, commitToken, totalRows, importableRows, warningRows, rejectedRows, rows, duplicateGroups, previewVersion);
        }

        public PreviewResponse withPreviewVersion(long version) {
            return new PreviewResponse(importBatchId, status, fileHash, commitToken, totalRows, importableRows, warningRows, rejectedRows, rows, duplicateGroups, version);
        }

        public PreviewResponse withoutCommitToken() {
            return new PreviewResponse(importBatchId, status, fileHash, null, totalRows, importableRows, warningRows, rejectedRows, rows, duplicateGroups, previewVersion);
        }
    }

    public record BulkCategoryAssignmentRequest(
            @NotEmpty(message = "At least one row number is required") List<Integer> rowNumbers,
            Long categoryId,
            Long subcategoryId,
            long expectedPreviewVersion
    ) {
    }

    public record PreviewQuery(
            int page,
            int size,
            String status,
            String sku,
            String name,
            String categoryStatus,
            String sortBy,
            String direction
    ) {
    }

    public record CommitResponse(
            Long importBatchId,
            String status,
            int committedRows,
            int skippedRows,
            String message
    ) {
    }
}
