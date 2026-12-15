package com.none.erp.inventory.domain.model;

import java.util.Locale;

/**
 * Vocabulary of {@code inventory_movements.movement_type}. Inbound types post a
 * positive quantity, outbound types a negative one; the remaining types accept
 * either sign. The name is persisted as-is, so {@link #name()} doubles as the code.
 */
public enum MovementType {

    IN,
    OUT,
    RETURN,
    RECEIVED,
    ADJUSTMENT,
    TRANSFER,
    SALE,
    DAMAGE,
    REVERSAL;

    /** DB-stable code for this movement type. Equal to {@link #name()} by contract. */
    public String code() {
        return name();
    }

    /** Whether movements of this type must carry a positive quantity. */
    public boolean isInbound() {
        return this == IN || this == RETURN || this == RECEIVED;
    }

    /** Whether movements of this type must carry a negative quantity. */
    public boolean isOutbound() {
        return this == OUT || this == SALE || this == DAMAGE;
    }

    /**
     * @throws IllegalArgumentException if the code does not map to a known movement type
     */
    public static MovementType fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Movement type code must not be null");
        }
        return MovementType.valueOf(code.trim().toUpperCase(Locale.ROOT));
    }
}
