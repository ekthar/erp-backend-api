package com.none.erp.tax.presentation.rest;

import com.none.erp.tax.application.dto.TaxDto;
import com.none.erp.tax.application.service.TaxDocumentService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/tax/e-invoices")
@Tag(name = "E-Invoices", description = "E-invoice submissions")
public class EInvoiceController {

    private final TaxDocumentService taxDocumentService;

    public EInvoiceController(TaxDocumentService taxDocumentService) {
        this.taxDocumentService = taxDocumentService;
    }

    @PostMapping("/submit")
    @PreAuthorize("hasAuthority('e-invoices:submit')")
    public ResponseEntity<TaxDto.SubmissionResponse> submitEInvoice(
            @Valid @RequestBody TaxDto.SubmitRequest request) {
        return ResponseEntity.ok(taxDocumentService.submit(request));
    }

    @PostMapping("/retry")
    @PreAuthorize("hasAuthority('e-invoices:submit')")
    public ResponseEntity<TaxDto.SubmissionResponse> retryEInvoice(
            @Valid @RequestBody TaxDto.SubmitRequest request) {
        return ResponseEntity.ok(taxDocumentService.retry(request));
    }

    @PostMapping("/{taxDocumentId}/cancel")
    @PreAuthorize("hasAuthority('e-invoices:cancel')")
    public ResponseEntity<TaxDto.SubmissionResponse> cancelEInvoice(
            @PathVariable Long taxDocumentId,
            @Valid @RequestBody TaxDto.EInvoiceCancelRequest request) {
        return ResponseEntity.ok(taxDocumentService.cancelSubmission(taxDocumentId, request));
    }

    @GetMapping("/{taxDocumentId}")
    @PreAuthorize("hasAuthority('e-invoices:read')")
    public ResponseEntity<TaxDto.SubmissionResponse> getEInvoiceSubmission(
            @PathVariable Long taxDocumentId) {
        return ResponseEntity.of(taxDocumentService.submission(taxDocumentId));
    }
}
