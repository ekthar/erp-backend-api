package com.none.erp.payment.presentation.rest;

import com.none.erp.payment.application.dto.PaymentDto.*;
import com.none.erp.payment.application.service.PaymentService;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/payments")
@Tag(name = "Payments", description = "Endpoints for processing and querying payment records")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('payments:create')")
    @Operation(summary = "Record a new payment transaction")
    public ResponseEntity<PaymentResponse> create(
            @RequestHeader(value = "X-Target-Organization-Id") Long targetOrganizationId,
            @Valid @RequestBody CreatePaymentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(paymentService.createPayment(targetOrganizationId, request));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('payments:read')")
    @Operation(summary = "Get payment transaction details by ID")
    public ResponseEntity<PaymentResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(paymentService.getPaymentById(id));
    }

    @GetMapping("/sale/{saleId}")
    @PreAuthorize("hasAuthority('payments:read')")
    @Operation(summary = "Get all payment transactions for a specific sale")
    public ResponseEntity<List<PaymentResponse>> getBySaleId(@PathVariable Long saleId) {
        return ResponseEntity.ok(paymentService.getPaymentsBySaleId(saleId));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('payments:read')")
    @Operation(summary = "List all payment transactions with pagination and search filtering")
    public ResponseEntity<PageResponse<PaymentResponse>> getAll(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Long afterId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        // Keyset (cursor) mode: afterId selects payments with id < afterId ordered by id DESC
        // (totalElements = -1, totals unknown). Without afterId the page/size offset path is
        // preserved unchanged.
        if (afterId != null) {
            return ResponseEntity.ok(paymentService.getAllPayments(search, afterId, size));
        }
        return ResponseEntity.ok(paymentService.getAllPayments(search, page, size));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('payments:update')")
    @Operation(summary = "Update an existing payment record")
    public ResponseEntity<PaymentResponse> update(@PathVariable Long id, @Valid @RequestBody UpdatePaymentRequest request) {
        return ResponseEntity.ok(paymentService.updatePayment(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('payments:delete')")
    @Operation(summary = "Delete or void a payment transaction")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        Long organizationId = CurrentUserContext.getCurrentOrganizationId().orElseThrow(
                () -> new IllegalArgumentException("Organization ID not found.")
        );
        paymentService.deletePayment(id);
        return ResponseEntity.noContent().build();
    }
}