package com.none.erp.purchasing.presentation.rest;

import com.none.erp.purchasing.application.dto.PurchasingDto;
import com.none.erp.purchasing.application.service.PurchasingService;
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
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/purchasing/purchase-orders")
@Tag(name = "Purchase Orders", description = "Purchase order lifecycle, receipts, and invoicing")
public class PurchaseOrderController {

    private final PurchasingService service;

    public PurchaseOrderController(PurchasingService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('purchase-orders:create')")
    public ResponseEntity<PurchasingDto.OrderResponse> create(
            @Valid @RequestBody PurchasingDto.CreateOrderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAuthority('purchase-orders:approve')")
    public ResponseEntity<PurchasingDto.OrderResponse> approve(@PathVariable Long id) {
        return ResponseEntity.ok(service.approve(id));
    }

    @PostMapping("/{id}/receipts")
    @PreAuthorize("hasAuthority('goods-receipts:create')")
    public ResponseEntity<Long> receive(
            @PathVariable Long id,
            @Valid @RequestBody PurchasingDto.ReceiveRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.receive(id, request));
    }

    @PostMapping("/{id}/receipts/overage")
    @PreAuthorize("hasAuthority('purchasing:over-receipt')")
    public ResponseEntity<Long> receiveApprovedOverage(
            @PathVariable Long id,
            @Valid @RequestBody PurchasingDto.ReceiveRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.receiveApprovedOverage(id, request));
    }

    @PostMapping("/{id}/invoices/{receiptId}")
    @PreAuthorize("hasAuthority('purchase-invoices:create')")
    public ResponseEntity<Long> invoice(
            @PathVariable Long id,
            @PathVariable Long receiptId,
            @Valid @RequestBody PurchasingDto.InvoiceRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.invoice(id, receiptId, request));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('purchase-orders:read')")
    public ResponseEntity<PurchasingDto.OrderResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(service.get(id));
    }
}
