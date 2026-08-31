package com.none.erp.tax.application.service;

import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.tax.application.dto.TaxDto;
import com.none.erp.tax.domain.exception.TaxExceptions;
import com.none.erp.tax.domain.model.EInvoiceSubmission;
import com.none.erp.tax.domain.model.GstRegistration;
import com.none.erp.tax.domain.model.TaxDocument;
import com.none.erp.tax.domain.repository.EInvoiceSubmissionRepository;
import com.none.erp.tax.domain.repository.TaxDocumentRepository;
import com.none.erp.tax.domain.repository.TaxRegistrationRepository;
import com.none.erp.tax.domain.repository.TaxSaleSourceRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TaxDocumentServiceEInvoiceTest {
    private final TaxService taxService = mock(TaxService.class);
    private final TaxDocumentRepository documents = mock(TaxDocumentRepository.class);
    private final TaxRegistrationRepository registrations = mock(TaxRegistrationRepository.class);
    private final EInvoiceSubmissionRepository submissions = mock(EInvoiceSubmissionRepository.class);
    private final TaxSaleSourceRepository saleSources = mock(TaxSaleSourceRepository.class);
    private final ObjectProvider<EInvoiceProvider> providers = mock(ObjectProvider.class);
    private final EInvoicePayloadFactory payloadFactory = mock(EInvoicePayloadFactory.class);
    private final AuditLogWriter audit = mock(AuditLogWriter.class);

    @AfterEach
    void clearContext() {
        CurrentUserContext.clear();
    }

    @Test
    void returnsSubmittedRecordWithoutCallingProviderAgain() {
        CurrentUserContext.set(7L, 42L, List.of("ACCOUNTANT"), null);
        TaxDocument document = document("POSTED");
        EInvoiceSubmission submitted = submission("SUBMITTED");
        when(documents.findById(42L, 9L)).thenReturn(Optional.of(document));
        when(submissions.findByTaxDocumentId(42L, 9L)).thenReturn(Optional.of(submitted));

        TaxDto.SubmissionResponse result = new TaxDocumentService(
                taxService, documents, registrations, submissions, saleSources, providers, payloadFactory, audit)
                .submit(new TaxDto.SubmitRequest(9L, "idem-1"));

        assertThat(result.status()).isEqualTo("SUBMITTED");
        verifyNoInteractions(providers, payloadFactory);
    }

    @Test
    void submitsProviderPayloadAndPersistsAcknowledgement() {
        CurrentUserContext.set(7L, 42L, List.of("ACCOUNTANT"), null);
        TaxDocument document = document("POSTED");
        EInvoiceSubmission pending = submission("PENDING");
        OffsetDateTime ackAt = OffsetDateTime.parse("2026-08-26T10:20:30+05:30");
        EInvoiceProvider.SubmissionRequest request = new EInvoiceProvider.SubmissionRequest(9L, "idem-1", "29ABCDE1234F1Z5", "{}" );
        EInvoiceProvider.Submission result = new EInvoiceProvider.Submission("SUBMITTED", "irn-1", "123", ackAt, "qr", "{\"Success\":\"Y\"}", null);
        EInvoiceProvider provider = mock(EInvoiceProvider.class);
        EInvoiceSubmission stored = submission("SUBMITTED");

        when(documents.findById(42L, 9L)).thenReturn(Optional.of(document));
        when(submissions.findByTaxDocumentId(42L, 9L)).thenReturn(Optional.of(pending), Optional.of(pending), Optional.of(stored));
        when(submissions.claimForSubmission(eq(11L), any())).thenReturn(true);
        when(providers.getIfAvailable()).thenReturn(provider);
        when(payloadFactory.create(document, "idem-1")).thenReturn(request);
        when(provider.submit(request)).thenReturn(result);

        new TaxDocumentService(taxService, documents, registrations, submissions, saleSources, providers, payloadFactory, audit)
                .submit(new TaxDto.SubmitRequest(9L, "idem-1"));

        verify(submissions).claimForSubmission(eq(11L), any());
        verify(submissions).updateResult(11L, "SUBMITTED", "irn-1", "123", ackAt, "qr", "{\"Success\":\"Y\"}", null, 2);
    }

    @Test
    void concurrentSubmissionIsRejectedWhenAnotherRequestHoldsTheClaim() {
        CurrentUserContext.set(7L, 42L, List.of("ACCOUNTANT"), null);
        TaxDocument document = document("POSTED");
        EInvoiceSubmission pending = submission("PENDING");
        when(documents.findById(42L, 9L)).thenReturn(Optional.of(document));
        when(submissions.findByTaxDocumentId(42L, 9L)).thenReturn(Optional.of(pending));
        when(submissions.claimForSubmission(eq(11L), any())).thenReturn(false);

        assertThatThrownBy(() -> new TaxDocumentService(taxService, documents, registrations, submissions,
                saleSources, providers, payloadFactory, audit)
                .submit(new TaxDto.SubmitRequest(9L, "idem-1")))
                .isInstanceOf(TaxExceptions.InvalidDocumentState.class)
                .hasMessageContaining("already in progress");

        verifyNoInteractions(providers, payloadFactory);
        verify(submissions, never()).updateResult(any(), any(), any(), any(), any(), any(), any(), any(), anyInt());
    }

    @Test
    void payloadValidationFailureIsPersistedAsPermanentFailure() {
        CurrentUserContext.set(7L, 42L, List.of("ACCOUNTANT"), null);
        TaxDocument document = document("POSTED");
        EInvoiceSubmission pending = submission("PENDING");
        EInvoiceProvider provider = mock(EInvoiceProvider.class);
        when(documents.findById(42L, 9L)).thenReturn(Optional.of(document));
        when(submissions.findByTaxDocumentId(42L, 9L)).thenReturn(Optional.of(pending), Optional.of(pending));
        when(submissions.claimForSubmission(eq(11L), any())).thenReturn(true);
        when(providers.getIfAvailable()).thenReturn(provider);
        when(payloadFactory.create(document, "idem-1"))
                .thenThrow(new TaxExceptions.ValidationFailed("Missing customer GSTIN"));

        assertThatThrownBy(() -> new TaxDocumentService(taxService, documents, registrations, submissions,
                saleSources, providers, payloadFactory, audit)
                .submit(new TaxDto.SubmitRequest(9L, "idem-1")))
                .isInstanceOf(TaxExceptions.ValidationFailed.class);

        verify(submissions).updateResult(11L, "FAILED", null, null, null, null, null,
                "Missing customer GSTIN", 2);
        verifyNoInteractions(provider);
    }

    @Test
    void providerExceptionIsPersistedAsRetryableFailure() {
        CurrentUserContext.set(7L, 42L, List.of("ACCOUNTANT"), null);
        TaxDocument document = document("POSTED");
        EInvoiceSubmission pending = submission("PENDING");
        EInvoiceProvider provider = mock(EInvoiceProvider.class);
        EInvoiceProvider.SubmissionRequest request = new EInvoiceProvider.SubmissionRequest(9L, "idem-1", "29ABCDE1234F1Z5", "{}");
        when(documents.findById(42L, 9L)).thenReturn(Optional.of(document));
        when(submissions.findByTaxDocumentId(42L, 9L)).thenReturn(Optional.of(pending), Optional.of(pending));
        when(submissions.claimForSubmission(eq(11L), any())).thenReturn(true);
        when(providers.getIfAvailable()).thenReturn(provider);
        when(payloadFactory.create(document, "idem-1")).thenReturn(request);
        when(provider.submit(request)).thenThrow(new IllegalStateException("provider unavailable"));

        assertThatThrownBy(() -> new TaxDocumentService(taxService, documents, registrations, submissions,
                saleSources, providers, payloadFactory, audit)
                .submit(new TaxDto.SubmitRequest(9L, "idem-1")))
                .isInstanceOf(IllegalStateException.class);

        verify(submissions).updateResult(11L, "RETRYABLE_FAILURE", null, null, null, null, null,
                "E-invoice provider operation failed and may be retried", 2);
    }

    @Test
    void providerCancellationUsesTenantRegistrationGstin() {
        CurrentUserContext.set(7L, 42L, List.of("ACCOUNTANT"), null);
        TaxDocument document = document("POSTED");
        EInvoiceSubmission submitted = submission("SUBMITTED");
        EInvoiceProvider provider = mock(EInvoiceProvider.class);
        EInvoiceProvider.Submission result = new EInvoiceProvider.Submission("CANCELLED", "irn-1", null, null, null, "{\"Success\":\"Y\"}", null);
        when(submissions.findByTaxDocumentId(42L, 9L)).thenReturn(Optional.of(submitted), Optional.of(submitted));
        when(documents.findById(42L, 9L)).thenReturn(Optional.of(document));
        when(registrations.findById(42L, 12L)).thenReturn(Optional.of(new GstRegistration(12L, 42L, 3L, "29ABCDE1234F1Z5", "29", "Seller", true, 0L)));
        when(providers.getIfAvailable()).thenReturn(provider);
        when(provider.cancel(any())).thenReturn(result);

        new TaxDocumentService(taxService, documents, registrations, submissions, saleSources, providers, payloadFactory, audit)
                .cancelSubmission(9L, new TaxDto.EInvoiceCancelRequest("2", "Data entry mistake"));

        verify(provider).cancel(argThat(request -> request.taxDocumentId().equals(9L)
                && request.sellerGstin().equals("29ABCDE1234F1Z5")
                && request.irn().equals("irn-1")
                && request.reasonCode().equals("2")));
        verify(submissions).updateResult(11L, "CANCELLED", "irn-1", "ACK-9", null, "QR-9", "{\"Success\":\"Y\"}", null, 1);
    }

    private TaxDocument document(String status) {
        return new TaxDocument(9L, 42L, 3L, 77L, 99L, 12L, "29BUYER1234F1Z5", "TAX_INVOICE", "INV/2026/1", "29", null, null, status, 0L);
    }

    private EInvoiceSubmission submission(String status) {
        return new EInvoiceSubmission(11L, 9L, "idem-1", status, "SUBMITTED".equals(status) ? "irn-1" : null,
                "SUBMITTED".equals(status) ? "ACK-9" : null, null,
                "SUBMITTED".equals(status) ? "QR-9" : null,
                "SUBMITTED".equals(status) ? "{\"provider\":\"test\"}" : null, null, 1);
    }
}
