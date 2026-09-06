package com.none.erp.bankrecon.presentation.rest;

import com.none.erp.bankrecon.application.dto.BankReconDto;
import com.none.erp.bankrecon.application.service.BankStatementService;
import com.none.erp.shared.application.dto.PageResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;

/**
 * Bank statement endpoints: import (manual + CSV), browsing, deletion,
 * auto-match and the reconciliation summary.
 */
@RestController
@RequestMapping("/api/v1/bankrecon/statements")
@Tag(name = "Bank Statements", description = "Bank statement import, matching, posting and reconciliation summaries")
public class BankStatementController {

    private final BankStatementService statementService;

    public BankStatementController(BankStatementService statementService) {
        this.statementService = statementService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('bankrecon:manage')")
    public ResponseEntity<BankReconDto.StatementDetailResponse> create(
            @Valid @RequestBody BankReconDto.StatementCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(statementService.create(request));
    }

    /** CSV import (multipart): columns date,description,reference,amount; header optional. */
    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('bankrecon:manage')")
    public ResponseEntity<BankReconDto.ImportResponse> importCsv(
            @RequestPart("file") MultipartFile file,
            @RequestParam Long bankAccountId,
            @RequestParam String statementRef,
            @RequestParam(required = false) LocalDate fromDate,
            @RequestParam(required = false) LocalDate toDate) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(statementService.importStatement(file, bankAccountId, statementRef, fromDate, toDate));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('bankrecon:read')")
    public PageResponse<BankReconDto.StatementResponse> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long bankAccountId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return statementService.list(status, bankAccountId, page, size);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('bankrecon:read')")
    public BankReconDto.StatementDetailResponse get(@PathVariable Long id) {
        return statementService.get(id);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('bankrecon:manage')")
    public ResponseEntity<Void> delete(@PathVariable Long id,
                                       @Valid @RequestBody BankReconDto.StatementDeleteRequest request) {
        statementService.delete(id, request.expectedVersion());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/auto-match")
    @PreAuthorize("hasAuthority('bankrecon:manage')")
    public BankReconDto.AutoMatchResponse autoMatch(@PathVariable Long id) {
        return statementService.autoMatch(id);
    }

    @GetMapping("/{id}/summary")
    @PreAuthorize("hasAuthority('bankrecon:read')")
    public BankReconDto.StatementSummaryResponse summary(@PathVariable Long id) {
        return statementService.summary(id);
    }

    @GetMapping("/{id}/unmatched")
    @PreAuthorize("hasAuthority('bankrecon:read')")
    public PageResponse<BankReconDto.LineResponse> unmatched(
            @PathVariable Long id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return statementService.unmatched(id, page, size);
    }

    @PostMapping("/{id}/reconcile")
    @PreAuthorize("hasAuthority('bankrecon:manage')")
    public BankReconDto.StatementResponse reconcile(@PathVariable Long id,
                                                    @Valid @RequestBody BankReconDto.StatementDeleteRequest request) {
        return statementService.reconcile(id, request.expectedVersion());
    }
}
