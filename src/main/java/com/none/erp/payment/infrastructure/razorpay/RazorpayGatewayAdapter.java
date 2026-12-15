package com.none.erp.payment.infrastructure.razorpay;

import com.none.erp.payment.application.service.RazorpayGatewayPort;
import com.razorpay.Order;
import com.razorpay.RazorpayClient;
import com.razorpay.RazorpayException;
import com.razorpay.Refund;
import com.razorpay.Utils;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import com.none.erp.shared.domain.type.CurrencyCode;

@Component
@ConditionalOnProperty(prefix = "payments.razorpay", name = "enabled", havingValue = "true")
public class RazorpayGatewayAdapter implements RazorpayGatewayPort {
    private static final Logger LOGGER = LoggerFactory.getLogger(RazorpayGatewayAdapter.class);
    private final RazorpayClient client;
    private final RazorpayProperties properties;

    public RazorpayGatewayAdapter(RazorpayProperties properties) {
        if (isBlank(properties.getKeyId()) || isBlank(properties.getKeySecret())) {
            throw new IllegalStateException("Razorpay key ID and key secret are required when Razorpay is enabled");
        }
        this.properties = properties;
        try {
            this.client = new RazorpayClient(properties.getKeyId(), properties.getKeySecret());
        } catch (RazorpayException exception) {
            throw new IllegalStateException("Unable to initialize Razorpay client", exception);
        }
        LOGGER.info("Razorpay payment gateway enabled for key {}", mask(properties.getKeyId()));
    }

    @Override
    public OrderResult createOrder(BigDecimal amount, String currency, String receipt, String idempotencyKey) {
        long amountInMinorUnits = toMinorUnits(amount, currency);
        JSONObject request = new JSONObject()
                .put("amount", amountInMinorUnits)
                .put("currency", currency)
                .put("receipt", receipt)
                .put("notes", new JSONObject().put("idempotency_key", idempotencyKey));
        try {
            Order order = client.orders.create(request);
            return new OrderResult(order.get("id"), amount, currency, order.get("status"));
        } catch (RazorpayException exception) {
            throw gatewayFailure("order creation", exception);
        }
    }

    @Override
    public boolean verifyPaymentSignature(String orderId, String paymentId, String signature) {
        if (isBlank(orderId) || isBlank(paymentId) || isBlank(signature)) return false;
        try {
            JSONObject options = new JSONObject()
                    .put("razorpay_order_id", orderId)
                    .put("razorpay_payment_id", paymentId)
                    .put("razorpay_signature", signature);
            return Utils.verifyPaymentSignature(options, properties.getKeySecret());
        } catch (RazorpayException | RuntimeException exception) {
            LOGGER.warn("Razorpay payment signature verification failed");
            return false;
        }
    }

    @Override
    public boolean verifyWebhookSignature(String rawBody, String signature) {
        if (isBlank(rawBody) || isBlank(signature) || isBlank(properties.getWebhookSecret())) return false;
        try {
            return Utils.verifyWebhookSignature(rawBody, signature, properties.getWebhookSecret());
        } catch (RazorpayException | RuntimeException exception) {
            LOGGER.warn("Razorpay webhook signature verification failed");
            return false;
        }
    }

    @Override
    public RefundResult createRefund(String paymentId, BigDecimal amount, String receipt) {
        long amountInMinorUnits = toMinorUnits(amount, CurrencyCode.INR.code());
        JSONObject request = new JSONObject()
                .put("amount", amountInMinorUnits)
                .put("receipt", receipt);
        try {
            Refund refund = client.payments.refund(paymentId, request);
            return new RefundResult(refund.get("id"), paymentId, amount, refund.get("status"));
        } catch (RazorpayException exception) {
            throw gatewayFailure("refund creation", exception);
        }
    }

    private long toMinorUnits(BigDecimal amount, String currency) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Razorpay amount must be positive");
        }
        if (!CurrencyCode.INR.code().equalsIgnoreCase(currency)) {
            throw new IllegalArgumentException("Razorpay integration currently supports INR only");
        }
        try {
            return amount.movePointRight(2).longValueExact();
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException("Razorpay INR amount must have at most two decimal places", exception);
        }
    }

    private RuntimeException gatewayFailure(String operation, RazorpayException exception) {
        LOGGER.warn("Razorpay {} failed with provider code {} and status {}", operation,
                exception.getCode(), exception.getStatusCode());
        return new IllegalStateException("Razorpay " + operation + " failed", exception);
    }

    private static boolean isBlank(String value) { return value == null || value.isBlank(); }

    private static String mask(String keyId) {
        return keyId.length() <= 6 ? "***" : keyId.substring(0, 6) + "***";
    }
}
