package com.none.erp.restaurant.domain.model;

import java.util.Locale;

/**
 * Lifecycle status for a restaurant order; carries the full schema vocabulary
 * of {@code restaurant_orders.status}. The API status gate accepts a subset,
 * enforced by the service. The name is persisted as-is.
 */
public enum RestaurantOrderStatus {

    OPEN,
    SENT,
    PREPARING,
    READY,
    SERVED,
    CLOSED,
    CANCELLED,
    IN_KITCHEN,
    BILLED;

    /** DB-stable code for this status. Equal to {@link #name()} by contract. */
    public String code() {
        return name();
    }

    /** Whether the order has ended and its table can be released. */
    public boolean releasesTable() {
        return this == CLOSED || this == CANCELLED;
    }

    /**
     * @throws IllegalArgumentException if the code does not map to a known status
     */
    public static RestaurantOrderStatus fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Restaurant order status code must not be null");
        }
        return RestaurantOrderStatus.valueOf(code.trim().toUpperCase(Locale.ROOT));
    }
}
