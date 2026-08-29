package com.none.erp.register.domain.model;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RegisterSessionStatusTest {

    @Test
    void codeEqualsNameForEveryConstant() {
        for (RegisterSessionStatus status : RegisterSessionStatus.values()) {
            assertThat(status.code()).isEqualTo(status.name());
        }
    }

    @Test
    void fromCodeRoundTripsAndIsCaseInsensitive() {
        assertThat(RegisterSessionStatus.fromCode("OPEN")).isEqualTo(RegisterSessionStatus.OPEN);
        assertThat(RegisterSessionStatus.fromCode(" closed ")).isEqualTo(RegisterSessionStatus.CLOSED);
    }

    @Test
    void fromCodeRejectsUnknownAndNull() {
        assertThatThrownBy(() -> RegisterSessionStatus.fromCode("SUSPENDED"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RegisterSessionStatus.fromCode(null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void openMayOnlyClose() {
        assertThat(RegisterSessionStatus.OPEN.canTransitionTo(RegisterSessionStatus.CLOSED)).isTrue();
        assertThat(RegisterSessionStatus.OPEN.canTransitionTo(RegisterSessionStatus.OPEN)).isFalse();
    }

    @Test
    void closedIsTerminal() {
        assertThat(RegisterSessionStatus.CLOSED.canTransitionTo(RegisterSessionStatus.OPEN)).isFalse();
        assertThat(RegisterSessionStatus.CLOSED.canTransitionTo(RegisterSessionStatus.CLOSED)).isFalse();
        assertThat(RegisterSessionStatus.CLOSED.isTerminal()).isTrue();
        assertThat(RegisterSessionStatus.OPEN.isTerminal()).isFalse();
    }

    @Test
    void isOpenReflectsOpenState() {
        assertThat(RegisterSessionStatus.OPEN.isOpen()).isTrue();
        assertThat(RegisterSessionStatus.CLOSED.isOpen()).isFalse();
    }
}
