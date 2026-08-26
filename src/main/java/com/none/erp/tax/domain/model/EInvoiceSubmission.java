package com.none.erp.tax.domain.model;

public record EInvoiceSubmission(
        Long id,
        Long taxDocumentId,
        String idempotencyKey,
        String status,
        String irn,
        String ackNumber,
        java.time.OffsetDateTime ackAt,
        String signedQr,
        String responseJson,
        String errorMessage,
        Integer attemptCount
) {
}
