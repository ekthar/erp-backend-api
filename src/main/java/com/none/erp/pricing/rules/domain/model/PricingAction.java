package com.none.erp.pricing.rules.domain.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Set;

/**
 * A parsed, validated rule action ({@code action_json} in {@link RuleDefinition}).
 * {@link #applyTo(BigDecimal)} folds the action into the running effective price
 * during an evaluation.
 */
public record PricingAction(String type, BigDecimal value) {

    public static final String PERCENT_OFF = "PERCENT_OFF";
    public static final String AMOUNT_OFF = "AMOUNT_OFF";
    public static final String PRICE_OVERRIDE = "PRICE_OVERRIDE";
    public static final String BUNDLE_PRICE = "BUNDLE_PRICE";

    public static final Set<String> TYPES =
            Set.of(PERCENT_OFF, AMOUNT_OFF, PRICE_OVERRIDE, BUNDLE_PRICE);

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    /**
     * Applies this action to the running price. PERCENT_OFF and AMOUNT_OFF never
     * drop the price below zero; PRICE_OVERRIDE and BUNDLE_PRICE replace it.
     */
    public BigDecimal applyTo(BigDecimal price) {
        return switch (type) {
            case PERCENT_OFF -> price.subtract(
                            price.multiply(value).divide(HUNDRED, 4, RoundingMode.HALF_UP))
                    .max(BigDecimal.ZERO);
            case AMOUNT_OFF -> price.subtract(value).max(BigDecimal.ZERO);
            case PRICE_OVERRIDE, BUNDLE_PRICE -> value;
            default -> throw new IllegalStateException("Unhandled pricing action type: " + type);
        };
    }
}
