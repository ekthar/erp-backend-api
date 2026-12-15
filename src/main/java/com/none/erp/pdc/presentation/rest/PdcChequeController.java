package com.none.erp.pdc.presentation.rest;

import com.none.erp.pdc.application.dto.PdcDto;
import com.none.erp.pdc.application.service.PdcService;
import com.none.erp.shared.application.dto.PageResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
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
 * Post-dated cheque endpoints: receipt and payment cheques, the clear/bounce/
 * resubmit lifecycle, and voucher print support. Cheque printing itself is frontend.
 */
@RestController
@RequestMapping("/api/v1/pdc")
@Tag(name = "PDC Cheques", description = "Post-dated cheque receipts, payments, clearing and resubmission")
public class PdcChequeController {

    private final PdcService pdcService;

    public PdcChequeController(PdcService pdcService) {
        this.pdcService = pdcService;
    }

    @PostMapping("/receipts")
    @PreAuthorize("hasAuthority('pdc:manage')")
    public ResponseEntity<PdcDto.ChequeResponse> createReceipt(
            @Valid @RequestBody PdcDto.ChequeRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(pdcService.createReceipt(request));
    }

    @PutMapping("/receipts/{id}")
    @PreAuthorize("hasAuthority('pdc:manage')")
    public PdcDto.ChequeResponse updateReceipt(
            @PathVariable Long id,
            @Valid @RequestBody PdcDto.ChequeUpdateRequest request) {
        return pdcService.updateReceipt(id, request);
    }

    @GetMapping("/receipts/{id}")
    @PreAuthorize("hasAuthority('pdc:read')")
    public PdcDto.ChequeResponse getReceipt(@PathVariable Long id) {
        return pdcService.getReceipt(id);
    }

    @GetMapping("/receipts")
    @PreAuthorize("hasAuthority('pdc:read')")
    public PageResponse<PdcDto.ChequeResponse> listReceipts(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long bankAccountId,
            @RequestParam(required = false) LocalDate fromDate,
            @RequestParam(required = false) LocalDate toDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return pdcService.listReceipts(status, bankAccountId, fromDate, toDate, page, size);
    }

    @PostMapping("/payments")
    @PreAuthorize("hasAuthority('pdc:manage')")
    public ResponseEntity<PdcDto.ChequeResponse> createPayment(
            @Valid @RequestBody PdcDto.ChequeRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(pdcService.createPayment(request));
    }

    @PutMapping("/payments/{id}")
    @PreAuthorize("hasAuthority('pdc:manage')")
    public PdcDto.ChequeResponse updatePayment(
            @PathVariable Long id,
            @Valid @RequestBody PdcDto.ChequeUpdateRequest request) {
        return pdcService.updatePayment(id, request);
    }

    @GetMapping("/payments/{id}")
    @PreAuthorize("hasAuthority('pdc:read')")
    public PdcDto.ChequeResponse getPayment(@PathVariable Long id) {
        return pdcService.getPayment(id);
    }

    @GetMapping("/payments")
    @PreAuthorize("hasAuthority('pdc:read')")
    public PageResponse<PdcDto.ChequeResponse> listPayments(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long bankAccountId,
            @RequestParam(required = false) LocalDate fromDate,
            @RequestParam(required = false) LocalDate toDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return pdcService.listPayments(status, bankAccountId, fromDate, toDate, page, size);
    }

    @PostMapping("/cheques/{id}/clear")
    @PreAuthorize("hasAuthority('pdc:clear')")
    public PdcDto.ChequeResponse clear(
            @PathVariable Long id,
            @Valid @RequestBody PdcDto.ClearRequest request) {
        return pdcService.clear(id, request);
    }

    @PostMapping("/cheques/{id}/resubmit")
    @PreAuthorize("hasAuthority('pdc:manage')")
    public PdcDto.ChequeResponse resubmit(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) PdcDto.ResubmitRequest request) {
        return pdcService.resubmit(id, request);
    }

    @GetMapping("/cheques/{id}/print")
    @PreAuthorize("hasAuthority('pdc:read')")
    public PdcDto.ChequeResponse print(@PathVariable Long id) {
        return pdcService.print(id);
    }
}
