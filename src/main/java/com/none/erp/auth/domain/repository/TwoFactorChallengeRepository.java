package com.none.erp.auth.domain.repository;

import com.none.erp.auth.domain.model.TwoFactorChallenge;

import java.util.Optional;

/**
 * Port for persisting two-factor challenges. Every query is organization-scoped to preserve
 * tenant isolation.
 */
public interface TwoFactorChallengeRepository {

    TwoFactorChallenge create(TwoFactorChallenge challenge);

    /**
     * Looks up a challenge by its opaque, unguessable reference. Used during the pre-auth 2FA
     * verify step where no authenticated organization context exists yet; the reference itself
     * is a random UUID that scopes the lookup.
     */
    Optional<TwoFactorChallenge> findByChallengeRef(String challengeRef);

    /**
     * Marks a challenge consumed, scoped by both primary id and organization so the update can
     * never touch another tenant's row even if an id is somehow reused.
     */
    void markConsumed(Long id, Long organizationId, java.time.OffsetDateTime consumedAt);

    /** Increments the attempt counter, org-scoped for uniform tenant isolation. */
    void incrementAttempt(Long id, Long organizationId);

    /** Revokes (consumes) all not-yet-consumed challenges for a user; used on disable/force. */
    void consumePendingForUser(Long userId, Long organizationId, java.time.OffsetDateTime consumedAt);

    /**
     * Deletes challenges whose expiry is at or before the given instant, bounding table growth.
     * Cleanup is org-agnostic (purely by expiry time) so a single scheduled reaper covers all
     * tenants. Returns the number of rows purged.
     */
    int deleteExpiredBefore(java.time.OffsetDateTime cutoff);
}
