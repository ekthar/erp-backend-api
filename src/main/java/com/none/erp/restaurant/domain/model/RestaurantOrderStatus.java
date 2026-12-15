package com.none.erp.restaurant.domain.model;

import com.none.erp.shared.domain.status.TransitionableStatus;

import java.util.Locale;
import java.util.Set;

/**
 * Lifecycle status for a restaurant order; carries the full schema vocabulary
 * of {@code restaurant_orders.status}. The API status gate accepts a subset,
 * enforced by the service. The name is persisted as-is.
 */
public enum RestaurantOrderStatus implements TransitionableStatus<RestaurantOrderStatus> {

    OPEN,
    SENT,
    PREPARING,
    READY,
    SERVED,
    CLOSED,
    CANCELLED,
    IN_KITCHEN,
    BILLED;

    private static final Set<RestaurantOrderStatus> TERMINAL = Set.of(CLOSED, CANCELLED);

    /** DB-stable code for this status. Equal to {@link #name()} by contract. */
    @Override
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

    @Override
    public boolean canTransitionTo(RestaurantOrderStatus next) {
        if (next == null || next == this) {
            return false;
        }
        return switch (this) {
            case OPEN -> next == SENT || next == PREPARING || next == READY
                    || next == SERVED || next == CLOSED || next == CANCELLED;
            case SENT -> next == IN_KITCHEN || next == PREPARING || next == READY
                    || next == SERVED || next == CLOSED || next == CANCELLED;
            case IN_KITCHEN -> next == PREPARING || next == READY
                    || next == SERVED || next == CLOSED || next == CANCELLED;
            case PREPARING -> next == READY || next == SERVED
                    || next == CLOSED || next == CANCELLED;
            case READY -> next == SERVED || next == CLOSED || next == CANCELLED;
            case SERVED -> next == BILLED || next == CLOSED || next == CANCELLED;
            case BILLED -> next == CLOSED || next == CANCELLED;
            case CLOSED, CANCELLED -> false;
        };
    }

    @Override
    public boolean isTerminal() {
        return TERMINAL.contains(this);
    }
}
