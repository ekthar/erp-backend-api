package com.none.erp.tax.domain.model;

/**
 * Provider submission audit trail for an e-invoice. Rows carry statutory tax
 * data (IRN, acknowledgement, provider response including buyer identity) and
 * MUST be retained for at least 72 months under GST record-keeping rules.
 * They are deliberately excluded from every purge/retention job.
 */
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
