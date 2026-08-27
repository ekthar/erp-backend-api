package com.none.erp.payment.infrastructure.gateway.razorpay;

import com.fasterxml.jackson.databind.JsonNode;
import com.none.erp.payment.application.gateway.PaymentGateway;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Razorpay REST adapter ({@code https://api.razorpay.com/v1}). Authenticates
 * with HTTP Basic {@code key_id:key_secret}. Amounts are minor units (paise).
 *
 * <p>Webhook authenticity is verified with the Razorpay {@code X-Razorpay-Signature}
 * header: an HMAC-SHA256 hex digest of the raw request body keyed by the
 * webhook secret, compared in constant time.</p>
 */
public class RazorpayPaymentGateway implements PaymentGateway {

    private static final String HMAC_SHA256 = "HmacSHA256";

    private final RestClient restClient;

    public RazorpayPaymentGateway(RazorpayProperties properties, RestClient.Builder restClientBuilder) {
        this.restClient = restClientBuilder
                .baseUrl(properties.baseUrl())
                .defaultHeaders(headers -> headers.setBasicAuth(properties.keyId(), properties.keySecret()))
                .build();
    }

    @Override
    public String providerCode() {
        return "RAZORPAY";
    }

    @Override
    public GatewayOrder createOrder(GatewayOrderRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("amount", request.amountMinor());
        body.put("currency", request.currency());
        body.put("receipt", request.receipt());
        body.put("notes", Map.of(
                "paymentId", String.valueOf(request.paymentId()),
                "organizationId", String.valueOf(request.organizationId())
        ));

        JsonNode response = restClient.post()
                .uri("/orders")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class);

        String orderId = response == null ? null : response.path("id").asText(null);
        if (orderId == null || orderId.isBlank()) {
            throw new IllegalStateException("Razorpay order creation returned no order id");
        }
        return new GatewayOrder(
                orderId,
                response.path("currency").asText(request.currency()),
                response.path("amount").asLong(request.amountMinor())
        );
    }

    @Override
    public GatewayRefund createRefund(GatewayRefundRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("amount", request.amountMinor());
        body.put("speed", "normal");
        if (request.reason() != null && !request.reason().isBlank()) {
            String reason = request.reason();
            body.put("notes", Map.of("reason", reason.length() > 200 ? reason.substring(0, 200) : reason));
        }

        JsonNode response = restClient.post()
                .uri("/payments/{paymentId}/refund", request.gatewayPaymentId())
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class);

        String refundId = response == null ? null : response.path("id").asText(null);
        if (refundId == null || refundId.isBlank()) {
            throw new IllegalStateException("Razorpay refund creation returned no refund id");
        }
        return new GatewayRefund(refundId, response.path("status").asText("pending"));
    }

    /**
     * Verifies a Razorpay webhook signature: HMAC-SHA256 of the raw payload
     * keyed by the webhook secret, hex-encoded, constant-time compared.
     */
    public static boolean verifyWebhookSignature(String payload, String signature, String webhookSecret) {
        if (payload == null || signature == null || webhookSecret == null || webhookSecret.isBlank()) {
            return false;
        }
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            mac.init(new SecretKeySpec(webhookSecret.getBytes(StandardCharsets.UTF_8), HMAC_SHA256));
            byte[] digest = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                hex.append(Character.forDigit((b >> 4) & 0xF, 16));
                hex.append(Character.forDigit(b & 0xF, 16));
            }
            return MessageDigest.isEqual(
                    hex.toString().getBytes(StandardCharsets.US_ASCII),
                    signature.trim().getBytes(StandardCharsets.US_ASCII));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Unable to verify payment gateway webhook signature", exception);
        }
    }
}