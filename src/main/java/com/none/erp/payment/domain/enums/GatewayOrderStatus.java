package com.none.erp.payment.domain.enums;

import java.util.Locale;

/**
 * Lifecycle status of a row in {@code payment_gateway_orders}: created at the
 * gateway, verified after signature check, or failed. The name is persisted
 * as-is in the status column.
 */
public enum GatewayOrderStatus {

    CREATED,
    VERIFIED,
    FAILED;

    /** Stable persistence code; equals {@link #name()} so DB strings never drift. */
    public String code() {
        return name();
    }

    /**
     * @throws IllegalArgumentException if the code does not map to a known status
     */
    public static GatewayOrderStatus fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Gateway order status code must not be null");
        }
        return GatewayOrderStatus.valueOf(code.trim().toUpperCase(Locale.ROOT));
    }
}
