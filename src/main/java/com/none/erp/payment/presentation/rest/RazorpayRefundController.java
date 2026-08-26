package com.none.erp.payment.presentation.rest;

import com.none.erp.payment.application.service.RazorpayRefundService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/payment-gateways/razorpay/refunds")
@Tag(name = "Razorpay Refunds", description = "Razorpay refund processing for approved local refunds")
public class RazorpayRefundController {
    private final RazorpayRefundService service;

    public RazorpayRefundController(RazorpayRefundService service) { this.service = service; }

    @PostMapping("/{refundId}/process")
    @PreAuthorize("hasAuthority('refunds:authorize')")
    @Operation(summary = "Send an approved local refund to Razorpay")
    public ResponseEntity<Void> process(@PathVariable Long refundId) {
        service.processApprovedRefund(refundId);
        return ResponseEntity.accepted().build();
    }
}
