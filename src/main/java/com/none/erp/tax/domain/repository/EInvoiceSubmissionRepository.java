package com.none.erp.tax.domain.repository;

import com.none.erp.tax.domain.model.EInvoiceSubmission;

import java.time.OffsetDateTime;
import java.util.Optional;

public interface EInvoiceSubmissionRepository {

    Optional<EInvoiceSubmission> findByIdempotencyKey(Long organizationId, String idempotencyKey);

    Optional<EInvoiceSubmission> findByTaxDocumentId(Long organizationId, Long taxDocumentId);

    EInvoiceSubmission create(Long organizationId, Long taxDocumentId, String idempotencyKey);

    void updateResult(Long id, String status, String irn, String ackNumber, OffsetDateTime ackAt,
                      String signedQr, String responseJson, String errorMessage, int attemptCount);

    /**
     * Atomically moves a retryable submission into SUBMITTING so concurrent
     * requests cannot both reach the provider. Rows left SUBMITTING by a crash
     * become claimable again once staleBefore passes.
     */
    boolean claimForSubmission(Long id, OffsetDateTime staleBefore);
}
