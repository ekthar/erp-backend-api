package com.none.erp.auth.job;

import com.none.erp.auth.domain.repository.TwoFactorChallengeRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * Bounded cleanup for the {@code two_factor_challenges} table. Rows are only ever transitioned to
 * consumed during normal operation, so without a reaper the table would grow without limit. This
 * scheduled job follows the same pattern as {@code CommunicationDeliveryJob.purgeExpiredMessages}:
 * a fixed-delay sweep that deletes rows past a retention window measured from their expiry.
 *
 * <p>Cleanup is org-agnostic (purely by expiry time) because an expired or long-consumed challenge
 * carries no live security value for any tenant. A retention grace period is applied on top of the
 * expiry so a challenge is never deleted while it could still be verified.
 */
@Component
public class TwoFactorChallengeReaper {

    private static final Logger log = LoggerFactory.getLogger(TwoFactorChallengeReaper.class);

    private final TwoFactorChallengeRepository challengeRepository;

    public TwoFactorChallengeReaper(TwoFactorChallengeRepository challengeRepository) {
        this.challengeRepository = challengeRepository;
    }

    @Scheduled(fixedDelayString = "${auth.two-factor.reaper-fixed-delay-ms:600000}")
    public void purgeExpiredChallenges() {
        int retentionHours = 24;
        OffsetDateTime cutoff = OffsetDateTime.now(ZoneOffset.UTC).minusHours(retentionHours);
        int purged = challengeRepository.deleteExpiredBefore(cutoff);
        if (purged > 0) {
            log.info("Purged {} two-factor challenges expired before {}", purged, cutoff);
        }
    }
}
