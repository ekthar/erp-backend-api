package com.none.erp.servicejob.domain.model;

import com.none.erp.shared.domain.status.TransitionableStatus;

import java.util.Locale;
import java.util.Set;

/**
 * Lifecycle status for a service job; carries the full schema vocabulary of
 * {@code service_jobs.status}. The API status gate accepts a subset, enforced
 * by the service. The name is persisted as-is.
 */
public enum ServiceJobStatus implements TransitionableStatus<ServiceJobStatus> {

    OPEN,
    IN_PROGRESS,
    READY,
    CLOSED,
    CANCELLED,
    RECEIVED,
    DIAGNOSING,
    DELIVERED;

    private static final Set<ServiceJobStatus> TERMINAL = Set.of(CLOSED, CANCELLED);

    /** DB-stable code for this status. Equal to {@link #name()} by contract. */
    @Override
    public String code() {
        return name();
    }

    /**
     * @throws IllegalArgumentException if the code does not map to a known status
     */
    public static ServiceJobStatus fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Service job status code must not be null");
        }
        return ServiceJobStatus.valueOf(code.trim().toUpperCase(Locale.ROOT));
    }

    @Override
    public boolean canTransitionTo(ServiceJobStatus next) {
        if (next == null || next == this) {
            return false;
        }
        return switch (this) {
            case OPEN -> next == RECEIVED || next == DIAGNOSING || next == IN_PROGRESS
                    || next == READY || next == CLOSED || next == CANCELLED;
            case RECEIVED -> next == DIAGNOSING || next == IN_PROGRESS
                    || next == READY || next == CLOSED || next == CANCELLED;
            case DIAGNOSING -> next == IN_PROGRESS || next == READY
                    || next == CLOSED || next == CANCELLED;
            case IN_PROGRESS -> next == DIAGNOSING || next == READY
                    || next == CLOSED || next == CANCELLED;
            case READY -> next == DELIVERED || next == CLOSED || next == CANCELLED;
            case DELIVERED -> next == CLOSED || next == CANCELLED;
            case CLOSED, CANCELLED -> false;
        };
    }

    @Override
    public boolean isTerminal() {
        return TERMINAL.contains(this);
    }
}
