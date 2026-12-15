package com.none.erp.sale.domain.model;

import com.none.erp.shared.domain.status.TransitionableStatus;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

/**
 * Lifecycle status for a POS {@link Sale}. The {@link #code()} of every constant equals
 * its {@code name()}, so persisted DB values and JSON contract strings are unchanged
 * ({@code DRAFT}, {@code PAYMENT_FAILED}, {@code COMPLETED}, {@code VOIDED}).
 */
public enum SaleStatus implements TransitionableStatus<SaleStatus> {

    DRAFT,
    PAYMENT_FAILED,
    COMPLETED,
    VOIDED;

    private static final Set<SaleStatus> FROM_DRAFT = EnumSet.of(COMPLETED, PAYMENT_FAILED, VOIDED);
    private static final Set<SaleStatus> FROM_PAYMENT_FAILED = EnumSet.of(COMPLETED, VOIDED);

    @Override
    public String code() {
        return name();
    }

    /**
     * Parses a persisted status code into the enum, case-insensitively to preserve the
     * previous {@code equalsIgnoreCase} comparison behavior at cross-module read sites.
     *
     * @throws IllegalArgumentException if the code does not map to a known status
     */
    public static SaleStatus fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Sale status code must not be null");
        }
        return SaleStatus.valueOf(code.trim().toUpperCase(Locale.ROOT));
    }

    @Override
    public boolean canTransitionTo(SaleStatus next) {
        if (next == null) {
            return false;
        }
        return switch (this) {
            case DRAFT -> FROM_DRAFT.contains(next);
            case PAYMENT_FAILED -> FROM_PAYMENT_FAILED.contains(next);
            case COMPLETED, VOIDED -> false;
        };
    }

    @Override
    public boolean isTerminal() {
        return this == COMPLETED || this == VOIDED;
    }

    /**
     * Whether a payment can be initiated against a sale in this state. Published for
     * cross-module reads (e.g. the payment module deciding if a Razorpay order may be
     * created) so callers never duplicate the raw {@code DRAFT}/{@code PAYMENT_FAILED}
     * literals.
     */
    public boolean acceptsPaymentInitiation() {
        return this == DRAFT || this == PAYMENT_FAILED;
    }
}
