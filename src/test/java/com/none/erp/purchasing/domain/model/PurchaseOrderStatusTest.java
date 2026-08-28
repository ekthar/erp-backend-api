package com.none.erp.purchasing.domain.model;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PurchaseOrderStatusTest {

    @Test
    void codeEqualsNameForEveryConstant() {
        for (PurchaseOrderStatus status : PurchaseOrderStatus.values()) {
            assertThat(status.code()).isEqualTo(status.name());
        }
    }

    @Test
    void fromCodeRoundTripsAndIsCaseInsensitive() {
        assertThat(PurchaseOrderStatus.fromCode("DRAFT")).isEqualTo(PurchaseOrderStatus.DRAFT);
        assertThat(PurchaseOrderStatus.fromCode(" approved ")).isEqualTo(PurchaseOrderStatus.APPROVED);
    }

    @Test
    void fromCodeRejectsUnknownAndNull() {
        assertThatThrownBy(() -> PurchaseOrderStatus.fromCode("CANCELLED"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PurchaseOrderStatus.fromCode(null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void draftMayTransitionToApprovedOnly() {
        assertThat(PurchaseOrderStatus.DRAFT.canTransitionTo(PurchaseOrderStatus.APPROVED)).isTrue();
        assertThat(PurchaseOrderStatus.DRAFT.canTransitionTo(PurchaseOrderStatus.DRAFT)).isFalse();
        assertThat(PurchaseOrderStatus.DRAFT.canTransitionTo(null)).isFalse();
    }

    @Test
    void approvedIsTerminal() {
        assertThat(PurchaseOrderStatus.APPROVED.isTerminal()).isTrue();
        assertThat(PurchaseOrderStatus.APPROVED.canTransitionTo(PurchaseOrderStatus.DRAFT)).isFalse();
        assertThat(PurchaseOrderStatus.APPROVED.canTransitionTo(PurchaseOrderStatus.APPROVED)).isFalse();
        assertThat(PurchaseOrderStatus.DRAFT.isTerminal()).isFalse();
    }
}
