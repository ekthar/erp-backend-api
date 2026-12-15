package com.none.erp.auth.infrastructure.persistence.jooq;

import com.none.erp.auth.domain.model.PasswordResetToken;
import com.none.erp.auth.domain.repository.PasswordResetTokenRepository;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqPasswordResetTokenRepository implements PasswordResetTokenRepository {
    private final DSLContext dsl;

    public JooqPasswordResetTokenRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public void invalidateActiveForUser(Long userId, OffsetDateTime now) {
        dsl.update(table("password_reset_tokens"))
                .set(field("used", Boolean.class), true)
                .where(field("user_id", Long.class).eq(userId))
                .and(field("used", Boolean.class).eq(false))
                .and(field("expiry_date", OffsetDateTime.class).gt(now))
                .execute();
    }

    @Override
    public PasswordResetToken create(Long userId, String tokenHash, OffsetDateTime expiryDate, OffsetDateTime createdAt) {
        Record record = dsl.insertInto(table("password_reset_tokens"))
                .set(field("user_id", Long.class), userId)
                .set(field("token_hash", String.class), tokenHash)
                .set(field("expiry_date", OffsetDateTime.class), expiryDate)
                .set(field("used", Boolean.class), false)
                .set(field("created_at", OffsetDateTime.class), createdAt)
                // returning() on a plain table renders no RETURNING clause (empty
                // table.fields()); return the id and reload the row.
                .returning(field("id", Long.class))
                .fetchOne();
        if (record == null) {
            throw new IllegalStateException("Failed to create password reset token");
        }
        return dsl.selectFrom(table("password_reset_tokens"))
                .where(field("id", Long.class).eq(record.get(field("id", Long.class))))
                .fetchOptional()
                .map(this::map)
                .orElseThrow(() -> new IllegalStateException("Password reset token was not reloaded after insert"));
    }

    @Override
    public Optional<PasswordResetToken> findByTokenHashAndUsedFalse(String tokenHash) {
        return dsl.selectFrom(table("password_reset_tokens"))
                .where(field("token_hash", String.class).eq(tokenHash))
                .and(field("used", Boolean.class).eq(false))
                .fetchOptional()
                .map(this::map);
    }

    @Override
    public boolean consumeIfValid(Long tokenId, OffsetDateTime now) {
        return dsl.update(table("password_reset_tokens"))
                .set(field("used", Boolean.class), true)
                .where(field("id", Long.class).eq(tokenId))
                .and(field("used", Boolean.class).eq(false))
                .and(field("expiry_date", OffsetDateTime.class).gt(now))
                .execute() == 1;
    }

    @Override
    public long countCreatedSince(Long userId, OffsetDateTime since) {
        Long count = dsl.selectCount()
                .from(table("password_reset_tokens"))
                .where(field("user_id", Long.class).eq(userId))
                .and(field("created_at", OffsetDateTime.class).ge(since))
                .fetchOne(0, Long.class);
        return count == null ? 0L : count;
    }

    private PasswordResetToken map(Record record) {
        PasswordResetToken token = PasswordResetToken.create(
                record.get("user_id", Long.class),
                record.get("token_hash", String.class),
                record.get("expiry_date", OffsetDateTime.class),
                record.get("used", Boolean.class),
                record.get("created_at", OffsetDateTime.class)
        );
        token.setId(record.get("id", Long.class));
        return token;
    }
}
