package com.none.erp.payment.domain.enums;

import com.none.erp.shared.domain.status.TransitionableStatus;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

/**
 * Lifecycle status for a payment refund. Relocated from {@code PaymentRefundDto} into the
 * payment domain so it sits alongside {@link PaymentStatus}. {@link #code()} equals
 * {@code name()} so persisted values are byte-identical to the previous {@code .name()}
 * writes.
 *
 * <p>{@code PROCESSING} is added as a first-class constant: {@code RazorpayRefundService}
 * already compares against the literal {@code PROCESSING} and the repository claim step
 * writes it, so representing it keeps behavior identical.
 */
public enum RefundStatus implements TransitionableStatus<RefundStatus> {

    PENDING_AUTHORIZATION,
    APPROVED,
    REJECTED,
    PROCESSING,
    PROCESSED,
    FAILED;

    private static final Set<RefundStatus> FROM_PENDING = EnumSet.of(APPROVED, REJECTED);
    private static final Set<RefundStatus> FROM_APPROVED = EnumSet.of(PROCESSING, PROCESSED, FAILED);
    private static final Set<RefundStatus> FROM_PROCESSING = EnumSet.of(PROCESSED, FAILED);

    @Override
    public String code() {
        return name();
    }

    /**
     * Parses a persisted status code case-insensitively to preserve the previous
     * {@code equalsIgnoreCase} comparison behavior in the gateway service.
     *
     * @throws IllegalArgumentException if the code does not map to a known status
     */
    public static RefundStatus fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Refund status code must not be null");
        }
        return RefundStatus.valueOf(code.trim().toUpperCase(Locale.ROOT));
    }

    @Override
    public boolean canTransitionTo(RefundStatus next) {
        if (next == null) {
            return false;
        }
        return switch (this) {
            case PENDING_AUTHORIZATION -> FROM_PENDING.contains(next);
            case APPROVED -> FROM_APPROVED.contains(next);
            case PROCESSING -> FROM_PROCESSING.contains(next);
            case PROCESSED, REJECTED, FAILED -> false;
        };
    }

    @Override
    public boolean isTerminal() {
        return this == PROCESSED || this == REJECTED || this == FAILED;
    }
}
