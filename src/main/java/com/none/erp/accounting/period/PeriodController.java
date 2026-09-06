package com.none.erp.accounting.period;

import com.none.erp.shared.application.dto.PageResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Accounting-period lifecycle endpoints. Permissions reuse the chart-of-accounts
 * authorities (accounting:manage / accounting:read); no new permission codes are seeded.
 */
@RestController
@RequestMapping("/api/v1/accounting/periods")
public class PeriodController {

    private final PeriodService service;

    public PeriodController(PeriodService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('accounting:manage')")
    public ResponseEntity<PeriodDto.PeriodResponse> create(
            @Valid @RequestBody PeriodDto.CreatePeriodRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('accounting:read')")
    public PageResponse<PeriodDto.PeriodResponse> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.list(page, size);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('accounting:read')")
    public PeriodDto.PeriodResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping("/{id}/close")
    @PreAuthorize("hasAuthority('accounting:manage')")
    public PeriodDto.PeriodResponse close(@PathVariable Long id) {
        return service.close(id);
    }

    @PostMapping("/{id}/reopen")
    @PreAuthorize("hasAuthority('accounting:manage')")
    public PeriodDto.PeriodResponse reopen(@PathVariable Long id) {
        return service.reopen(id);
    }

    @PostMapping("/{id}/lock")
    @PreAuthorize("hasAuthority('accounting:manage')")
    public PeriodDto.PeriodResponse lock(@PathVariable Long id) {
        return service.lock(id);
    }

    /** Year-end carry forward: nets income/expense to retained earnings, then locks. */
    @PostMapping("/{id}/close-year")
    @PreAuthorize("hasAuthority('accounting:manage')")
    public PeriodDto.CloseYearResponse closeYear(
            @PathVariable Long id, @Valid @RequestBody PeriodDto.CloseYearRequest request) {
        return service.closeYear(id, request);
    }
}
