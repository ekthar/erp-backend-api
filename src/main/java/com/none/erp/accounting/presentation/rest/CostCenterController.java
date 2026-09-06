package com.none.erp.accounting.presentation.rest;

import com.none.erp.accounting.application.dto.CostCenterDto;
import com.none.erp.accounting.application.service.CostCenterService;
import com.none.erp.shared.application.dto.PageResponse;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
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

import java.time.LocalDate;

/**
 * Cost-center master CRUD and the ledger-wise report. Permissions reuse the
 * chart-of-accounts authorities (accounting:manage / accounting:read).
 */
@RestController
@RequestMapping("/api/v1/accounting/cost-centers")
public class CostCenterController {

    private final CostCenterService service;

    public CostCenterController(CostCenterService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('accounting:manage')")
    public ResponseEntity<CostCenterDto.CostCenterResponse> create(
            @Valid @RequestBody CostCenterDto.CreateCostCenterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('accounting:manage')")
    public CostCenterDto.CostCenterResponse update(
            @PathVariable Long id, @Valid @RequestBody CostCenterDto.UpdateCostCenterRequest request) {
        return service.update(id, request);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('accounting:read')")
    public CostCenterDto.CostCenterResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @GetMapping
    @PreAuthorize("hasAuthority('accounting:read')")
    public PageResponse<CostCenterDto.CostCenterResponse> list(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.list(page, size);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('accounting:manage')")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/report")
    @PreAuthorize("hasAuthority('accounting:read')")
    public CostCenterDto.CostCenterReportResponse report(
            @PathVariable Long id,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.report(id, from, to);
    }
}
