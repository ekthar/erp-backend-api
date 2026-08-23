package com.ruledbooks.erp.tax.application.service;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import java.time.OffsetDateTime;

@Component
@Profile("test")
public class FakeEInvoiceProvider implements EInvoiceProvider {
    @Override public Submission submit(Long taxDocumentId, String idempotencyKey) {
        String irn = "TEST-" + taxDocumentId + "-" + Math.abs(idempotencyKey.hashCode());
        return new Submission("SUBMITTED", irn, "ACK-" + taxDocumentId, OffsetDateTime.now(), "TEST-QR-" + irn, "{\"provider\":\"fake\"}", null);
    }
}
