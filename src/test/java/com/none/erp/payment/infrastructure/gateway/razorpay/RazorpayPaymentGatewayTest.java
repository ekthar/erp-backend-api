package com.none.erp.payment.infrastructure.gateway.razorpay;

import com.none.erp.payment.application.gateway.PaymentGateway;
import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RazorpayPaymentGatewayTest {

    private static final String WEBHOOK_SECRET = "whsec_test_secret";

    private String hmacHex(String payload, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                hex.append(Character.forDigit((b >> 4) & 0xF, 16));
                hex.append(Character.forDigit(b & 0xF, 16));
            }
            return hex.toString();
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    @Test
    void acceptsAWebhookSignatureMatchingTheHmacOfThePayload() {
        String payload = "{\"event\":\"payment.captured\"}";
        String signature = hmacHex(payload, WEBHOOK_SECRET);

        assertThat(RazorpayPaymentGateway.verifyWebhookSignature(payload, signature, WEBHOOK_SECRET)).isTrue();
    }

    @Test
    void rejectsATamperedWebhookPayload() {
        String payload = "{\"event\":\"payment.captured\"}";
        String signature = hmacHex(payload, WEBHOOK_SECRET);

        assertThat(RazorpayPaymentGateway.verifyWebhookSignature(
                payload + " ", signature, WEBHOOK_SECRET)).isFalse();
    }

    @Test
    void rejectsASignatureProducedWithADifferentSecret() {
        String payload = "{\"event\":\"payment.captured\"}";
        String signature = hmacHex(payload, "another-secret");

        assertThat(RazorpayPaymentGateway.verifyWebhookSignature(payload, signature, WEBHOOK_SECRET)).isFalse();
    }

    @Test
    void rejectsMissingOrNullWebhookInputs() {
        String payload = "{\"event\":\"payment.captured\"}";
        String signature = hmacHex(payload, WEBHOOK_SECRET);

        assertThat(RazorpayPaymentGateway.verifyWebhookSignature(null, signature, WEBHOOK_SECRET)).isFalse();
        assertThat(RazorpayPaymentGateway.verifyWebhookSignature(payload, null, WEBHOOK_SECRET)).isFalse();
        assertThat(RazorpayPaymentGateway.verifyWebhookSignature(payload, signature, "")).isFalse();
        assertThat(RazorpayPaymentGateway.verifyWebhookSignature(payload, signature, null)).isFalse();
    }

    @Test
    void toleratesSurroundingWhitespaceOnTheSignatureHeader() {
        String payload = "{\"event\":\"payment.captured\"}";
        String signature = hmacHex(payload, WEBHOOK_SECRET);

        assertThat(RazorpayPaymentGateway.verifyWebhookSignature(payload, " " + signature + "\n", WEBHOOK_SECRET))
                .isTrue();
    }

    @Test
    void convertsRupeesToMinorUnitsWithoutRounding() {
        assertThat(PaymentGateway.toMinorUnits(new BigDecimal("100.00"))).isEqualTo(10000L);
        assertThat(PaymentGateway.toMinorUnits(new BigDecimal("12.34"))).isEqualTo(1234L);
        assertThat(PaymentGateway.toMinorUnits(new BigDecimal("0.01"))).isEqualTo(1L);
        assertThat(PaymentGateway.toMinorUnits(BigDecimal.ZERO)).isZero();
    }

    @Test
    void rejectsAmountsWithSubPaisePrecision() {
        assertThatThrownBy(() -> PaymentGateway.toMinorUnits(new BigDecimal("12.345")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("sub-paise");
    }

    @Test
    void propertiesRequireCredentialsWhenEnabled() {
        assertThatThrownBy(() -> new RazorpayProperties(true, "", "secret", "https://api.razorpay.com/v1", ""))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("key-id");

        RazorpayProperties properties = new RazorpayProperties(
                true, "key_id", "key_secret", "https://api.razorpay.com/v1", "whsec");
        assertThat(properties.webhookConfigured()).isTrue();
        assertThat(new RazorpayProperties(false, "", "", "https://api.razorpay.com/v1", "").webhookConfigured())
                .isFalse();
    }
}