package com.none.erp.auth.domain.model;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * A pending two-factor challenge. The one-time code is never held here in cleartext; only its
 * SHA-256 hash is persisted. A challenge is single-use (consumed), time-bound (expires), and
 * attempt-limited. Behaviour methods encapsulate those invariants.
 */
public class TwoFactorChallenge {

    private final Long id;
    private final String challengeRef;
    private final Long userId;
    private final Long organizationId;
    private final String codeHash;
    private final String purpose;
    private final OffsetDateTime expiresAt;
    private OffsetDateTime consumedAt;
    private int attemptCount;
    private final OffsetDateTime createdAt;

    public TwoFactorChallenge(Long id,
                              String challengeRef,
                              Long userId,
                              Long organizationId,
                              String codeHash,
                              String purpose,
                              OffsetDateTime expiresAt,
                              OffsetDateTime consumedAt,
                              int attemptCount,
                              OffsetDateTime createdAt) {
        this.id = id;
        this.challengeRef = challengeRef;
        this.userId = userId;
        this.organizationId = organizationId;
        this.codeHash = codeHash;
        this.purpose = purpose;
        this.expiresAt = expiresAt;
        this.consumedAt = consumedAt;
        this.attemptCount = attemptCount;
        this.createdAt = createdAt;
    }

    /** True when the challenge has passed its expiry instant. */
    public boolean isExpired() {
        return expiresAt == null || !expiresAt.isAfter(OffsetDateTime.now(ZoneOffset.UTC));
    }

    /** True once the challenge has been successfully consumed (single-use). */
    public boolean isConsumed() {
        return consumedAt != null;
    }

    /** Marks the challenge as consumed at the current instant. */
    public void markConsumed() {
        this.consumedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    /** Records a failed verification attempt and returns the new attempt count. */
    public int incrementAttempt() {
        this.attemptCount = this.attemptCount + 1;
        return this.attemptCount;
    }

    public Long getId() { return id; }
    public String getChallengeRef() { return challengeRef; }
    public Long getUserId() { return userId; }
    public Long getOrganizationId() { return organizationId; }
    public String getCodeHash() { return codeHash; }
    public String getPurpose() { return purpose; }
    public OffsetDateTime getExpiresAt() { return expiresAt; }
    public OffsetDateTime getConsumedAt() { return consumedAt; }
    public int getAttemptCount() { return attemptCount; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
}
