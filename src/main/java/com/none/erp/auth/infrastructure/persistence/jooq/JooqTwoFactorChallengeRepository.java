package com.none.erp.auth.infrastructure.persistence.jooq;

import com.none.erp.auth.domain.model.TwoFactorChallenge;
import com.none.erp.auth.domain.repository.TwoFactorChallengeRepository;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqTwoFactorChallengeRepository implements TwoFactorChallengeRepository {

    private final DSLContext dsl;

    public JooqTwoFactorChallengeRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public TwoFactorChallenge create(TwoFactorChallenge challenge) {
        Long generatedId = dsl.insertInto(table("two_factor_challenges"))
                .set(field("challenge_ref"), challenge.getChallengeRef())
                .set(field("user_id"), challenge.getUserId())
                .set(field("organization_id"), challenge.getOrganizationId())
                .set(field("code_hash"), challenge.getCodeHash())
                .set(field("purpose"), challenge.getPurpose())
                .set(field("expires_at"), challenge.getExpiresAt())
                .set(field("consumed_at"), challenge.getConsumedAt())
                .set(field("attempt_count"), challenge.getAttemptCount())
                .set(field("created_at"), challenge.getCreatedAt())
                .returning(field("id", Long.class))
                .fetchOptional()
                .orElseThrow(() -> new IllegalStateException("Two-factor challenge insert did not return the generated id"))
                .get("id", Long.class);
        return new TwoFactorChallenge(
                generatedId,
                challenge.getChallengeRef(),
                challenge.getUserId(),
                challenge.getOrganizationId(),
                challenge.getCodeHash(),
                challenge.getPurpose(),
                challenge.getExpiresAt(),
                challenge.getConsumedAt(),
                challenge.getAttemptCount(),
                challenge.getCreatedAt());
    }

    @Override
    public Optional<TwoFactorChallenge> findByChallengeRef(String challengeRef) {
        return dsl.selectFrom(table("two_factor_challenges"))
                .where(field("challenge_ref", String.class).eq(challengeRef))
                .fetchOptional()
                .map(r -> new TwoFactorChallenge(
                        r.get("id", Long.class),
                        r.get("challenge_ref", String.class),
                        r.get("user_id", Long.class),
                        r.get("organization_id", Long.class),
                        r.get("code_hash", String.class),
                        r.get("purpose", String.class),
                        r.get("expires_at", OffsetDateTime.class),
                        r.get("consumed_at", OffsetDateTime.class),
                        r.get("attempt_count", Integer.class),
                        r.get("created_at", OffsetDateTime.class)
                ));
    }

    @Override
    public int markConsumed(Long id, Long organizationId, OffsetDateTime consumedAt) {
        // Conditional on an unconsumed row: two concurrent correct submissions race on this single
        // UPDATE and exactly one of them can affect a row.
        return dsl.update(table("two_factor_challenges"))
                .set(field("consumed_at"), consumedAt)
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .and(field("consumed_at").isNull())
                .execute();
    }

    @Override
    public int incrementAttemptIfOpen(Long id, Long organizationId, int maxAttempts) {
        // Guarded increment: the WHERE clause is evaluated atomically against the current row, so
        // the counter can never be driven past maxAttempts by concurrent submissions. Postgres
        // RETURNING reads back the post-update count in the same round trip.
        return dsl.update(table("two_factor_challenges"))
                .set(field("attempt_count"), field("attempt_count", Integer.class).plus(1))
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .and(field("consumed_at").isNull())
                .and(field("attempt_count", Integer.class).lt(maxAttempts))
                .returning(field("attempt_count", Integer.class))
                .fetchOptional()
                .map(record -> record.get("attempt_count", Integer.class))
                .orElse(0);
    }

    @Override
    public void consumePendingForUser(Long userId, Long organizationId, OffsetDateTime consumedAt) {
        dsl.update(table("two_factor_challenges"))
                .set(field("consumed_at"), consumedAt)
                .where(field("user_id", Long.class).eq(userId))
                .and(field("organization_id", Long.class).eq(organizationId))
                .and(field("consumed_at").isNull())
                .execute();
    }

    @Override
    public int deleteExpiredBefore(OffsetDateTime cutoff) {
        return dsl.deleteFrom(table("two_factor_challenges"))
                .where(field("expires_at", OffsetDateTime.class).le(cutoff))
                .execute();
    }
}
