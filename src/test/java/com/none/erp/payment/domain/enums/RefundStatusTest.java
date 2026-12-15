package com.none.erp.payment.domain.enums;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RefundStatusTest {

    @Test
    void codeEqualsNameForEveryConstant() {
        for (RefundStatus status : RefundStatus.values()) {
            assertThat(status.code()).isEqualTo(status.name());
        }
    }

    @Test
    void fromCodeRoundTripsEveryConstant() {
        for (RefundStatus status : RefundStatus.values()) {
            assertThat(RefundStatus.fromCode(status.code())).isEqualTo(status);
        }
    }

    @Test
    void fromCodeIsCaseInsensitivePreservingEqualsIgnoreCaseBehavior() {
        assertThat(RefundStatus.fromCode("processed")).isEqualTo(RefundStatus.PROCESSED);
        assertThat(RefundStatus.fromCode("Processing")).isEqualTo(RefundStatus.PROCESSING);
        assertThat(RefundStatus.fromCode("approved")).isEqualTo(RefundStatus.APPROVED);
    }

    @Test
    void fromCodeRejectsUnknownAndNull() {
        assertThatThrownBy(() -> RefundStatus.fromCode("REVERSED"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RefundStatus.fromCode(null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void pendingAuthorizationMayApproveOrReject() {
        assertThat(RefundStatus.PENDING_AUTHORIZATION.canTransitionTo(RefundStatus.APPROVED)).isTrue();
        assertThat(RefundStatus.PENDING_AUTHORIZATION.canTransitionTo(RefundStatus.REJECTED)).isTrue();
        assertThat(RefundStatus.PENDING_AUTHORIZATION.canTransitionTo(RefundStatus.PROCESSING)).isFalse();
        assertThat(RefundStatus.PENDING_AUTHORIZATION.canTransitionTo(RefundStatus.PROCESSED)).isFalse();
        assertThat(RefundStatus.PENDING_AUTHORIZATION.canTransitionTo(RefundStatus.FAILED)).isFalse();
    }

    @Test
    void approvedMayProcessOrProcessedOrFail() {
        assertThat(RefundStatus.APPROVED.canTransitionTo(RefundStatus.PROCESSING)).isTrue();
        assertThat(RefundStatus.APPROVED.canTransitionTo(RefundStatus.PROCESSED)).isTrue();
        assertThat(RefundStatus.APPROVED.canTransitionTo(RefundStatus.FAILED)).isTrue();
        assertThat(RefundStatus.APPROVED.canTransitionTo(RefundStatus.APPROVED)).isFalse();
        assertThat(RefundStatus.APPROVED.canTransitionTo(RefundStatus.REJECTED)).isFalse();
    }

    @Test
    void processingMayProcessedOrFailOnly() {
        assertThat(RefundStatus.PROCESSING.canTransitionTo(RefundStatus.PROCESSED)).isTrue();
        assertThat(RefundStatus.PROCESSING.canTransitionTo(RefundStatus.FAILED)).isTrue();
        assertThat(RefundStatus.PROCESSING.canTransitionTo(RefundStatus.APPROVED)).isFalse();
        assertThat(RefundStatus.PROCESSING.canTransitionTo(RefundStatus.REJECTED)).isFalse();
    }

    @Test
    void terminalStatesRejectAllTransitions() {
        for (RefundStatus next : RefundStatus.values()) {
            assertThat(RefundStatus.PROCESSED.canTransitionTo(next)).isFalse();
            assertThat(RefundStatus.REJECTED.canTransitionTo(next)).isFalse();
            assertThat(RefundStatus.FAILED.canTransitionTo(next)).isFalse();
        }
        assertThat(RefundStatus.PROCESSED.isTerminal()).isTrue();
        assertThat(RefundStatus.REJECTED.isTerminal()).isTrue();
        assertThat(RefundStatus.FAILED.isTerminal()).isTrue();
        assertThat(RefundStatus.PENDING_AUTHORIZATION.isTerminal()).isFalse();
        assertThat(RefundStatus.APPROVED.isTerminal()).isFalse();
        assertThat(RefundStatus.PROCESSING.isTerminal()).isFalse();
    }

    @Test
    void canTransitionToNullIsFalse() {
        assertThat(RefundStatus.APPROVED.canTransitionTo(null)).isFalse();
    }
}
