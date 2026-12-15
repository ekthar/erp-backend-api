package com.none.erp.tax.application.service;

import com.none.erp.sale.domain.model.SaleStatus;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.tax.application.dto.TaxDto;
import com.none.erp.tax.domain.exception.TaxExceptions;
import com.none.erp.tax.domain.model.EInvoiceSubmission;
import com.none.erp.tax.domain.model.EInvoiceSubmissionStatus;
import com.none.erp.tax.domain.model.TaxDocument;
import com.none.erp.tax.domain.model.TaxDocumentStatus;
import com.none.erp.tax.domain.repository.EInvoiceSubmissionRepository;
import com.none.erp.tax.domain.repository.TaxDocumentRepository;
import com.none.erp.tax.domain.repository.TaxRegistrationRepository;
import com.none.erp.tax.domain.repository.TaxSaleSourceRepository;
import com.none.erp.tax.domain.repository.TaxSaleSourceRepository.SaleSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.Optional;

import com.none.erp.shared.domain.type.ActionType;

@Service
public class TaxDocumentService {

    private final TaxService taxService;
    private final TaxDocumentRepository documentRepository;
    private final TaxRegistrationRepository registrationRepository;
    private final EInvoiceSubmissionRepository submissionRepository;
    private final TaxSaleSourceRepository saleSourceRepository;
    private final ObjectProvider<EInvoiceProvider> provider;
    private final EInvoicePayloadFactory payloadFactory;
    private final AuditLogWriter audit;

    public TaxDocumentService(TaxService taxService,
                              TaxDocumentRepository documentRepository,
                              TaxRegistrationRepository registrationRepository,
                              EInvoiceSubmissionRepository submissionRepository,
                              TaxSaleSourceRepository saleSourceRepository,
                              ObjectProvider<EInvoiceProvider> provider,
                              EInvoicePayloadFactory payloadFactory,
                              AuditLogWriter audit) {
        this.taxService = taxService;
        this.documentRepository = documentRepository;
        this.registrationRepository = registrationRepository;
        this.submissionRepository = submissionRepository;
        this.saleSourceRepository = saleSourceRepository;
        this.provider = provider;
        this.payloadFactory = payloadFactory;
        this.audit = audit;
    }

    @Transactional
    public TaxDto.DocumentResponse create(TaxDto.DocumentCreateRequest request) {
        Long org = org();

        SaleSource sale = saleSourceRepository.findSaleSource(org, request.saleId())
                .orElseThrow(() -> new TaxExceptions.ValidationFailed("Sale not found: " + request.saleId()));
        if (SaleStatus.fromCode(sale.status()) != SaleStatus.COMPLETED) {
            throw new TaxExceptions.InvalidDocumentState("A tax document can only be created for a completed sale");
        }

        Long storeId = sale.storeId();
        String stateCode = registrationRepository.findActiveStateCode(org, storeId, request.registrationId())
                .orElseThrow(() -> new TaxExceptions.RegistrationNotFound(
                        "GST registration is not active for this organization and store"));

        if (documentRepository.existsBySaleId(org, request.saleId())) {
            throw new TaxExceptions.DocumentAlreadyExists(request.saleId());
        }

        TaxDto.CalculateResponse calculation = taxService.calculate(new TaxDto.CalculateRequest(
                stateCode,
                request.placeOfSupplyState(),
                false,
                request.lines().stream()
                        .map(line -> new TaxDto.Line(
                                line.productId(), line.hsnSac(), line.categoryCode(),
                                line.taxableAmount(), line.gstRate(), line.cessRate()))
                        .toList()));

        String invoiceNumber = documentRepository.nextInvoiceNumber(
                org, storeId, request.registrationId(), sale.businessDate());

        // The existsBySaleId check above narrows the common case, but only the
        // uk_tax_documents_sale_active unique index can settle the check-then-act race
        // between two concurrent creates for the same sale; surface it as the module's
        // conflict exception.
        TaxDocument document;
        try {
            document = documentRepository.create(
                    org, storeId, sale.customerId(), request.saleId(),
                    request.registrationId(), request.customerGstin(),
                    "TAX_INVOICE", invoiceNumber,
                    request.placeOfSupplyState().trim().toUpperCase(Locale.ROOT),
                    calculation.taxableAmount(), calculation.totalTax());
        } catch (DataAccessException exception) {
            if (isUniqueViolation(exception)) {
                throw new TaxExceptions.DocumentAlreadyExists(request.saleId());
            }
            throw exception;
        }

        documentRepository.createLines(document.id(), calculation.lines());
        documentRepository.writeEvent(document.id(), "CREATED", null, null, "Tax document generated");
        audit.write(org, user(), "TAX_DOCUMENT", document.id(), ActionType.CREATE.name(), null, invoiceNumber);

        return mapDocument(document);
    }

    @Transactional
    public TaxDto.DocumentResponse revise(Long id, TaxDto.RevisionRequest request) {
        Long org = org();
        TaxDocument doc = documentRepository.findById(org, id)
                .orElseThrow(() -> new TaxExceptions.DocumentNotFound(id));
        if (!TaxDocumentStatus.GENERATED.code().equals(doc.status())) {
            throw new TaxExceptions.InvalidDocumentState("Only generated tax documents can be revised");
        }

        String stateCode = registrationRepository.findActiveStateCodeByStore(org, doc.storeId())
                .orElseThrow(() -> new TaxExceptions.RegistrationNotFound(
                        "No active GST registration is available for this document"));

        TaxDto.CalculateResponse calculation = taxService.calculate(new TaxDto.CalculateRequest(
                stateCode,
                doc.placeOfSupplyState(),
                false,
                request.lines().stream()
                        .map(line -> new TaxDto.Line(
                                line.productId(), line.hsnSac(), line.categoryCode(),
                                line.taxableAmount(), line.gstRate(), line.cessRate()))
                        .toList()));

        if (!documentRepository.updateTotals(org, id, calculation.taxableAmount(), calculation.totalTax(), request.expectedVersion())) {
            throw new TaxExceptions.VersionConflict("Tax document");
        }

        documentRepository.replaceLines(id, calculation.lines());
        documentRepository.writeEvent(id, "REVISED", null, null, "Tax document revised");

        return documentRepository.findById(org, id).map(this::mapDocument).orElseThrow();
    }

    @Transactional
    public TaxDto.DocumentResponse post(Long id, Long expectedVersion) {
        Long org = org();
        if (!documentRepository.updateStatus(org, id, TaxDocumentStatus.POSTED.code(), expectedVersion)) {
            throw new TaxExceptions.VersionConflict("Tax document");
        }
        documentRepository.writeEvent(id, "POST", null, null, "POST");
        return documentRepository.findById(org, id).map(this::mapDocument).orElseThrow();
    }

    @Transactional
    public TaxDto.DocumentResponse cancel(Long id, TaxDto.CancelRequest request) {
        Long org = org();
        if (!documentRepository.updateStatus(org, id, TaxDocumentStatus.CANCELLED.code(), request.expectedVersion())) {
            throw new TaxExceptions.VersionConflict("Tax document");
        }
        documentRepository.writeEvent(id, "CANCEL:" + request.reason(), null, null, "CANCEL:" + request.reason());
        return documentRepository.findById(org, id).map(this::mapDocument).orElseThrow();
    }

    @Transactional
    public TaxDto.SubmissionResponse submit(TaxDto.SubmitRequest request) {
        Long org = org();
        TaxDocument doc = documentRepository.findById(org, request.taxDocumentId())
                .orElseThrow(() -> new TaxExceptions.DocumentNotFound(request.taxDocumentId()));
        if (!TaxDocumentStatus.POSTED.code().equals(doc.status())) {
            throw new TaxExceptions.InvalidDocumentState("Only posted tax documents can be submitted for e-invoicing");
        }

        Optional<EInvoiceSubmission> existing = submissionRepository.findByTaxDocumentId(org, request.taxDocumentId());
        if (existing.isPresent()) {
            EInvoiceSubmission submission = existing.get();
            if (!request.idempotencyKey().equals(submission.idempotencyKey())) {
                throw new TaxExceptions.SubmissionExists(request.idempotencyKey());
            }
            if (EInvoiceSubmissionStatus.SUBMITTED.code().equals(submission.status())
                    || EInvoiceSubmissionStatus.CANCELLED.code().equals(submission.status())) {
                return mapSubmission(submission);
            }
            if (EInvoiceSubmissionStatus.FAILED.code().equals(submission.status())) {
                throw new TaxExceptions.InvalidDocumentState("A permanently failed e-invoice submission cannot be retried");
            }
        } else {
            submissionRepository.create(org, request.taxDocumentId(), request.idempotencyKey());
        }

        // Atomic claim: concurrent same-key requests cannot both reach the
        // provider. A SUBMITTING row stranded by a crash becomes claimable
        // again after the stale window.
        if (!submissionRepository.claimForSubmission(
                submissionRepository.findByTaxDocumentId(org, request.taxDocumentId())
                        .orElseThrow(() -> new TaxExceptions.DocumentNotFound(request.taxDocumentId())).id(),
                OffsetDateTime.now().minusMinutes(10))) {
            throw new TaxExceptions.InvalidDocumentState("E-invoice submission is already in progress");
        }

        EInvoiceSubmission claimed = submissionRepository.findByTaxDocumentId(org, request.taxDocumentId()).orElseThrow();
        int attempts = claimed.attemptCount() == null ? 1 : claimed.attemptCount() + 1;
        EInvoiceProvider p = provider.getIfAvailable();
        if (p == null) {
            submissionRepository.updateResult(claimed.id(), EInvoiceSubmissionStatus.RETRYABLE_FAILURE.code(), null, null, null, null, null,
                    "No e-invoice provider is configured", attempts);
            throw new TaxExceptions.ProviderNotConfigured();
        }

        try {
            EInvoiceProvider.SubmissionRequest providerRequest = payloadFactory.create(doc, request.idempotencyKey());
            EInvoiceProvider.Submission result = p.submit(providerRequest);
            submissionRepository.updateResult(claimed.id(), result.status(), result.irn(), result.ackNumber(), result.ackAt(),
                    result.signedQr(), result.responseJson(), result.errorMessage(), attempts);
        } catch (TaxExceptions.ValidationFailed exception) {
            submissionRepository.updateResult(claimed.id(), EInvoiceSubmissionStatus.FAILED.code(), null, null, null, null, null,
                    exception.getMessage(), attempts);
            throw exception;
        } catch (RuntimeException exception) {
            submissionRepository.updateResult(claimed.id(), EInvoiceSubmissionStatus.RETRYABLE_FAILURE.code(), null, null, null, null, null,
                    "E-invoice provider operation failed and may be retried", attempts);
            throw exception;
        }

        return submissionRepository.findByTaxDocumentId(org, request.taxDocumentId())
                .map(this::mapSubmission)
                .orElseThrow();
    }

    @Transactional
    public TaxDto.SubmissionResponse retry(TaxDto.SubmitRequest request) {
        return submit(request);
    }

    @Transactional
    public TaxDto.SubmissionResponse cancelSubmission(Long taxDocumentId, TaxDto.EInvoiceCancelRequest request) {
        Long org = org();
        EInvoiceSubmission sub = submissionRepository.findByTaxDocumentId(org, taxDocumentId)
                .orElseThrow(() -> new TaxExceptions.DocumentNotFound(taxDocumentId));
        if (EInvoiceSubmissionStatus.SUBMITTED.code().equals(sub.status())) {
            if (sub.irn() == null || sub.irn().isBlank()) {
                throw new TaxExceptions.InvalidDocumentState("A submitted e-invoice is missing its IRN");
            }
            EInvoiceProvider p = provider.getIfAvailable();
            if (p == null) throw new TaxExceptions.ProviderNotConfigured();
            TaxDocument document = documentRepository.findById(org, taxDocumentId)
                    .orElseThrow(() -> new TaxExceptions.DocumentNotFound(taxDocumentId));
            if (document.registrationId() == null) {
                throw new TaxExceptions.ValidationFailed("Tax document is missing its GST registration snapshot");
            }
            String sellerGstin = registrationRepository.findById(org, document.registrationId())
                    .orElseThrow(() -> new TaxExceptions.RegistrationNotFound(document.registrationId()))
                    .gstin();
            EInvoiceProvider.Submission result = p.cancel(new EInvoiceProvider.CancellationRequest(
                    taxDocumentId, sellerGstin, sub.irn(), request.reasonCode(), request.remarks()));
            int attempts = sub.attemptCount() == null ? 0 : sub.attemptCount();
            submissionRepository.updateResult(sub.id(), result.status(), result.irn() == null ? sub.irn() : result.irn(),
                    result.ackNumber() == null ? sub.ackNumber() : result.ackNumber(),
                    result.ackAt() == null ? sub.ackAt() : result.ackAt(),
                    result.signedQr() == null ? sub.signedQr() : result.signedQr(),
                    result.responseJson() == null ? sub.responseJson() : result.responseJson(),
                    result.errorMessage(), attempts);
            documentRepository.writeEvent(taxDocumentId, "E_INVOICE_CANCEL_REQUESTED", sub.irn(), result.errorMessage(), request.remarks());
            return submissionRepository.findByTaxDocumentId(org, taxDocumentId).map(this::mapSubmission).orElseThrow();
        }
        if (!EInvoiceSubmissionStatus.PENDING.code().equals(sub.status())
                && !EInvoiceSubmissionStatus.RETRYABLE_FAILURE.code().equals(sub.status())) {
            throw new TaxExceptions.InvalidDocumentState("E-invoice submission cannot be cancelled in its current state");
        }
        submissionRepository.updateResult(sub.id(), EInvoiceSubmissionStatus.CANCELLED.code(), sub.irn(), sub.ackNumber(), sub.ackAt(), sub.signedQr(),
                sub.responseJson(), null, sub.attemptCount() == null ? 0 : sub.attemptCount());
        documentRepository.writeEvent(taxDocumentId, "E_INVOICE_CANCEL_REQUESTED", null, null, request.remarks());
        return submissionRepository.findByTaxDocumentId(org, taxDocumentId).map(this::mapSubmission).orElseThrow();
    }

    @Transactional(readOnly = true)
    public Optional<TaxDto.DocumentResponse> find(Long id) {
        return documentRepository.findById(effectiveOrg(), id).map(this::mapDocument);
    }

    @Transactional(readOnly = true)
    public Optional<TaxDto.SubmissionResponse> submission(Long taxDocumentId) {
        return submissionRepository.findByTaxDocumentId(effectiveOrg(), taxDocumentId).map(this::mapSubmission);
    }

    private TaxDto.DocumentResponse mapDocument(TaxDocument d) {
        return new TaxDto.DocumentResponse(
                d.id(), d.saleId(), d.organizationId(), d.storeId(),
                d.documentType(), d.invoiceNumber(), d.status(),
                d.totalTaxableAmount(), d.totalTaxAmount(), d.placeOfSupplyState(), d.version());
    }

    private TaxDto.SubmissionResponse mapSubmission(EInvoiceSubmission s) {
        return new TaxDto.SubmissionResponse(
                s.id(), s.taxDocumentId(), s.status(), s.irn(),
                s.ackNumber(), s.signedQr(), s.errorMessage(), s.attemptCount(), s.ackAt());
    }

    private Long org() {
        return CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(MissingOrganizationContextException::new);
    }

    private boolean isUniqueViolation(DataAccessException exception) {
        SQLException sql = findSqlException(exception);
        return sql != null && "23505".equals(sql.getSQLState());
    }

    private SQLException findSqlException(Throwable throwable) {
        Throwable current = throwable;
        while (current != null && !(current instanceof SQLException)) current = current.getCause();
        return current instanceof SQLException sql ? sql : null;
    }

    private Long effectiveOrg() {
        return CurrentUserContext.getEffectiveOrganizationId();
    }

    private Long user() {
        return CurrentUserContext.getCurrentUserId().orElse(null);
    }
}
