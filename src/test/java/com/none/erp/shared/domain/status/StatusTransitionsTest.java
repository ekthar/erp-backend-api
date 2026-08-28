package com.none.erp.shared.domain.status;

import com.none.erp.sale.domain.model.SaleStatus;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StatusTransitionsTest {

    private static final class SampleException extends RuntimeException {
        SampleException() {
            super("illegal transition");
        }
    }

    @Test
    void requirePassesForAllowedTransition() {
        assertThatCode(() -> StatusTransitions.require(
                SaleStatus.DRAFT, SaleStatus.COMPLETED, SampleException::new))
                .doesNotThrowAnyException();
    }

    @Test
    void requireThrowsSuppliedExceptionForIllegalTransition() {
        assertThatThrownBy(() -> StatusTransitions.require(
                SaleStatus.COMPLETED, SaleStatus.VOIDED, SampleException::new))
                .isInstanceOf(SampleException.class)
                .hasMessageContaining("illegal transition");
    }

    @Test
    void requireThrowsWhenCurrentIsNull() {
        assertThatThrownBy(() -> StatusTransitions.require(
                null, SaleStatus.COMPLETED, SampleException::new))
                .isInstanceOf(SampleException.class);
    }
}
