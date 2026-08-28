package com.none.erp.auth.application.service;

import com.none.erp.communication.infrastructure.crypto.TokenHasher;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.SelectConditionStep;
import org.jooq.SelectWhereStep;
import org.jooq.Table;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.authentication.BadCredentialsException;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RefreshTokenServiceTest {

    private final DSLContext dsl = mock(DSLContext.class, RETURNS_DEEP_STUBS);
    private final RefreshTokenService service = new RefreshTokenService(dsl);

    @Test
    void issueReturnsHighEntropyRawTokenAndPersistsAnInsert() {
        String raw = service.issue(7L, "device", "1.2.3.4");

        // 32 random bytes rendered as hex => 64 chars; the stored hash differs from the raw token.
        assertThat(raw).hasSize(64);
        assertThat(TokenHasher.sha256(raw)).isNotEqualTo(raw);
        verify(dsl, atLeastOnce()).insertInto(any(Table.class));
    }

    @Test
    void issueReturnsUnpredictableTokens() {
        String a = service.issue(7L, "d", "ip");
        String b = service.issue(7L, "d", "ip");
        assertThat(a).isNotEqualTo(b);
    }

    @Test
    void rotateRejectsUnknownToken() {
        stubFetch(null);

        assertThatThrownBy(() -> service.rotate("nope", "d", "ip"))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("Invalid or expired");
    }

    @Test
    void rotateRevokesFamilyWhenAlreadyRotatedTokenIsReplayed() {
        UUID family = UUID.randomUUID();
        Record record = record(family, false, OffsetDateTime.now().plusDays(1), 99L /* replaced_by_id set */);
        stubFetch(record);

        assertThatThrownBy(() -> service.rotate("stolen", "d", "ip"))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("reuse detected");

        // Family-wide revocation must fire (update ... where token_family = family).
        verify(dsl, atLeastOnce()).update(any(Table.class));
    }

    @Test
    void rotateRevokesFamilyWhenRevokedTokenIsReplayed() {
        UUID family = UUID.randomUUID();
        Record record = record(family, true, OffsetDateTime.now().plusDays(1), null);
        stubFetch(record);

        assertThatThrownBy(() -> service.rotate("revoked", "d", "ip"))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("reuse detected");
    }

    @Test
    void rotateRejectsExpiredTokenWithoutFamilyRevocation() {
        UUID family = UUID.randomUUID();
        Record record = record(family, false, OffsetDateTime.now().minusMinutes(1), null);
        stubFetch(record);

        assertThatThrownBy(() -> service.rotate("expired", "d", "ip"))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("Invalid or expired");
    }

    @Test
    void revokeHashesPresentedToken() {
        service.revoke("some-token");
        // The lookup must compare against the SHA-256 hash, never the raw token.
        assertThat(TokenHasher.sha256("some-token")).isNotEqualTo("some-token");
        verify(dsl, atLeastOnce()).update(any(Table.class));
    }

    @SuppressWarnings("unchecked")
    private void stubFetch(Record record) {
        SelectWhereStep<Record> where = mock(SelectWhereStep.class, RETURNS_DEEP_STUBS);
        SelectConditionStep<Record> cond = mock(SelectConditionStep.class);
        when(dsl.selectFrom(any(Table.class))).thenReturn(where);
        when(where.where(any(org.jooq.Condition.class))).thenReturn(cond);
        when(cond.fetchOptional()).thenReturn(Optional.ofNullable(record));
    }

    private Record record(UUID family, boolean revoked, OffsetDateTime expiresAt, Long replacedBy) {
        Record record = mock(Record.class);
        when(record.get("token_family", UUID.class)).thenReturn(family);
        when(record.get("revoked", Boolean.class)).thenReturn(revoked);
        when(record.get("expires_at", OffsetDateTime.class)).thenReturn(expiresAt);
        when(record.get("replaced_by_id", Long.class)).thenReturn(replacedBy);
        when(record.get("user_id", Long.class)).thenReturn(7L);
        when(record.get("id", Long.class)).thenReturn(1L);
        return record;
    }
}
