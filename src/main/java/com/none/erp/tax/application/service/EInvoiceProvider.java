package com.none.erp.tax.application.service;

import java.time.OffsetDateTime;

public interface EInvoiceProvider {
    /**
     * Legacy test-profile entry point retained for compatibility with the fake provider.
     */
    default Submission submit(Long taxDocumentId, String idempotencyKey) {
        throw new UnsupportedOperationException("This e-invoice provider requires a provider request");
    }

    /**
     * Submits an already validated, provider-compatible invoice payload.
     * The provider must not reconstruct financial data from untrusted client input.
     */
    default Submission submit(SubmissionRequest request) {
        return submit(request.taxDocumentId(), request.idempotencyKey());
    }

    default Submission cancel(CancellationRequest request) {
        throw new UnsupportedOperationException("This e-invoice provider does not support cancellation");
    }

    record CancellationRequest(Long taxDocumentId, String sellerGstin, String irn, String reasonCode, String remarks) {
    }

    record SubmissionRequest(
            Long taxDocumentId,
            String idempotencyKey,
            String sellerGstin,
            String payloadJson) {
    }

    record Submission(
            String status,
            String irn,
            String ackNumber,
            OffsetDateTime ackAt,
            String signedQr,
            String responseJson,
            String errorMessage) {
    }
}
