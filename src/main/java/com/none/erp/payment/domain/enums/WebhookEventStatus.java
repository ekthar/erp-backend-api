package com.none.erp.payment.domain.enums;

import java.util.Locale;

/**
 * Processing status of a row in {@code payment_gateway_webhook_events}.
 * The name is persisted as-is in the status column.
 */
public enum WebhookEventStatus {

    RECEIVED,
    PROCESSED,
    IGNORED,
    FAILED;

    /** Stable persistence code; equals {@link #name()} so DB strings never drift. */
    public String code() {
        return name();
    }

    /**
     * @throws IllegalArgumentException if the code does not map to a known status
     */
    public static WebhookEventStatus fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Webhook event status code must not be null");
        }
        return WebhookEventStatus.valueOf(code.trim().toUpperCase(Locale.ROOT));
    }
}
