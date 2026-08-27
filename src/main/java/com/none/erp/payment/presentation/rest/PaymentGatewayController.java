package com.none.erp.payment.presentation.rest;

import com.none.erp.payment.application.dto.PaymentGatewayDto.CreateGatewayOrderRequest;
import com.none.erp.payment.application.dto.PaymentGatewayDto.GatewayOrderResponse;
import com.none.erp.payment.application.dto.PaymentGatewayDto.WebhookAcknowledgement;
import com.none.erp.payment.application.service.PaymentGatewayService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/payments")
@Tag(name = "Payment Gateway", description = "Gateway order creation, webhook receiver, and gateway refunds (EPIC-06 / F-06.4)")
public class PaymentGatewayController {

    private final PaymentGatewayService paymentGatewayService;

    public PaymentGatewayController(PaymentGatewayService paymentGatewayService) {
        this.paymentGatewayService = paymentGatewayService;
    }

    @PostMapping("/{paymentId}/gateway-order")
    @PreAuthorize("hasAuthority('payments:gateway-order')")
    @Operation(summary = "Create a gateway order (Razorpay) for a pending payment session")
    public ResponseEntity<GatewayOrderResponse> createGatewayOrder(
            @RequestHeader("X-Target-Organization-Id") Long targetOrganizationId,
            @PathVariable Long paymentId,
            @Valid @RequestBody(required = false) CreateGatewayOrderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(paymentGatewayService.createGatewayOrder(paymentId, targetOrganizationId, request));
    }

    @PostMapping("/gateway/webhook")
    @Operation(summary = "Razorpay webhook receiver; authenticated via the X-Razorpay-Signature HMAC, not a JWT")
    public ResponseEntity<WebhookAcknowledgement> webhook(
            @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature,
            @RequestBody String payload) {
        return ResponseEntity.ok(paymentGatewayService.handleWebhook(signature, payload));
    }
}