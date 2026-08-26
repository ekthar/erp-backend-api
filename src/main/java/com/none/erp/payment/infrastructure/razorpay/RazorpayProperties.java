package com.none.erp.payment.infrastructure.razorpay;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "payments.razorpay")
public class RazorpayProperties {
    private boolean enabled;
    private String keyId;
    private String keySecret;
    private String webhookSecret;
    private int maxOrderAgeMinutes = 30;

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getKeyId() { return keyId; }
    public void setKeyId(String keyId) { this.keyId = keyId; }
    public String getKeySecret() { return keySecret; }
    public void setKeySecret(String keySecret) { this.keySecret = keySecret; }
    public String getWebhookSecret() { return webhookSecret; }
    public void setWebhookSecret(String webhookSecret) { this.webhookSecret = webhookSecret; }
    public int getMaxOrderAgeMinutes() { return maxOrderAgeMinutes; }
    public void setMaxOrderAgeMinutes(int maxOrderAgeMinutes) { this.maxOrderAgeMinutes = maxOrderAgeMinutes; }
}
