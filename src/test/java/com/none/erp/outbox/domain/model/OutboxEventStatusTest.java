package com.none.erp.outbox.domain.model;

import org.junit.jupiter.api.Test;

import static com.none.erp.outbox.domain.model.OutboxEventStatus.DEAD_LETTER;
import static com.none.erp.outbox.domain.model.OutboxEventStatus.FAILED;
import static com.none.erp.outbox.domain.model.OutboxEventStatus.PENDING;
import static com.none.erp.outbox.domain.model.OutboxEventStatus.PROCESSING;
import static com.none.erp.outbox.domain.model.OutboxEventStatus.PUBLISHED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OutboxEventStatusTest {

    @Test
    void codeEqualsNameSoDatabaseStringsStayStable() {
        for (OutboxEventStatus status : OutboxEventStatus.values()) {
            assertThat(status.code()).isEqualTo(status.name());
        }
        assertThat(PENDING.code()).isEqualTo("PENDING");
        assertThat(PROCESSING.code()).isEqualTo("PROCESSING");
        assertThat(PUBLISHED.code()).isEqualTo("PUBLISHED");
        assertThat(FAILED.code()).isEqualTo("FAILED");
        assertThat(DEAD_LETTER.code()).isEqualTo("DEAD_LETTER");
    }

    @Test
    void allowsTheDefinedTransitions() {
        assertThat(PENDING.canTransitionTo(PROCESSING)).isTrue();
        assertThat(PROCESSING.canTransitionTo(PUBLISHED)).isTrue();
        assertThat(PROCESSING.canTransitionTo(PENDING)).isTrue();
        assertThat(PROCESSING.canTransitionTo(FAILED)).isTrue();
        assertThat(PROCESSING.canTransitionTo(DEAD_LETTER)).isTrue();
        assertThat(FAILED.canTransitionTo(PENDING)).isTrue();
        assertThat(FAILED.canTransitionTo(PROCESSING)).isTrue();
        assertThat(FAILED.canTransitionTo(DEAD_LETTER)).isTrue();
        assertThat(DEAD_LETTER.canTransitionTo(PENDING)).isTrue();
    }

    @Test
    void rejectsIllegalTransitions() {
        assertThat(PENDING.canTransitionTo(PUBLISHED)).isFalse();
        assertThat(PENDING.canTransitionTo(DEAD_LETTER)).isFalse();
        assertThat(PUBLISHED.canTransitionTo(PENDING)).isFalse();
        assertThat(PUBLISHED.canTransitionTo(PROCESSING)).isFalse();
        assertThat(DEAD_LETTER.canTransitionTo(PROCESSING)).isFalse();
        assertThat(DEAD_LETTER.canTransitionTo(PUBLISHED)).isFalse();
        assertThat(FAILED.canTransitionTo(PUBLISHED)).isFalse();
        assertThat(PROCESSING.canTransitionTo(null)).isFalse();
    }

    @Test
    void fromCodeResolvesKnownCodesIncludingLegacyFailed() {
        assertThat(OutboxEventStatus.fromCode("PENDING")).isEqualTo(PENDING);
        assertThat(OutboxEventStatus.fromCode("FAILED")).isEqualTo(FAILED);
        assertThat(OutboxEventStatus.fromCode("DEAD_LETTER")).isEqualTo(DEAD_LETTER);
        assertThat(OutboxEventStatus.fromCode("  PUBLISHED  ")).isEqualTo(PUBLISHED);
    }

    @Test
    void fromCodeRejectsUnknownOrNullCodes() {
        assertThatThrownBy(() -> OutboxEventStatus.fromCode("NOPE"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> OutboxEventStatus.fromCode(null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
