package com.none.erp.sale.domain.model;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SaleStatusTest {

    @Test
    void codeEqualsNameForEveryConstant() {
        for (SaleStatus status : SaleStatus.values()) {
            assertThat(status.code()).isEqualTo(status.name());
        }
    }

    @Test
    void fromCodeRoundTripsEveryConstant() {
        for (SaleStatus status : SaleStatus.values()) {
            assertThat(SaleStatus.fromCode(status.code())).isEqualTo(status);
        }
    }

    @Test
    void fromCodeIsCaseInsensitiveAndTrims() {
        assertThat(SaleStatus.fromCode("  draft ")).isEqualTo(SaleStatus.DRAFT);
        assertThat(SaleStatus.fromCode("Payment_Failed")).isEqualTo(SaleStatus.PAYMENT_FAILED);
    }

    @Test
    void fromCodeRejectsUnknownAndNull() {
        assertThatThrownBy(() -> SaleStatus.fromCode("RETURNED"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SaleStatus.fromCode(null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void draftMayTransitionToCompletedPaymentFailedOrVoided() {
        assertThat(SaleStatus.DRAFT.canTransitionTo(SaleStatus.COMPLETED)).isTrue();
        assertThat(SaleStatus.DRAFT.canTransitionTo(SaleStatus.PAYMENT_FAILED)).isTrue();
        assertThat(SaleStatus.DRAFT.canTransitionTo(SaleStatus.VOIDED)).isTrue();
        assertThat(SaleStatus.DRAFT.canTransitionTo(SaleStatus.DRAFT)).isFalse();
    }

    @Test
    void paymentFailedMayTransitionToCompletedOrVoidedOnly() {
        assertThat(SaleStatus.PAYMENT_FAILED.canTransitionTo(SaleStatus.COMPLETED)).isTrue();
        assertThat(SaleStatus.PAYMENT_FAILED.canTransitionTo(SaleStatus.VOIDED)).isTrue();
        assertThat(SaleStatus.PAYMENT_FAILED.canTransitionTo(SaleStatus.DRAFT)).isFalse();
        assertThat(SaleStatus.PAYMENT_FAILED.canTransitionTo(SaleStatus.PAYMENT_FAILED)).isFalse();
    }

    @Test
    void terminalStatesRejectAllTransitions() {
        for (SaleStatus next : SaleStatus.values()) {
            assertThat(SaleStatus.COMPLETED.canTransitionTo(next)).isFalse();
            assertThat(SaleStatus.VOIDED.canTransitionTo(next)).isFalse();
        }
        assertThat(SaleStatus.COMPLETED.isTerminal()).isTrue();
        assertThat(SaleStatus.VOIDED.isTerminal()).isTrue();
        assertThat(SaleStatus.DRAFT.isTerminal()).isFalse();
        assertThat(SaleStatus.PAYMENT_FAILED.isTerminal()).isFalse();
    }

    @Test
    void canTransitionToNullIsFalse() {
        assertThat(SaleStatus.DRAFT.canTransitionTo(null)).isFalse();
    }

    @Test
    void acceptsPaymentInitiationOnlyForUnpaidStates() {
        assertThat(SaleStatus.DRAFT.acceptsPaymentInitiation()).isTrue();
        assertThat(SaleStatus.PAYMENT_FAILED.acceptsPaymentInitiation()).isTrue();
        assertThat(SaleStatus.COMPLETED.acceptsPaymentInitiation()).isFalse();
        assertThat(SaleStatus.VOIDED.acceptsPaymentInitiation()).isFalse();
    }
}
