package com.none.erp.product.application.dto;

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
            List<RowIssue> warnings
    ) {
        public boolean importable() {
            return "IMPORTABLE".equals(status) || "IMPORTABLE_WITH_WARNING".equals(status);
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
            List<DuplicateGroup> duplicateGroups
    ) {
        public PreviewResponse withImportBatchId(Long id) {
                        return new PreviewResponse(id, status, fileHash, commitToken, totalRows, importableRows, warningRows, rejectedRows, rows, duplicateGroups);

        }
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
