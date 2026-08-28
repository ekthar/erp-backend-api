package com.none.erp.accounting.domain.enums;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JournalEntryStatusTest {

    @Test
    void codeEqualsNameSoDbStringsStayStable() {
        assertThat(JournalEntryStatus.DRAFT.code()).isEqualTo("DRAFT");
        assertThat(JournalEntryStatus.POSTED.code()).isEqualTo("POSTED");
        assertThat(JournalEntryStatus.REVERSED.code()).isEqualTo("REVERSED");
    }

    @Test
    void draftCanTransitionToPosted() {
        assertThat(JournalEntryStatus.DRAFT.canTransitionTo(JournalEntryStatus.POSTED)).isTrue();
        assertThat(JournalEntryStatus.DRAFT.transitionTo(JournalEntryStatus.POSTED)).isEqualTo(JournalEntryStatus.POSTED);
    }

    @Test
    void postedCanTransitionToReversed() {
        assertThat(JournalEntryStatus.POSTED.canTransitionTo(JournalEntryStatus.REVERSED)).isTrue();
        assertThat(JournalEntryStatus.POSTED.transitionTo(JournalEntryStatus.REVERSED)).isEqualTo(JournalEntryStatus.REVERSED);
    }

    @Test
    void draftToReversedIsIllegal() {
        assertThat(JournalEntryStatus.DRAFT.canTransitionTo(JournalEntryStatus.REVERSED)).isFalse();
        assertThatThrownBy(() -> JournalEntryStatus.DRAFT.transitionTo(JournalEntryStatus.REVERSED))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void postedToPostedIsIllegal() {
        assertThat(JournalEntryStatus.POSTED.canTransitionTo(JournalEntryStatus.POSTED)).isFalse();
        assertThatThrownBy(() -> JournalEntryStatus.POSTED.transitionTo(JournalEntryStatus.POSTED))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void reversedIsTerminal() {
        assertThat(JournalEntryStatus.REVERSED.canTransitionTo(JournalEntryStatus.DRAFT)).isFalse();
        assertThat(JournalEntryStatus.REVERSED.canTransitionTo(JournalEntryStatus.POSTED)).isFalse();
        assertThat(JournalEntryStatus.REVERSED.canTransitionTo(JournalEntryStatus.REVERSED)).isFalse();
        assertThatThrownBy(() -> JournalEntryStatus.REVERSED.transitionTo(JournalEntryStatus.POSTED))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void canTransitionToNullIsFalse() {
        assertThat(JournalEntryStatus.DRAFT.canTransitionTo(null)).isFalse();
    }

    @Test
    void fromCodeParsesTrimmedUppercase() {
        assertThat(JournalEntryStatus.fromCode(" posted ")).isEqualTo(JournalEntryStatus.POSTED);
        assertThatThrownBy(() -> JournalEntryStatus.fromCode(" ")).isInstanceOf(IllegalArgumentException.class);
    }
}
