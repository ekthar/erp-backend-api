package com.none.erp.auth.infrastructure.persistence.jooq;

import com.none.erp.auth.domain.repository.RefreshTokenRepository;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqRefreshTokenRepository implements RefreshTokenRepository {

    private final DSLContext dsl;

    public JooqRefreshTokenRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public void revokeAllForUser(Long userId) {
        dsl.update(table("user_refresh_tokens"))
                .set(field("revoked", Boolean.class), true)
                .where(field("user_id", Long.class).eq(userId))
                .and(field("revoked", Boolean.class).eq(false))
                .execute();
    }

    @Override
    public void revokeAllForUserInOrganization(Long userId, Long organizationId) {
        dsl.update(table("user_refresh_tokens"))
                .set(field("revoked"), true)
                .where(field("user_id", Long.class).eq(userId))
                .and(field("user_id", Long.class).in(
                        dsl.select(field("id", Long.class))
                                .from(table("users"))
                                .where(field("organization_id", Long.class).eq(organizationId))))
                .and(field("revoked", Boolean.class).eq(false))
                .execute();
    }

    @Override
    public Optional<RefreshTokenRow> findByTokenHash(String tokenHash) {
        return dsl.selectFrom(table("user_refresh_tokens"))
                .where(field("token_hash", String.class).eq(tokenHash))
                .fetchOptional()
                .map(record -> new RefreshTokenRow(
                        record.get("id", Long.class),
                        record.get("user_id", Long.class),
                        record.get("token_family", UUID.class),
                        record.get("revoked", Boolean.class),
                        record.get("expires_at", OffsetDateTime.class),
                        record.get("replaced_by_id", Long.class)));
    }

    @Override
    public Long findIdByTokenHash(String tokenHash) {
        return dsl.select(field("id", Long.class))
                .from(table("user_refresh_tokens"))
                .where(field("token_hash", String.class).eq(tokenHash))
                .fetchOne(field("id", Long.class));
    }

    @Override
    public void insertToken(Long userId, String tokenHash, UUID tokenFamily, String deviceInfo, String ipAddress,
                            OffsetDateTime expiresAt, OffsetDateTime createdAt) {
        dsl.insertInto(table("user_refresh_tokens"))
                .set(field("user_id"), userId)
                .set(field("token_hash"), tokenHash)
                .set(field("token_family"), tokenFamily)
                .set(field("device_info"), deviceInfo)
                .set(field("ip_address"), ipAddress)
                .set(field("expires_at"), expiresAt)
                .set(field("revoked"), false)
                .set(field("created_at"), createdAt)
                .execute();
    }

    @Override
    public int markReplaced(Long tokenId, Long replacedById, OffsetDateTime rotatedAt) {
        // Single conditional UPDATE: the check-and-mark is atomic, so a token being rotated twice
        // concurrently (or replayed after rotation) can only ever claim it once.
        return dsl.update(table("user_refresh_tokens"))
                .set(field("revoked"), true)
                .set(field("rotated_at"), rotatedAt)
                .set(field("replaced_by_id"), replacedById)
                .where(field("id", Long.class).eq(tokenId))
                .and(field("revoked", Boolean.class).eq(false))
                .and(field("replaced_by_id").isNull())
                .execute();
    }

    @Override
    public void revokeByTokenHash(String tokenHash) {
        dsl.update(table("user_refresh_tokens"))
                .set(field("revoked"), true)
                .where(field("token_hash", String.class).eq(tokenHash))
                .and(field("revoked", Boolean.class).eq(false))
                .execute();
    }

    @Override
    public void revokeFamily(UUID tokenFamily) {
        dsl.update(table("user_refresh_tokens"))
                .set(field("revoked"), true)
                .where(field("token_family", UUID.class).eq(tokenFamily))
                .and(field("revoked", Boolean.class).eq(false))
                .execute();
    }
}
