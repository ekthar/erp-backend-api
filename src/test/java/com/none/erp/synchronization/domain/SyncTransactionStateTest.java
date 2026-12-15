package com.none.erp.synchronization.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SyncTransactionStateTest {

    @Test
    void pendingMayBeClaimedFailedOrConflicted() {
        assertThat(SyncTransactionState.PENDING.canTransitionTo(SyncTransactionState.PROCESSING)).isTrue();
        assertThat(SyncTransactionState.PENDING.canTransitionTo(SyncTransactionState.FAILED)).isTrue();
        assertThat(SyncTransactionState.PENDING.canTransitionTo(SyncTransactionState.CONFLICT)).isTrue();
        assertThat(SyncTransactionState.PENDING.canTransitionTo(SyncTransactionState.APPLIED)).isFalse();
    }

    @Test
    void processingSettlesToAppliedFailedOrConflict() {
        assertThat(SyncTransactionState.PROCESSING.canTransitionTo(SyncTransactionState.APPLIED)).isTrue();
        assertThat(SyncTransactionState.PROCESSING.canTransitionTo(SyncTransactionState.FAILED)).isTrue();
        assertThat(SyncTransactionState.PROCESSING.canTransitionTo(SyncTransactionState.CONFLICT)).isTrue();
        assertThat(SyncTransactionState.PROCESSING.canTransitionTo(SyncTransactionState.PROCESSING)).isFalse();
    }

    @Test
    void failedMayBeRetried() {
        assertThat(SyncTransactionState.FAILED.canTransitionTo(SyncTransactionState.PENDING)).isTrue();
        assertThat(SyncTransactionState.FAILED.canTransitionTo(SyncTransactionState.PROCESSING)).isTrue();
    }

    @Test
    void terminalStatesCannotTransition() {
        assertThat(SyncTransactionState.APPLIED.isTerminal()).isTrue();
        assertThat(SyncTransactionState.DUPLICATE.isTerminal()).isTrue();
        assertThat(SyncTransactionState.CONFLICT.isTerminal()).isTrue();
        assertThat(SyncTransactionState.APPLIED.canTransitionTo(SyncTransactionState.PENDING)).isFalse();
        assertThat(SyncTransactionState.CONFLICT.canTransitionTo(SyncTransactionState.PROCESSING)).isFalse();
    }

    @Test
    void nonTerminalStatesReportNonTerminal() {
        assertThat(SyncTransactionState.PENDING.isTerminal()).isFalse();
        assertThat(SyncTransactionState.PROCESSING.isTerminal()).isFalse();
        assertThat(SyncTransactionState.FAILED.isTerminal()).isFalse();
    }
}
