package com.jvjhs.erp.tax.domain.repository;

import com.jvjhs.erp.tax.domain.model.EInvoiceSubmission;

import java.util.Optional;

public interface EInvoiceSubmissionRepository {

    Optional<EInvoiceSubmission> findByIdempotencyKey(Long organizationId, String idempotencyKey);

    Optional<EInvoiceSubmission> findByTaxDocumentId(Long organizationId, Long taxDocumentId);

    EInvoiceSubmission create(Long organizationId, Long taxDocumentId, String idempotencyKey);

    void updateResult(Long id, String status, String irn, String ackNumber, String signedQr, String errorMessage, int attemptCount);
}
