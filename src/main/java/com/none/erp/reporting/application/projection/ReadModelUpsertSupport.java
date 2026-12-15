package com.none.erp.reporting.application.projection;

import java.math.BigDecimal;

/**
 * Reusable measure-accumulation helpers shared by all projectors, so a new projector adds
 * rows without re-implementing null-safety and scaling boilerplate. Keeps projector code
 * focused purely on "which measures come from which event field".
 */
public final class ReadModelUpsertSupport {

    /** Money measures are stored at 2 decimal places to match the read-model columns. */
    public static final int MONEY_SCALE = 2;

    /** Quantity measures are stored at 3 decimal places to match the read-model columns. */
    public static final int QUANTITY_SCALE = 3;

    private ReadModelUpsertSupport() {
    }

    /** @return the value or ZERO, scaled to money precision (HALF_UP). Never null. */
    public static BigDecimal money(BigDecimal value) {
        return scale(value, MONEY_SCALE);
    }

    /** @return the value or ZERO, scaled to quantity precision (HALF_UP). Never null. */
    public static BigDecimal quantity(BigDecimal value) {
        return scale(value, QUANTITY_SCALE);
    }

    private static BigDecimal scale(BigDecimal value, int scale) {
        BigDecimal safe = value == null ? BigDecimal.ZERO : value;
        return safe.setScale(scale, java.math.RoundingMode.HALF_UP);
    }
}
