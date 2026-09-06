package com.none.erp.auth.infrastructure.persistence.jooq;

import com.none.erp.auth.domain.repository.RefreshTokenRepository;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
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
        insertToken(userId, tokenHash, tokenFamily, deviceInfo, ipAddress, expiresAt, createdAt, null, null);
    }

    @Override
    public void insertToken(Long userId, String tokenHash, UUID tokenFamily, String deviceInfo, String ipAddress,
                            OffsetDateTime expiresAt, OffsetDateTime createdAt, String deviceName,
                            OffsetDateTime lastUsedAt) {
        dsl.insertInto(table("user_refresh_tokens"))
                .set(field("user_id"), userId)
                .set(field("token_hash"), tokenHash)
                .set(field("token_family"), tokenFamily)
                .set(field("device_info"), deviceInfo)
                .set(field("ip_address"), ipAddress)
                .set(field("expires_at"), expiresAt)
                .set(field("revoked"), false)
                .set(field("created_at"), createdAt)
                .set(field("device_name"), deviceName)
                .set(field("last_used_at"), lastUsedAt)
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

    @Override
    public List<SessionRow> findActiveSessions(Long userId) {
        return dsl.select(sessionColumns())
                .from(table("user_refresh_tokens"))
                .where(field("user_id", Long.class).eq(userId))
                .and(field("revoked", Boolean.class).eq(false))
                .and(field("expires_at", OffsetDateTime.class).gt(OffsetDateTime.now()))
                .orderBy(field("created_at", OffsetDateTime.class).desc())
                .fetch(record -> new SessionRow(
                        record.get("id", Long.class),
                        record.get("device_name", String.class),
                        record.get("device_info", String.class),
                        record.get("ip_address", String.class),
                        record.get("created_at", OffsetDateTime.class),
                        record.get("last_used_at", OffsetDateTime.class),
                        record.get("expires_at", OffsetDateTime.class)));
    }

    @Override
    public Optional<SessionRow> findSessionForUser(Long userId, Long sessionId) {
        return dsl.select(sessionColumns())
                .from(table("user_refresh_tokens"))
                .where(field("user_id", Long.class).eq(userId))
                .and(field("id", Long.class).eq(sessionId))
                .fetchOptional(record -> new SessionRow(
                        record.get("id", Long.class),
                        record.get("device_name", String.class),
                        record.get("device_info", String.class),
                        record.get("ip_address", String.class),
                        record.get("created_at", OffsetDateTime.class),
                        record.get("last_used_at", OffsetDateTime.class),
                        record.get("expires_at", OffsetDateTime.class)));
    }

    @Override
    public int revokeSessionForUser(Long userId, Long sessionId) {
        // Scoped by user_id as defence in depth: a session id owned by someone else can
        // never be revoked through this path.
        return dsl.update(table("user_refresh_tokens"))
                .set(field("revoked"), true)
                .where(field("id", Long.class).eq(sessionId))
                .and(field("user_id", Long.class).eq(userId))
                .and(field("revoked", Boolean.class).eq(false))
                .execute();
    }

    @Override
    public int revokeAllExceptForUser(Long userId, Long keepSessionId) {
        var query = dsl.update(table("user_refresh_tokens"))
                .set(field("revoked"), true)
                .where(field("user_id", Long.class).eq(userId))
                .and(field("revoked", Boolean.class).eq(false));
        if (keepSessionId != null) {
            query = query.and(field("id", Long.class).ne(keepSessionId));
        }
        return query.execute();
    }

    private static org.jooq.Field<?>[] sessionColumns() {
        return new org.jooq.Field<?>[]{
                field("id", Long.class),
                field("device_name", String.class),
                field("device_info", String.class),
                field("ip_address", String.class),
                field("created_at", OffsetDateTime.class),
                field("last_used_at", OffsetDateTime.class),
                field("expires_at", OffsetDateTime.class)};
    }
}
