package com.none.erp.payment.presentation.rest;

import com.none.erp.payment.application.dto.PaymentRefundDto.AuthorizeRefundRequest;
import com.none.erp.payment.application.dto.PaymentRefundDto.CreateRefundRequest;
import com.none.erp.payment.application.dto.PaymentRefundDto.RefundResponse;
import com.none.erp.payment.application.dto.PaymentRefundDto.UpdateRefundRequest;
import com.none.erp.payment.application.service.RefundService;
import com.none.erp.shared.application.dto.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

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

    @GetMapping
    @PreAuthorize("hasAuthority('refunds:read')")
    @Operation(summary = "List all refunds with pagination and search filtering")
    public ResponseEntity<PageResponse<RefundResponse>> getAll(
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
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
    @Operation(summary = "Approve or reject a pending refund")
    public ResponseEntity<RefundResponse> authorizeRefund(
            @PathVariable Long id,
            @Valid @RequestBody AuthorizeRefundRequest request) {
        return ResponseEntity.ok(refundService.authorize(id, request.approved(), request.reason()));
    }
}
