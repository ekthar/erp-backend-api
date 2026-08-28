package com.none.erp.auth.application.service;

import com.none.erp.communication.infrastructure.crypto.TokenHasher;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.UUID;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

/**
 * Owns the refresh-token lifecycle: issuance, rotation, revocation, and reuse detection. Splitting
 * this out of {@link AuthenticationApplicationService} keeps the highest-risk credential flow in one
 * cohesive, independently testable place.
 *
 * <p>The raw token is a 256-bit random value returned to the client exactly once. Only its SHA-256
 * hash is persisted (the {@code token_hash} column), matching how OTP and password-reset tokens are
 * stored, so a database read never yields a usable credential. Every refresh rotates the token: the
 * presented token is revoked and a fresh one is issued in the same {@code token_family}. Presenting a
 * token that has already been rotated or revoked is treated as theft and revokes the entire family.
 */
@Service
public class RefreshTokenService {

    private static final int TOKEN_BYTES = 32;
    private static final int LIFETIME_DAYS = 7;

    private final DSLContext dsl;
    private final SecureRandom secureRandom = new SecureRandom();

    public RefreshTokenService(DSLContext dsl) {
        this.dsl = dsl;
    }

    /**
     * Issues the first refresh token of a new family for a freshly authenticated session and returns
     * the raw token (the only time it exists outside the client).
     */
    @Transactional
    public String issue(Long userId, String deviceInfo, String ipAddress) {
        return insertToken(userId, UUID.randomUUID(), deviceInfo, ipAddress);
    }

    /**
     * Validates a presented refresh token and rotates it. On success the presented token is revoked
     * and a new token in the same family is returned. If the presented token is unknown, expired, or
     * already rotated/revoked, the call fails; in the already-seen-but-invalid case the whole family
     * is revoked to contain a possible replay of a stolen token.
     */
    @Transactional
    public Rotation rotate(String presentedToken, String deviceInfo, String ipAddress) {
        String presentedHash = TokenHasher.sha256(presentedToken);

        Record record = dsl.selectFrom(table("user_refresh_tokens"))
                .where(field("token_hash", String.class).eq(presentedHash))
                .fetchOptional()
                .orElseThrow(() -> new BadCredentialsException("Invalid or expired refresh token"));

        UUID family = record.get("token_family", UUID.class);
        boolean revoked = Boolean.TRUE.equals(record.get("revoked", Boolean.class));
        boolean expired = record.get("expires_at", OffsetDateTime.class).isBefore(OffsetDateTime.now());
        boolean alreadyRotated = record.get("replaced_by_id", Long.class) != null;

        if (revoked || alreadyRotated) {
            // A token that was already retired is being presented again: assume the lineage is
            // compromised and revoke every live token in the family.
            revokeFamily(family);
            throw new BadCredentialsException("Refresh token reuse detected");
        }
        if (expired) {
            throw new BadCredentialsException("Invalid or expired refresh token");
        }

        Long userId = record.get("user_id", Long.class);
        Long currentId = record.get("id", Long.class);

        String newRawToken = insertToken(userId, family, deviceInfo, ipAddress);
        Long newId = dsl.select(field("id", Long.class))
                .from(table("user_refresh_tokens"))
                .where(field("token_hash", String.class).eq(TokenHasher.sha256(newRawToken)))
                .fetchOne(field("id", Long.class));

        dsl.update(table("user_refresh_tokens"))
                .set(field("revoked"), true)
                .set(field("rotated_at"), OffsetDateTime.now())
                .set(field("replaced_by_id"), newId)
                .where(field("id", Long.class).eq(currentId))
                .execute();

        return new Rotation(userId, newRawToken);
    }

    /** Revokes a single token (logout of one device). Unknown tokens are silently ignored. */
    @Transactional
    public void revoke(String presentedToken) {
        dsl.update(table("user_refresh_tokens"))
                .set(field("revoked"), true)
                .where(field("token_hash", String.class).eq(TokenHasher.sha256(presentedToken)))
                .and(field("revoked", Boolean.class).eq(false))
                .execute();
    }

    private void revokeFamily(UUID family) {
        dsl.update(table("user_refresh_tokens"))
                .set(field("revoked"), true)
                .where(field("token_family", UUID.class).eq(family))
                .and(field("revoked", Boolean.class).eq(false))
                .execute();
    }

    private String insertToken(Long userId, UUID family, String deviceInfo, String ipAddress) {
        String rawToken = generateRawToken();
        dsl.insertInto(table("user_refresh_tokens"))
                .set(field("user_id"), userId)
                .set(field("token_hash"), TokenHasher.sha256(rawToken))
                .set(field("token_family"), family)
                .set(field("device_info"), deviceInfo)
                .set(field("ip_address"), ipAddress)
                .set(field("expires_at"), OffsetDateTime.now().plusDays(LIFETIME_DAYS))
                .set(field("revoked"), false)
                .set(field("created_at"), OffsetDateTime.now())
                .execute();
        return rawToken;
    }

    private String generateRawToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    /** Result of a successful rotation: the owning user and the freshly minted raw token. */
    public record Rotation(Long userId, String rawToken) {
    }
}
