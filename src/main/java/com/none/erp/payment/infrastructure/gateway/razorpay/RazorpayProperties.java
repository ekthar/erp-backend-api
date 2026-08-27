package com.none.erp.payment.infrastructure.gateway.razorpay;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Configuration for the Razorpay payment gateway adapter.
 * Credentials are supplied through environment variables; the adapter (and the
 * gateway-backed flows) stay inactive while {@code enabled} is {@code false}.
 */
@ConfigurationProperties(prefix = "erp.payment.gateway.razorpay")
public record RazorpayProperties(
        @DefaultValue("false") boolean enabled,
        @DefaultValue("") String keyId,
        @DefaultValue("") String keySecret,
        @DefaultValue("https://api.razorpay.com/v1") String baseUrl,
        @DefaultValue("") String webhookSecret
) {
    public RazorpayProperties {
        if (enabled && (keyId == null || keyId.isBlank() || keySecret == null || keySecret.isBlank())) {
            throw new IllegalStateException(
                    "erp.payment.gateway.razorpay.key-id and key-secret are required when the gateway is enabled");
        }
    }

    public boolean webhookConfigured() {
        return webhookSecret != null && !webhookSecret.isBlank();
    }
}