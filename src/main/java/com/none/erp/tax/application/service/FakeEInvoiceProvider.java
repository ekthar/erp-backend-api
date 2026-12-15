package com.none.erp.tax.application.service;

import com.none.erp.tax.domain.model.EInvoiceSubmissionStatus;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import java.time.OffsetDateTime;

@Component
@Profile("test")
public class FakeEInvoiceProvider implements EInvoiceProvider {
    @Override public Submission submit(Long taxDocumentId, String idempotencyKey) {
        String irn = "TEST-" + taxDocumentId + "-" + Math.abs(idempotencyKey.hashCode());
        return new Submission(EInvoiceSubmissionStatus.SUBMITTED.code(), irn, "ACK-" + taxDocumentId, OffsetDateTime.now(), "TEST-QR-" + irn, "{\"provider\":\"fake\"}", null);
    }
}
