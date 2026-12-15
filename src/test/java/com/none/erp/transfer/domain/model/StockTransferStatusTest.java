package com.none.erp.transfer.domain.model;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StockTransferStatusTest {

    @Test
    void codeEqualsNameForEveryConstant() {
        for (StockTransferStatus status : StockTransferStatus.values()) {
            assertThat(status.code()).isEqualTo(status.name());
        }
    }

    @Test
    void fromCodeRoundTripsAndIsCaseInsensitive() {
        assertThat(StockTransferStatus.fromCode("DRAFT")).isEqualTo(StockTransferStatus.DRAFT);
        assertThat(StockTransferStatus.fromCode(" shipped ")).isEqualTo(StockTransferStatus.SHIPPED);
        assertThat(StockTransferStatus.fromCode("received")).isEqualTo(StockTransferStatus.RECEIVED);
    }

    @Test
    void fromCodeRejectsUnknownAndNull() {
        assertThatThrownBy(() -> StockTransferStatus.fromCode("CANCELLED"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> StockTransferStatus.fromCode(null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void draftMayOnlyShip() {
        assertThat(StockTransferStatus.DRAFT.canTransitionTo(StockTransferStatus.SHIPPED)).isTrue();
        assertThat(StockTransferStatus.DRAFT.canTransitionTo(StockTransferStatus.RECEIVED)).isFalse();
        assertThat(StockTransferStatus.DRAFT.canTransitionTo(StockTransferStatus.DRAFT)).isFalse();
    }

    @Test
    void shippedMayOnlyReceive() {
        assertThat(StockTransferStatus.SHIPPED.canTransitionTo(StockTransferStatus.RECEIVED)).isTrue();
        assertThat(StockTransferStatus.SHIPPED.canTransitionTo(StockTransferStatus.DRAFT)).isFalse();
        assertThat(StockTransferStatus.SHIPPED.canTransitionTo(StockTransferStatus.SHIPPED)).isFalse();
    }

    @Test
    void receivedIsTerminal() {
        for (StockTransferStatus next : StockTransferStatus.values()) {
            assertThat(StockTransferStatus.RECEIVED.canTransitionTo(next)).isFalse();
        }
        assertThat(StockTransferStatus.RECEIVED.isTerminal()).isTrue();
        assertThat(StockTransferStatus.DRAFT.isTerminal()).isFalse();
        assertThat(StockTransferStatus.SHIPPED.isTerminal()).isFalse();
    }
}
