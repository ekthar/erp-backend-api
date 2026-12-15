package com.none.erp.purchasing.presentation.rest;

import com.none.erp.purchasing.application.dto.PurchasingDto;
import com.none.erp.purchasing.application.service.PurchasingService;
import com.none.erp.shared.application.dto.PageResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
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

@RestController
@RequestMapping("/api/v1/purchasing")
@Tag(name = "Purchasing Documents", description = "Purchase returns, receipt and invoice listings, and payables")
public class PurchasingDocumentController {

    private final PurchasingService service;

    public PurchasingDocumentController(PurchasingService service) {
        this.service = service;
    }

    @PostMapping("/purchase-returns")
    @PreAuthorize("hasAuthority('purchase-returns:create')")
    public ResponseEntity<Long> returnGoods(
            @Valid @RequestBody PurchasingDto.ReturnRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.returnGoods(request));
    }

    @GetMapping("/receipts")
    @PreAuthorize("hasAuthority('goods-receipts:read')")
    public ResponseEntity<PageResponse<PurchasingDto.ReceiptResponse>> listReceipts(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(service.listReceipts(page, size));
    }

    @GetMapping("/invoices")
    @PreAuthorize("hasAuthority('purchase-invoices:read')")
    public ResponseEntity<PageResponse<PurchasingDto.InvoiceResponse>> listInvoices(
            @RequestParam(required = false) Long supplierId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(service.listInvoices(supplierId, page, size));
    }

    @GetMapping("/suppliers/{supplierId}/payables")
    @PreAuthorize("hasAuthority('purchasing:payables')")
    public ResponseEntity<PurchasingDto.PayableBalanceResponse> supplierPayables(@PathVariable Long supplierId) {
        return ResponseEntity.ok(service.supplierPayables(supplierId));
    }
}
