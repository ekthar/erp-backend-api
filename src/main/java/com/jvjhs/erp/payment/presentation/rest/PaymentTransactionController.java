package com.jvjhs.erp.payment.presentation.rest;

import com.jvjhs.erp.payment.application.dto.PaymentTransactionDto.*;
import com.jvjhs.erp.payment.application.service.PaymentTransactionService;
import com.jvjhs.erp.shared.application.dto.PageResponse;
import com.jvjhs.erp.shared.infrastructure.security.CurrentUserContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/payment-transactions")
@Tag(name = "Payment Transactions", description = "Endpoints for gateway attempt logs and transaction audit entries")
public class PaymentTransactionController {

    private final PaymentTransactionService transactionService;

    public PaymentTransactionController(PaymentTransactionService transactionService) {
        this.transactionService = transactionService;
    }

    @PostMapping("/payment/{paymentId}")
    @PreAuthorize("hasAuthority('payment_transactions:create')")
    @Operation(summary = "Record a gateway attempt or gateway response for a payment session")
    public ResponseEntity<PaymentTransactionResponse> createTransaction(
            @PathVariable Long paymentId,
            @Valid @RequestBody CreatePaymentTransactionRequest request) {
        Long organizationId = CurrentUserContext.getCurrentOrganizationId().orElseThrow(
                () -> new IllegalArgumentException("Organization ID not found.")
        );
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(transactionService.createTransaction(paymentId, organizationId, request));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('payment_transactions:read')")
    @Operation(summary = "Get transaction details by ID")
    public ResponseEntity<PaymentTransactionResponse> getById(@PathVariable Long id) {
        Long organizationId = CurrentUserContext.getCurrentOrganizationId().orElseThrow(
                () -> new IllegalArgumentException("Organization ID not found.")
        );
        return ResponseEntity.ok(transactionService.getTransactionById(id, organizationId));
    }

    @GetMapping("/payment/{paymentId}")
    @PreAuthorize("hasAuthority('payment_transactions:read')")
    @Operation(summary = "List all transaction attempts for a specific payment session")
    public ResponseEntity<List<PaymentTransactionResponse>> getByPaymentId(@PathVariable Long paymentId) {
        Long organizationId = CurrentUserContext.getCurrentOrganizationId().orElseThrow(
                () -> new IllegalArgumentException("Organization ID not found.")
        );
        return ResponseEntity.ok(transactionService.getTransactionsByPaymentId(paymentId, organizationId));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('payment_transactions:read')")
    @Operation(summary = "List all gateway transaction logs with pagination and search filtering")
    public ResponseEntity<PageResponse<PaymentTransactionResponse>> getAll(
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Long organizationId = CurrentUserContext.getCurrentOrganizationId().orElseThrow(
                () -> new IllegalArgumentException("Organization ID not found.")
        );
        return ResponseEntity.ok(transactionService.getAllTransactions(organizationId, search, page, size));
    }
}