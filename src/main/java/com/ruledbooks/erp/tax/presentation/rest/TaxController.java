package com.ruledbooks.erp.tax.presentation.rest;

import com.ruledbooks.erp.tax.application.dto.TaxDto;
import com.ruledbooks.erp.tax.application.service.TaxService;
import com.ruledbooks.erp.tax.application.service.TaxDocumentService;
import com.ruledbooks.erp.tax.application.service.TaxConfigurationService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/v1/tax")
@Tag(name = "GST", description = "GST calculation and tax snapshots")
public class TaxController {
    private final TaxService service;
    private final TaxDocumentService documents;
    private final TaxConfigurationService configuration;
    public TaxController(TaxService service, TaxDocumentService documents, TaxConfigurationService configuration) { this.service = service; this.documents = documents; this.configuration = configuration; }
    @PostMapping("/calculate") @PreAuthorize("hasAuthority('tax:calculate')")
    public ResponseEntity<TaxDto.CalculateResponse> calculate(@Valid @RequestBody TaxDto.CalculateRequest request) { return ResponseEntity.ok(service.calculate(request)); }
    @PostMapping("/registrations") @PreAuthorize("hasAuthority('tax-config:write')") public ResponseEntity<TaxDto.RegistrationResponse> createRegistration(@Valid @RequestBody TaxDto.RegistrationRequest request) { return ResponseEntity.status(201).body(configuration.createRegistration(request)); }
    @GetMapping("/registrations") @PreAuthorize("hasAuthority('tax-config:read')") public ResponseEntity<List<TaxDto.RegistrationResponse>> registrations() { return ResponseEntity.ok(configuration.registrations()); }
    @DeleteMapping("/registrations/{id}") @PreAuthorize("hasAuthority('tax-config:write')") public ResponseEntity<Void> deactivateRegistration(@PathVariable Long id, @RequestParam Long expectedVersion) { configuration.deactivateRegistration(id, expectedVersion); return ResponseEntity.noContent().build(); }
    @PostMapping("/categories") @PreAuthorize("hasAuthority('tax-config:write')") public ResponseEntity<TaxDto.CategoryResponse> createCategory(@Valid @RequestBody TaxDto.CategoryRequest request) { return ResponseEntity.status(201).body(configuration.createCategory(request)); }
    @GetMapping("/categories") @PreAuthorize("hasAuthority('tax-config:read')") public ResponseEntity<List<TaxDto.CategoryResponse>> categories() { return ResponseEntity.ok(configuration.categories()); }
    @DeleteMapping("/categories/{id}") @PreAuthorize("hasAuthority('tax-config:write')") public ResponseEntity<Void> deactivateCategory(@PathVariable Long id, @RequestParam Long expectedVersion) { configuration.deactivateCategory(id, expectedVersion); return ResponseEntity.noContent().build(); }
    @PostMapping("/rates") @PreAuthorize("hasAuthority('tax-config:write')") public ResponseEntity<TaxDto.RateResponse> createRate(@Valid @RequestBody TaxDto.RateRequest request) { return ResponseEntity.status(201).body(configuration.createRate(request)); }
    @GetMapping("/rates") @PreAuthorize("hasAuthority('tax-config:read')") public ResponseEntity<List<TaxDto.RateResponse>> rates(@RequestParam(required = false) Long categoryId) { return ResponseEntity.ok(configuration.rates(categoryId)); }
    @PostMapping("/documents") @PreAuthorize("hasAuthority('tax-documents:create')") public ResponseEntity<TaxDto.DocumentResponse> create(@Valid @RequestBody TaxDto.DocumentCreateRequest request) { return ResponseEntity.status(201).body(documents.create(request)); }
    @PutMapping("/documents/{id}/revision") @PreAuthorize("hasAuthority('tax-documents:write')") public ResponseEntity<TaxDto.DocumentResponse> revise(@PathVariable Long id, @Valid @RequestBody TaxDto.RevisionRequest request) { return ResponseEntity.ok(documents.revise(id, request)); }
    @PostMapping("/documents/{id}/post") @PreAuthorize("hasAuthority('tax-documents:post')") public ResponseEntity<TaxDto.DocumentResponse> post(@PathVariable Long id, @RequestParam Long expectedVersion) { return ResponseEntity.ok(documents.post(id, expectedVersion)); }
    @PostMapping("/documents/{id}/cancel") @PreAuthorize("hasAuthority('tax-documents:cancel')") public ResponseEntity<TaxDto.DocumentResponse> cancel(@PathVariable Long id, @Valid @RequestBody TaxDto.CancelRequest request) { return ResponseEntity.ok(documents.cancel(id, request)); }
    @PostMapping("/e-invoices/submit") @PreAuthorize("hasAuthority('e-invoices:submit')") public ResponseEntity<TaxDto.SubmissionResponse> submit(@Valid @RequestBody TaxDto.SubmitRequest request) { return ResponseEntity.ok(documents.submit(request)); }
    @PostMapping("/e-invoices/retry") @PreAuthorize("hasAuthority('e-invoices:submit')") public ResponseEntity<TaxDto.SubmissionResponse> retry(@Valid @RequestBody TaxDto.SubmitRequest request) { return ResponseEntity.ok(documents.retry(request)); }
    @PostMapping("/e-invoices/{taxDocumentId}/cancel") @PreAuthorize("hasAuthority('e-invoices:cancel')") public ResponseEntity<TaxDto.SubmissionResponse> cancelSubmission(@PathVariable Long taxDocumentId) { return ResponseEntity.ok(documents.cancelSubmission(taxDocumentId)); }
    @GetMapping("/e-invoices/{taxDocumentId}") @PreAuthorize("hasAuthority('e-invoices:read')") public ResponseEntity<TaxDto.SubmissionResponse> submission(@PathVariable Long taxDocumentId) { return ResponseEntity.of(documents.submission(taxDocumentId)); }
}
