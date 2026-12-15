package com.none.erp.accounting.voucher.presentation.rest;

import com.none.erp.accounting.voucher.application.dto.VoucherDto;
import com.none.erp.accounting.voucher.application.service.VoucherService;
import com.none.erp.shared.application.dto.PageResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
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

import java.time.LocalDate;

/**
 * Voucher endpoints: create-and-post, paged listing, detail, print view and the
 * POSTED -&gt; VOID transition. Permissions reuse the accounting authorities
 * (accounting:manage for writes, accounting:read for reads).
 */
@RestController
@RequestMapping("/api/v1/accounting/vouchers")
@Tag(name = "Accounting Vouchers", description = "Cash/bank payments and receipts, contra, journals, notes and opening balances")
public class VoucherController {

    private final VoucherService service;

    public VoucherController(VoucherService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('accounting:manage')")
    public ResponseEntity<VoucherDto.VoucherResponse> create(
            @Valid @RequestBody VoucherDto.CreateVoucherRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('accounting:read')")
    public PageResponse<VoucherDto.VoucherResponse> list(
            @RequestParam(required = false) String voucherType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.list(page, size, voucherType, fromDate, toDate);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('accounting:read')")
    public VoucherDto.VoucherResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @GetMapping("/{id}/print")
    @PreAuthorize("hasAuthority('accounting:read')")
    public VoucherDto.VoucherPrintResponse print(@PathVariable Long id) {
        return service.print(id);
    }

    @PostMapping("/{id}/void")
    @PreAuthorize("hasAuthority('accounting:manage')")
    public VoucherDto.VoucherResponse voidVoucher(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) VoucherDto.VoidVoucherRequest request) {
        return service.voidVoucher(id, request == null ? null : request.expectedVersion());
    }
}
