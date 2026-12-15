package com.none.erp.pricing.application.service;

import com.none.erp.pricing.domain.exception.PricingExceptions;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Monetary and quantity arithmetic shared by the pricing collaborators. Centralised so the
 * scale/rounding contract (money = 2 dp HALF_UP, quantity = at most 6 dp) has exactly one
 * definition across price-list CRUD, price resolution and promotion evaluation.
 */
final class PricingMath {

    static final BigDecimal ONE_HUNDRED = new BigDecimal("100");

    private PricingMath() {
    }

    static BigDecimal money(BigDecimal value) {
        try {
            return value.setScale(2, RoundingMode.HALF_UP);
        } catch (ArithmeticException exception) {
            throw new PricingExceptions.Conflict("Invalid monetary value");
        }
    }

    static BigDecimal scaleQuantity(BigDecimal value) {
        try {
            return value.setScale(6, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException exception) {
            throw new PricingExceptions.Conflict(
                    "Quantity must have at most six decimal places");
        }
    }

    static BigDecimal percentOf(BigDecimal base, BigDecimal percent) {
        return base.multiply(percent).divide(ONE_HUNDRED, 2, RoundingMode.HALF_UP);
    }
}
