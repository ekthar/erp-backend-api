package com.none.erp.payment.presentation.rest;

import com.none.erp.payment.application.dto.PaymentRefundDto.RefundResponse;
import com.none.erp.payment.application.service.RefundService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/refunds")
@Tag(name = "Refund Lookups", description = "Refund lookups by sale and payment")
public class RefundQueryController {

    private final RefundService refundService;

    public RefundQueryController(RefundService refundService) {
        this.refundService = refundService;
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
}
