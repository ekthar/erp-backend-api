package com.none.erp.payment.infrastructure.razorpay;

import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;

class RazorpayGatewayAdapterTest {
    private static final String KEY_SECRET = "01234567890123456789012345678901";
    private final RazorpayProperties properties = properties();

    @Test
    void verifiesCheckoutSignatureWithOrderAndPaymentBinding() {
        var adapter = new RazorpayGatewayAdapter(properties);
        String signature = hmac("order_1|pay_1", KEY_SECRET);

        assertThat(adapter.verifyPaymentSignature("order_1", "pay_1", signature)).isTrue();
        assertThat(adapter.verifyPaymentSignature("order_1", "pay_2", signature)).isFalse();
    }

    @Test
    void verifiesRawWebhookBodySignature() {
        var adapter = new RazorpayGatewayAdapter(properties);
        String body = "{\"event\":\"payment.captured\"}";

        assertThat(adapter.verifyWebhookSignature(body, hmac(body, "webhook-secret-1234567890123456789012"))).isTrue();
        assertThat(adapter.verifyWebhookSignature(body, "invalid")).isFalse();
    }

    @Test
    void rejectsNonInrOrderAmountBeforeProviderCall() {
        var adapter = new RazorpayGatewayAdapter(properties);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> adapter.createOrder(
                new java.math.BigDecimal("10.00"), "USD", "sale-1", "k-1"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("INR only");
    }

    private RazorpayProperties properties() {
        var value = new RazorpayProperties();
        value.setEnabled(true);
        value.setKeyId("rzp_test_123456");
        value.setKeySecret(KEY_SECRET);
        value.setWebhookSecret("webhook-secret-1234567890123456789012");
        return value;
    }

    private String hmac(String value, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }
}
