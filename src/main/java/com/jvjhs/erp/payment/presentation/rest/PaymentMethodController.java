package com.jvjhs.erp.payment.presentation.rest;

import com.jvjhs.erp.payment.application.dto.PaymentMethodDto.*;
import com.jvjhs.erp.payment.application.service.PaymentMethodService;
import com.jvjhs.erp.shared.application.dto.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/payment-methods")
@Tag(name = "Payment Methods", description = "Endpoints for managing organization payment methods")
public class PaymentMethodController {

    private final PaymentMethodService paymentMethodService;

    public PaymentMethodController(PaymentMethodService paymentMethodService) {
        this.paymentMethodService = paymentMethodService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('payment_methods:create')")
    @Operation(summary = "Create a new payment method")
    public ResponseEntity<PaymentMethodResponse> create(@RequestHeader("X-Organization-Id") Long organizationId, @Valid @RequestBody CreatePaymentMethodRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(paymentMethodService.createPaymentMethod(organizationId, request));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('payment_methods:read')")
    @Operation(summary = "Get payment method details by ID")
    public ResponseEntity<PaymentMethodResponse> getById(@RequestHeader("X-Organization-Id") Long organizationId, @PathVariable Long id) {
        return ResponseEntity.ok(paymentMethodService.getPaymentMethodById(id));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('payment_methods:read')")
    @Operation(summary = "List all payment methods with pagination")
    public ResponseEntity<PageResponse<PaymentMethodResponse>> getAll(
            @RequestHeader("X-Organization-Id") Long organizationId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(paymentMethodService.getAllPaymentMethods(page, size));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('payment_methods:update')")
    @Operation(summary = "Update an existing payment method")
    public ResponseEntity<PaymentMethodResponse> update(
            @RequestHeader("X-Organization-Id") Long organizationId,
            @PathVariable Long id,
            @Valid @RequestBody UpdatePaymentMethodRequest request) {
        return ResponseEntity.ok(paymentMethodService.updatePaymentMethod(id, organizationId, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('payment_methods:delete')")
    @Operation(summary = "Delete a payment method")
    public ResponseEntity<Void> delete(@RequestHeader("X-Organization-Id") Long organizationId, @PathVariable Long id) {
        paymentMethodService.deletePaymentMethod(id);
        return ResponseEntity.noContent().build();
    }
}