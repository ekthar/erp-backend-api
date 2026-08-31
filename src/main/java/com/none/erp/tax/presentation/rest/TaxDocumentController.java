package com.none.erp.tax.presentation.rest;

import com.none.erp.tax.application.dto.TaxDto;
import com.none.erp.tax.application.service.TaxDocumentService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/tax/documents")
@Tag(name = "GST Documents", description = "Tax document lifecycle")
public class TaxDocumentController {

    private final TaxDocumentService taxDocumentService;

    public TaxDocumentController(TaxDocumentService taxDocumentService) {
        this.taxDocumentService = taxDocumentService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('tax-documents:create')")
    public ResponseEntity<TaxDto.DocumentResponse> createDocument(
            @Valid @RequestBody TaxDto.DocumentCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(taxDocumentService.create(request));
    }

    @PutMapping("/{id}/revision")
    @PreAuthorize("hasAuthority('tax-documents:write')")
    public ResponseEntity<TaxDto.DocumentResponse> reviseDocument(
            @PathVariable Long id,
            @Valid @RequestBody TaxDto.RevisionRequest request) {
        return ResponseEntity.ok(taxDocumentService.revise(id, request));
    }

    @PostMapping("/{id}/post")
    @PreAuthorize("hasAuthority('tax-documents:post')")
    public ResponseEntity<TaxDto.DocumentResponse> postDocument(
            @PathVariable Long id,
            @RequestParam Long expectedVersion) {
        return ResponseEntity.ok(taxDocumentService.post(id, expectedVersion));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('tax-documents:cancel')")
    public ResponseEntity<TaxDto.DocumentResponse> cancelDocument(
            @PathVariable Long id,
            @Valid @RequestBody TaxDto.CancelRequest request) {
        return ResponseEntity.ok(taxDocumentService.cancel(id, request));
    }
}
