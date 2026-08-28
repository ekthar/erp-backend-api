package com.none.erp.sale.domain.model;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SaleReturnStatusTest {

    @Test
    void codeEqualsName() {
        assertThat(SaleReturnStatus.COMPLETED.code()).isEqualTo("COMPLETED");
    }

    @Test
    void fromCodeRoundTripsAndIsCaseInsensitive() {
        assertThat(SaleReturnStatus.fromCode("COMPLETED")).isEqualTo(SaleReturnStatus.COMPLETED);
        assertThat(SaleReturnStatus.fromCode(" completed ")).isEqualTo(SaleReturnStatus.COMPLETED);
    }

    @Test
    void fromCodeRejectsUnknownAndNull() {
        assertThatThrownBy(() -> SaleReturnStatus.fromCode("DRAFT"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SaleReturnStatus.fromCode(null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void completedIsTerminalWithNoTransitions() {
        assertThat(SaleReturnStatus.COMPLETED.isTerminal()).isTrue();
        assertThat(SaleReturnStatus.COMPLETED.canTransitionTo(SaleReturnStatus.COMPLETED)).isFalse();
    }
}
