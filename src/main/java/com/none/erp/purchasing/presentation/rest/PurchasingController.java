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
@Tag(name = "Purchasing", description = "Purchase orders and purchasing documents")
public class PurchasingController {

    private final PurchasingService service;

    public PurchasingController(PurchasingService service) {
        this.service = service;
    }

    @PostMapping("/purchase-orders")
    @PreAuthorize("hasAuthority('purchase-orders:create')")
    public ResponseEntity<PurchasingDto.OrderResponse> create(
            @Valid @RequestBody PurchasingDto.CreateOrderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request));
    }

    @PostMapping("/purchase-orders/{id}/approve")
    @PreAuthorize("hasAuthority('purchase-orders:approve')")
    public ResponseEntity<PurchasingDto.OrderResponse> approve(@PathVariable Long id) {
        return ResponseEntity.ok(service.approve(id));
    }

    @PostMapping("/purchase-orders/{id}/receipts")
    @PreAuthorize("hasAuthority('goods-receipts:create')")
    public ResponseEntity<Long> receive(
            @PathVariable Long id,
            @Valid @RequestBody PurchasingDto.ReceiveRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.receive(id, request));
    }

    @PostMapping("/purchase-orders/{id}/receipts/overage")
    @PreAuthorize("hasAuthority('purchasing:over-receipt')")
    public ResponseEntity<Long> receiveApprovedOverage(
            @PathVariable Long id,
            @Valid @RequestBody PurchasingDto.ReceiveRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.receiveApprovedOverage(id, request));
    }

    @PostMapping("/purchase-orders/{id}/invoices/{receiptId}")
    @PreAuthorize("hasAuthority('purchase-invoices:create')")
    public ResponseEntity<Long> invoice(
            @PathVariable Long id,
            @PathVariable Long receiptId,
            @Valid @RequestBody PurchasingDto.InvoiceRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.invoice(id, receiptId, request));
    }

    @PostMapping("/purchase-returns")
    @PreAuthorize("hasAuthority('purchase-returns:create')")
    public ResponseEntity<Long> returnGoods(
            @Valid @RequestBody PurchasingDto.ReturnRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.returnGoods(request));
    }

    @GetMapping("/purchase-orders/{id}")
    @PreAuthorize("hasAuthority('purchase-orders:read')")
    public ResponseEntity<PurchasingDto.OrderResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(service.get(id));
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
