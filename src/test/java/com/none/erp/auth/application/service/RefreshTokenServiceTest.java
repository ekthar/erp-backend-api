package com.none.erp.auth.application.service;

import com.none.erp.auth.domain.repository.RefreshTokenRepository;
import com.none.erp.auth.domain.repository.RefreshTokenRepository.RefreshTokenRow;
import com.none.erp.communication.infrastructure.crypto.TokenHasher;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RefreshTokenServiceTest {

    private final RefreshTokenRepository refreshTokenRepository = mock(RefreshTokenRepository.class);
    private final RefreshTokenService service = new RefreshTokenService(refreshTokenRepository);

    @Test
    void issueReturnsHighEntropyRawTokenAndPersistsAnInsert() {
        String raw = service.issue(7L, "device", "1.2.3.4");

        // 32 random bytes rendered as hex => 64 chars; the stored hash differs from the raw token.
        assertThat(raw).hasSize(64);
        assertThat(TokenHasher.sha256(raw)).isNotEqualTo(raw);
        // Only the SHA-256 hash may be persisted, never the raw token.
        ArgumentCaptor<String> hash = ArgumentCaptor.forClass(String.class);
        verify(refreshTokenRepository).insertToken(eq(7L), hash.capture(), any(UUID.class),
                eq("device"), eq("1.2.3.4"), any(OffsetDateTime.class), any(OffsetDateTime.class),
                isNull(), any(OffsetDateTime.class));
        assertThat(hash.getValue()).isEqualTo(TokenHasher.sha256(raw));
    }

    @Test
    void issueSessionReturnsRowIdAndRecordsDeviceNameWithLastUsedStamp() {
        when(refreshTokenRepository.findIdByTokenHash(anyString())).thenReturn(2L);
        RefreshTokenService.IssuedRefreshToken issued = service.issueSession(7L, "device", "1.2.3.4", "  iPhone 15  ");

        assertThat(issued.rawToken()).hasSize(64);
        assertThat(issued.sessionId()).isEqualTo(2L);
        verify(refreshTokenRepository).findIdByTokenHash(TokenHasher.sha256(issued.rawToken()));
        ArgumentCaptor<String> deviceName = ArgumentCaptor.forClass(String.class);
        verify(refreshTokenRepository).insertToken(eq(7L), anyString(), any(UUID.class),
                eq("device"), eq("1.2.3.4"), any(OffsetDateTime.class), any(OffsetDateTime.class),
                deviceName.capture(), any(OffsetDateTime.class));
        // Blank/whitespace labels normalize to a trimmed value or null; over-long ones are truncated.
        assertThat(deviceName.getValue()).isEqualTo("iPhone 15");
    }

    @Test
    void issueReturnsUnpredictableTokens() {
        String a = service.issue(7L, "d", "ip");
        String b = service.issue(7L, "d", "ip");
        assertThat(a).isNotEqualTo(b);
    }

    @Test
    void rotateRejectsUnknownToken() {
        when(refreshTokenRepository.findByTokenHash(anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.rotate("nope", "d", "ip"))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("Invalid or expired");
    }

    @Test
    void rotateRevokesFamilyWhenAlreadyRotatedTokenIsReplayed() {
        UUID family = UUID.randomUUID();
        stubToken(record(family, false, OffsetDateTime.now().plusDays(1), 99L /* replaced_by_id set */));

        assertThatThrownBy(() -> service.rotate("stolen", "d", "ip"))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("reuse detected");

        // Family-wide revocation must fire for the compromised lineage.
        verify(refreshTokenRepository, atLeastOnce()).revokeFamily(family);
    }

    @Test
    void rotateRevokesFamilyWhenRevokedTokenIsReplayed() {
        UUID family = UUID.randomUUID();
        stubToken(record(family, true, OffsetDateTime.now().plusDays(1), null));

        assertThatThrownBy(() -> service.rotate("revoked", "d", "ip"))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("reuse detected");

        verify(refreshTokenRepository, atLeastOnce()).revokeFamily(family);
    }

    @Test
    void rotateRejectsExpiredTokenWithoutFamilyRevocation() {
        UUID family = UUID.randomUUID();
        stubToken(record(family, false, OffsetDateTime.now().minusMinutes(1), null));

        assertThatThrownBy(() -> service.rotate("expired", "d", "ip"))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("Invalid or expired");

        verify(refreshTokenRepository, never()).revokeFamily(any(UUID.class));
    }

    @Test
    void revokeHashesPresentedToken() {
        service.revoke("some-token");
        // The lookup must compare against the SHA-256 hash, never the raw token.
        assertThat(TokenHasher.sha256("some-token")).isNotEqualTo("some-token");
        verify(refreshTokenRepository).revokeByTokenHash(TokenHasher.sha256("some-token"));
        verifyNoMoreInteractions(refreshTokenRepository);
    }

    private void stubToken(RefreshTokenRow row) {
        when(refreshTokenRepository.findByTokenHash(anyString())).thenReturn(Optional.of(row));
        when(refreshTokenRepository.findIdByTokenHash(anyString())).thenReturn(2L);
    }

    private RefreshTokenRow record(UUID family, boolean revoked, OffsetDateTime expiresAt, Long replacedBy) {
        return new RefreshTokenRow(1L, 7L, family, revoked, expiresAt, replacedBy);
    }
}
