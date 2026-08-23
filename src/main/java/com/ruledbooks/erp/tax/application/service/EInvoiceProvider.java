package com.ruledbooks.erp.tax.application.service;

import java.time.OffsetDateTime;

public interface EInvoiceProvider {
    Submission submit(Long taxDocumentId, String idempotencyKey);
    record Submission(String status, String irn, String ackNumber, OffsetDateTime ackAt, String signedQr, String responseJson, String errorMessage) {}
}
