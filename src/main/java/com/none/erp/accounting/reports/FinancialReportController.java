package com.none.erp.accounting.reports;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

/**
 * Financial-statement report endpoints. Read-only; permissions reuse the chart-of-accounts
 * read authority (accounting:read); no new permission codes are seeded.
 */
@RestController
@RequestMapping("/api/v1/accounting/reports")
public class FinancialReportController {

    private final FinancialStatementService service;

    public FinancialReportController(FinancialStatementService service) {
        this.service = service;
    }

    @GetMapping("/profit-and-loss")
    @PreAuthorize("hasAuthority('accounting:read')")
    public FinancialStatementDto.FinancialStatementResponse profitAndLoss(
            @RequestParam @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.profitAndLoss(from, to);
    }

    @GetMapping("/balance-sheet")
    @PreAuthorize("hasAuthority('accounting:read')")
    public FinancialStatementDto.FinancialStatementResponse balanceSheet(
            @RequestParam @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf) {
        return service.balanceSheet(asOf);
    }
}
