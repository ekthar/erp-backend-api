package com.jvjhs.erp.payment.presentation.rest;

import com.jvjhs.erp.payment.application.dto.PaymentRefundDto.*;
import com.jvjhs.erp.payment.application.service.RefundService;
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
@RequestMapping("/api/v1/refunds")
@Tag(name = "Refunds", description = "Endpoints for processing and tracking sales/payment refunds")
public class RefundController {

    private final RefundService refundService;

    public RefundController(RefundService refundService) {
        this.refundService = refundService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('refunds:create')")
    @Operation(summary = "Process and record a new refund")
    public ResponseEntity<RefundResponse> create(
            @RequestHeader(value = "X-Target-Organization-Id") Long targetOrganizationId,
            @Valid @RequestBody CreateRefundRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(refundService.createRefund(targetOrganizationId, request));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('refunds:read')")
    @Operation(summary = "Get refund record details by ID")
    public ResponseEntity<RefundResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(refundService.getRefundById(id));
    }

    @GetMapping("/sale/{saleId}")
    @PreAuthorize("hasAuthority('refunds:read')")
    @Operation(summary = "Get all refunds for a specific sale")
    public ResponseEntity<List<RefundResponse>> getBySaleId(@PathVariable Long saleId) {
        return ResponseEntity.ok(refundService.getRefundsBySaleId(saleId));
    }

    @GetMapping("/payment/{paymentId}")
    @PreAuthorize("hasAuthority('refunds:read')")
    @Operation(summary = "Get all refunds for a specific payment")
    public ResponseEntity<List<RefundResponse>> getByPaymentId(@PathVariable Long paymentId) {
        return ResponseEntity.ok(refundService.getRefundsByPaymentId(paymentId));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('refunds:read')")
    @Operation(summary = "List all refunds with pagination and search filtering")
    public ResponseEntity<PageResponse<RefundResponse>> getAll(
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        System.out.println("isSuperAdmin:"+ CurrentUserContext.isSuperAdmin());
        return ResponseEntity.ok(refundService.getAllRefunds(search, page, size));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('refunds:update')")
    @Operation(summary = "Update an existing refund record")
    public ResponseEntity<RefundResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody UpdateRefundRequest request) {
        return ResponseEntity.ok(refundService.updateRefund(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('refunds:delete')")
    @Operation(summary = "Delete or void a refund record")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        refundService.deleteRefund(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/authorize")
    @PreAuthorize("hasAuthority('refunds:authorize')")
    public ResponseEntity<RefundResponse> authorizeRefund(
            @PathVariable Long id,
            @Valid @RequestBody
            AuthorizeRefundRequest request) {
        return ResponseEntity.ok(refundService.authorize(id, request.approved(), request.reason()));
    }
}