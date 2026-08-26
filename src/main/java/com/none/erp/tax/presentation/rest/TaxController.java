package com.none.erp.tax.presentation.rest;

import com.none.erp.tax.application.dto.TaxDto;
import com.none.erp.tax.application.service.TaxConfigurationService;
import com.none.erp.tax.application.service.TaxDocumentService;
import com.none.erp.tax.application.service.TaxService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/tax")
@Tag(name = "GST", description = "GST calculation and tax snapshots")
public class TaxController {

    private final TaxService taxService;
    private final TaxDocumentService taxDocumentService;
    private final TaxConfigurationService taxConfigurationService;

    public TaxController(
            TaxService taxService,
            TaxDocumentService taxDocumentService,
            TaxConfigurationService taxConfigurationService) {
        this.taxService = taxService;
        this.taxDocumentService = taxDocumentService;
        this.taxConfigurationService = taxConfigurationService;
    }

    @PostMapping("/calculate")
    @PreAuthorize("hasAuthority('tax:calculate')")
    public ResponseEntity<TaxDto.CalculateResponse> calculate(
            @Valid @RequestBody TaxDto.CalculateRequest request) {
        return ResponseEntity.ok(taxService.calculate(request));
    }

    @PostMapping("/registrations")
    @PreAuthorize("hasAuthority('tax-config:write')")
    public ResponseEntity<TaxDto.RegistrationResponse> createRegistration(
            @Valid @RequestBody TaxDto.RegistrationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(taxConfigurationService.createRegistration(request));
    }

    @GetMapping("/registrations")
    @PreAuthorize("hasAuthority('tax-config:read')")
    public ResponseEntity<List<TaxDto.RegistrationResponse>> registrations() {
        return ResponseEntity.ok(taxConfigurationService.registrations());
    }

    @DeleteMapping("/registrations/{id}")
    @PreAuthorize("hasAuthority('tax-config:write')")
    public ResponseEntity<Void> deactivateRegistration(
            @PathVariable Long id,
            @RequestParam Long expectedVersion) {
        taxConfigurationService.deactivateRegistration(id, expectedVersion);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/categories")
    @PreAuthorize("hasAuthority('tax-config:write')")
    public ResponseEntity<TaxDto.CategoryResponse> createCategory(
            @Valid @RequestBody TaxDto.CategoryRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(taxConfigurationService.createCategory(request));
    }

    @GetMapping("/categories")
    @PreAuthorize("hasAuthority('tax-config:read')")
    public ResponseEntity<List<TaxDto.CategoryResponse>> categories() {
        return ResponseEntity.ok(taxConfigurationService.categories());
    }

    @DeleteMapping("/categories/{id}")
    @PreAuthorize("hasAuthority('tax-config:write')")
    public ResponseEntity<Void> deactivateCategory(
            @PathVariable Long id,
            @RequestParam Long expectedVersion) {
        taxConfigurationService.deactivateCategory(id, expectedVersion);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/rates")
    @PreAuthorize("hasAuthority('tax-config:write')")
    public ResponseEntity<TaxDto.RateResponse> createRate(
            @Valid @RequestBody TaxDto.RateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(taxConfigurationService.createRate(request));
    }

    @GetMapping("/rates")
    @PreAuthorize("hasAuthority('tax-config:read')")
    public ResponseEntity<List<TaxDto.RateResponse>> rates(
            @RequestParam(required = false) Long categoryId) {
        return ResponseEntity.ok(taxConfigurationService.rates(categoryId));
    }

    @PostMapping("/documents")
    @PreAuthorize("hasAuthority('tax-documents:create')")
    public ResponseEntity<TaxDto.DocumentResponse> createDocument(
            @Valid @RequestBody TaxDto.DocumentCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(taxDocumentService.create(request));
    }

    @PutMapping("/documents/{id}/revision")
    @PreAuthorize("hasAuthority('tax-documents:write')")
    public ResponseEntity<TaxDto.DocumentResponse> reviseDocument(
            @PathVariable Long id,
            @Valid @RequestBody TaxDto.RevisionRequest request) {
        return ResponseEntity.ok(taxDocumentService.revise(id, request));
    }

    @PostMapping("/documents/{id}/post")
    @PreAuthorize("hasAuthority('tax-documents:post')")
    public ResponseEntity<TaxDto.DocumentResponse> postDocument(
            @PathVariable Long id,
            @RequestParam Long expectedVersion) {
        return ResponseEntity.ok(taxDocumentService.post(id, expectedVersion));
    }

    @PostMapping("/documents/{id}/cancel")
    @PreAuthorize("hasAuthority('tax-documents:cancel')")
    public ResponseEntity<TaxDto.DocumentResponse> cancelDocument(
            @PathVariable Long id,
            @Valid @RequestBody TaxDto.CancelRequest request) {
        return ResponseEntity.ok(taxDocumentService.cancel(id, request));
    }

    @PostMapping("/e-invoices/submit")
    @PreAuthorize("hasAuthority('e-invoices:submit')")
    public ResponseEntity<TaxDto.SubmissionResponse> submitEInvoice(
            @Valid @RequestBody TaxDto.SubmitRequest request) {
        return ResponseEntity.ok(taxDocumentService.submit(request));
    }

    @PostMapping("/e-invoices/retry")
    @PreAuthorize("hasAuthority('e-invoices:submit')")
    public ResponseEntity<TaxDto.SubmissionResponse> retryEInvoice(
            @Valid @RequestBody TaxDto.SubmitRequest request) {
        return ResponseEntity.ok(taxDocumentService.retry(request));
    }

    @PostMapping("/e-invoices/{taxDocumentId}/cancel")
    @PreAuthorize("hasAuthority('e-invoices:cancel')")
    public ResponseEntity<TaxDto.SubmissionResponse> cancelEInvoice(
            @PathVariable Long taxDocumentId,
            @Valid @RequestBody TaxDto.EInvoiceCancelRequest request) {
        return ResponseEntity.ok(taxDocumentService.cancelSubmission(taxDocumentId, request));
    }

    @GetMapping("/e-invoices/{taxDocumentId}")
    @PreAuthorize("hasAuthority('e-invoices:read')")
    public ResponseEntity<TaxDto.SubmissionResponse> getEInvoiceSubmission(
            @PathVariable Long taxDocumentId) {
        return ResponseEntity.of(taxDocumentService.submission(taxDocumentId));
    }
}
