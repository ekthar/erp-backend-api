package com.none.erp.tax.domain.model;

public record EInvoiceSubmission(
        Long id,
        Long taxDocumentId,
        String idempotencyKey,
        String status,
        String irn,
        String ackNumber,
        String signedQr,
        String errorMessage,
        Integer attemptCount
) {
}
