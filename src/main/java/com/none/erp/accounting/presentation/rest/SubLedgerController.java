package com.none.erp.accounting.presentation.rest;

import com.none.erp.accounting.application.dto.AccountingDto;
import com.none.erp.accounting.application.service.ReceivablesPayablesService;
import com.none.erp.shared.application.dto.PageResponse;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/accounting")
public class SubLedgerController {

    private final ReceivablesPayablesService subLedgers;

    public SubLedgerController(ReceivablesPayablesService subLedgers) {
        this.subLedgers = subLedgers;
    }

    @GetMapping("/receivables")
    @PreAuthorize("hasAuthority('accounting:read')")
    public ResponseEntity<PageResponse<AccountingDto.SubLedgerEntryResponse>> listReceivables(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(subLedgers.listReceivables(page, size));
    }

    @GetMapping("/receivables/aging")
    @PreAuthorize("hasAuthority('accounting:read')")
    public ResponseEntity<AccountingDto.AgingReportResponse> receivablesAging(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf) {
        return ResponseEntity.ok(subLedgers.receivablesAging(asOf));
    }

    @GetMapping("/receivables/parties/{customerId}")
    @PreAuthorize("hasAuthority('accounting:read')")
    public ResponseEntity<AccountingDto.PartyBalanceResponse> receivableBalance(@PathVariable Long customerId) {
        return ResponseEntity.ok(subLedgers.receivableBalance(customerId));
    }

    @GetMapping("/payables")
    @PreAuthorize("hasAuthority('accounting:read')")
    public ResponseEntity<PageResponse<AccountingDto.SubLedgerEntryResponse>> listPayables(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(subLedgers.listPayables(page, size));
    }

    @GetMapping("/payables/aging")
    @PreAuthorize("hasAuthority('accounting:read')")
    public ResponseEntity<AccountingDto.AgingReportResponse> payablesAging(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf) {
        return ResponseEntity.ok(subLedgers.payablesAging(asOf));
    }

    @GetMapping("/payables/parties/{supplierId}")
    @PreAuthorize("hasAuthority('accounting:read')")
    public ResponseEntity<AccountingDto.PartyBalanceResponse> payableBalance(@PathVariable Long supplierId) {
        return ResponseEntity.ok(subLedgers.payableBalance(supplierId));
    }
}
