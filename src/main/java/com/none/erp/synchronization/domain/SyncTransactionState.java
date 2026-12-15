package com.none.erp.synchronization.domain;

import java.util.Set;

/**
 * Lifecycle of a queued offline transaction. A device uploads a transaction as {@link #PENDING};
 * the server-side processor claims it into {@link #PROCESSING} and then settles it into one of the
 * terminal states. {@link #DUPLICATE} and {@link #CONFLICT} are set on the upload path (idempotent
 * replay and sequence/payload mismatch respectively) and are never processed further.
 */
public enum SyncTransactionState {
    PENDING,
    PROCESSING,
    APPLIED,
    DUPLICATE,
    CONFLICT,
    FAILED;

    private static final Set<SyncTransactionState> TERMINAL = Set.of(APPLIED, DUPLICATE, CONFLICT);

    public boolean isTerminal() {
        return TERMINAL.contains(this);
    }

    public boolean canTransitionTo(SyncTransactionState next) {
        return switch (this) {
            case PENDING -> next == PROCESSING || next == FAILED || next == CONFLICT;
            // A claimed transaction is applied, conflicts, or fails; a transient failure returns to
            // PENDING so a later sweep can retry it.
            case PROCESSING -> next == APPLIED || next == FAILED || next == CONFLICT;
            case FAILED -> next == PROCESSING || next == PENDING;
            case APPLIED, DUPLICATE, CONFLICT -> false;
        };
    }

    public static SyncTransactionState fromCode(String code) {
        return SyncTransactionState.valueOf(code);
    }
}
