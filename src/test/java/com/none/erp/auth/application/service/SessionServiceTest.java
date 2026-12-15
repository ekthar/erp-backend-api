package com.none.erp.auth.application.service;

import com.none.erp.auth.application.dto.SessionDto;
import com.none.erp.auth.domain.repository.RefreshTokenRepository;
import com.none.erp.auth.domain.repository.RefreshTokenRepository.SessionRow;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.shared.infrastructure.security.JwtTokenService;
import com.none.erp.shared.infrastructure.security.TokenDenylistService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SessionServiceTest {

    private static final long ACCESS_TOKEN_TTL_MS = 900_000L;

    @Mock
    RefreshTokenRepository refreshTokenRepository;

    @Mock
    TokenDenylistService tokenDenylistService;

    @Mock
    JwtTokenService jwtTokenService;

    private SessionService service;

    @BeforeEach
    void setUp() {
        CurrentUserContext.set(7L, 42L);
        service = new SessionService(refreshTokenRepository, tokenDenylistService, jwtTokenService);
        when(jwtTokenService.getExpirationInMs()).thenReturn(ACCESS_TOKEN_TTL_MS);
    }

    @AfterEach
    void tearDown() {
        CurrentUserContext.clear();
    }

    private SessionRow session(long id, String deviceName) {
        OffsetDateTime now = OffsetDateTime.now();
        return new SessionRow(id, deviceName, "UA-" + id, "1.2.3.4", now.minusDays(1), now.minusMinutes(5),
                now.plusDays(6));
    }

    @Test
    void listScopesToCurrentUserAndFlagsCurrentSession() {
        when(refreshTokenRepository.findActiveSessions(7L))
                .thenReturn(List.of(session(11L, "iPhone"), session(12L, "Laptop")));

        List<SessionDto.SessionView> views = service.listCurrentSessions(11L);

        // Only the current user's rows were requested from the port.
        verify(refreshTokenRepository).findActiveSessions(7L);
        verifyNoMoreInteractions(refreshTokenRepository);
        assertThat(views).hasSize(2);
        assertThat(views.get(0).id()).isEqualTo(11L);
        assertThat(views.get(0).current()).isTrue();
        assertThat(views.get(1).id()).isEqualTo(12L);
        assertThat(views.get(1).current()).isFalse();
    }

    @Test
    void revokeOneRevokesOnlyThatSessionOfTheCallerAndDenylistsIt() {
        when(refreshTokenRepository.findSessionForUser(7L, 11L))
                .thenReturn(Optional.of(session(11L, "iPhone")));

        service.revokeSession(11L);

        verify(refreshTokenRepository).revokeSessionForUser(7L, 11L);
        ArgumentCaptor<Duration> ttl = ArgumentCaptor.forClass(Duration.class);
        verify(tokenDenylistService).revokeSession(eq(11L), ttl.capture());
        assertThat(ttl.getValue().toMillis()).isEqualTo(ACCESS_TOKEN_TTL_MS);
        verify(refreshTokenRepository, never()).revokeAllExceptForUser(anyLong(), anyLong());
    }

    @Test
    void revokeOneRejectsSessionOwnedByAnotherUser() {
        // The port is user-scoped: a foreign session id resolves to empty.
        when(refreshTokenRepository.findSessionForUser(7L, 99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.revokeSession(99L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not found");

        verify(refreshTokenRepository, never()).revokeSessionForUser(anyLong(), anyLong());
        verify(tokenDenylistService, never()).revokeSession(anyLong(), any());
    }

    @Test
    void revokeAllOthersKeepsCurrentSessionAndDenylistsOnlyTheOthers() {
        when(refreshTokenRepository.findActiveSessions(7L))
                .thenReturn(List.of(session(11L, "iPhone"), session(12L, "Laptop"), session(13L, "Tablet")));
        when(refreshTokenRepository.revokeAllExceptForUser(7L, 11L)).thenReturn(2);

        int revoked = service.revokeAllOtherSessions(11L);

        assertThat(revoked).isEqualTo(2);
        verify(tokenDenylistService).revokeSession(eq(12L), any(Duration.class));
        verify(tokenDenylistService).revokeSession(eq(13L), any(Duration.class));
        // The current session's access tokens must stay valid.
        verify(tokenDenylistService, never()).revokeSession(eq(11L), any());
        verify(refreshTokenRepository).revokeAllExceptForUser(7L, 11L);
    }

    @Test
    void revokeAllOthersWithoutCurrentSessionClaimRevokesEverything() {
        when(refreshTokenRepository.findActiveSessions(7L))
                .thenReturn(List.of(session(11L, "iPhone"), session(12L, "Laptop")));
        when(refreshTokenRepository.revokeAllExceptForUser(7L, null)).thenReturn(2);

        int revoked = service.revokeAllOtherSessions(null);

        assertThat(revoked).isEqualTo(2);
        verify(tokenDenylistService).revokeSession(eq(11L), any(Duration.class));
        verify(tokenDenylistService).revokeSession(eq(12L), any(Duration.class));
        verify(refreshTokenRepository).revokeAllExceptForUser(7L, null);
    }

    @Test
    void denylistFailureDoesNotBreakTheRevocation() {
        when(refreshTokenRepository.findSessionForUser(7L, 11L))
                .thenReturn(Optional.of(session(11L, "iPhone")));
        doThrow(new RuntimeException("redis down"))
                .when(tokenDenylistService).revokeSession(eq(11L), any(Duration.class));

        // The refresh row is already dead in the database; a Redis outage must not fail the call.
        service.revokeSession(11L);

        verify(refreshTokenRepository).revokeSessionForUser(7L, 11L);
    }
}
