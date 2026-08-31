package com.none.erp.restaurant.domain.model;

import java.util.Locale;

/**
 * Lifecycle status for a restaurant table; carries the schema vocabulary of
 * {@code restaurant_tables.status}. The name is persisted as-is.
 */
public enum RestaurantTableStatus {

    AVAILABLE,
    OCCUPIED,
    RESERVED,
    CLOSED,
    VACANT,
    CLEANING;

    /** DB-stable code for this status. Equal to {@link #name()} by contract. */
    public String code() {
        return name();
    }

    /**
     * @throws IllegalArgumentException if the code does not map to a known status
     */
    public static RestaurantTableStatus fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Restaurant table status code must not be null");
        }
        return RestaurantTableStatus.valueOf(code.trim().toUpperCase(Locale.ROOT));
    }
}
