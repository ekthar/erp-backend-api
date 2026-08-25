package com.none.erp.product.domain.repository;

import java.time.OffsetDateTime;
import java.util.Optional;

public interface ProductImportRepository {
    Long createPreview(Long organizationId, Long createdBy, String filename, String fileHash, String previewJson,
                       int totalRows, int importableRows, int warningRows, int rejectedRows, OffsetDateTime createdAt);

    Optional<ImportBatch> findByIdAndOrganizationId(Long id, Long organizationId);

    boolean markCommitted(Long id, Long organizationId, int committedRows, int skippedRows, OffsetDateTime completedAt);

    boolean markFailed(Long id, Long organizationId, String status, OffsetDateTime completedAt);

    record ImportBatch(Long id, Long organizationId, String filename, String fileHash, String status,
                       String previewJson, int totalRows, int importableRows, int warningRows,
                       int rejectedRows, int committedRows, int skippedRows) {
    }
}
