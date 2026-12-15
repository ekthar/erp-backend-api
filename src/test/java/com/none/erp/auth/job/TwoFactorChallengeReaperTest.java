package com.none.erp.auth.job;

import com.none.erp.auth.domain.repository.TwoFactorChallengeRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TwoFactorChallengeReaperTest {

    @Mock private TwoFactorChallengeRepository challengeRepository;

    @Test
    void purgeExpiredChallengesDeletesRowsBeforeRetentionCutoff() {
        when(challengeRepository.deleteExpiredBefore(any())).thenReturn(3);
        OffsetDateTime before = OffsetDateTime.now(ZoneOffset.UTC);

        new TwoFactorChallengeReaper(challengeRepository).purgeExpiredChallenges();

        ArgumentCaptor<OffsetDateTime> cutoff = ArgumentCaptor.forClass(OffsetDateTime.class);
        verify(challengeRepository).deleteExpiredBefore(cutoff.capture());
        // Cutoff is a retention window in the past, never the current instant.
        assertThat(cutoff.getValue()).isBefore(before);
    }

    @Test
    void purgeExpiredChallengesToleratesEmptyResult() {
        when(challengeRepository.deleteExpiredBefore(any())).thenReturn(0);

        new TwoFactorChallengeReaper(challengeRepository).purgeExpiredChallenges();

        verify(challengeRepository).deleteExpiredBefore(any());
    }
}
