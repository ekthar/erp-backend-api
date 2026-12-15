package com.none.erp.payment.presentation.rest;

import com.none.erp.payment.application.dto.RazorpayPaymentDto;
import com.none.erp.payment.application.service.RazorpayPaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/payment-gateways/razorpay")
@Tag(name = "Razorpay Payments", description = "Razorpay order creation, payment verification, and webhooks")
public class RazorpayPaymentController {

    private final RazorpayPaymentService service;

    public RazorpayPaymentController(RazorpayPaymentService service) {
        this.service = service;
    }

    @PostMapping("/orders")
    @PreAuthorize("hasAuthority('payments:create')")
    @Operation(summary = "Create an authoritative Razorpay order for a sale")
    public ResponseEntity<RazorpayPaymentDto.OrderResponse> createOrder(
            @Valid @RequestBody RazorpayPaymentDto.CreateOrderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createOrder(request));
    }

    @PostMapping("/verify")
    @PreAuthorize("hasAuthority('payments:create')")
    @Operation(summary = "Verify a Razorpay checkout payment signature")
    public ResponseEntity<RazorpayPaymentDto.OrderResponse> verifyPayment(
            @Valid @RequestBody RazorpayPaymentDto.VerifyPaymentRequest request) {
        return ResponseEntity.ok(service.verifyPayment(request));
    }

    @PostMapping("/webhook")
    @Operation(summary = "Receive signature-verified Razorpay webhook events")
    public ResponseEntity<RazorpayPaymentDto.WebhookResponse> webhook(
            @RequestHeader("X-Razorpay-Signature") String signature,
            @RequestHeader("x-razorpay-event-id") String eventId,
            @RequestBody String rawBody) {
        return ResponseEntity.ok(service.handleWebhook(rawBody, signature, eventId));
    }
}
