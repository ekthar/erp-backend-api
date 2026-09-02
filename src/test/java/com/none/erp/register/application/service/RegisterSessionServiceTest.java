package com.none.erp.register.application.service;

import com.none.erp.shared.domain.security.DataScopeType;
import com.none.erp.register.application.dto.RegisterSessionDto.CloseSessionRequest;
import com.none.erp.register.application.dto.RegisterSessionDto.OpenSessionRequest;
import com.none.erp.register.domain.model.RegisterSession;
import com.none.erp.register.domain.repository.RegisterSessionRepository;
import com.none.erp.register.infrastructure.persistence.jooq.JooqRegisterRepository;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.application.dto.ResponseDto;
import com.none.erp.shared.infrastructure.security.SecurityUtils;
import com.none.erp.store.domain.repository.StoreRepository;
import com.none.erp.support.CurrentUserContextSupport;
import com.none.erp.support.DomainFixtures;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RegisterSessionServiceTest {

    private static final Long USER_ID = 7L;
    private static final Long ORG_ID = 42L;
    private static final Long STORE_ID = 3L;
    private static final Long REGISTER_ID = 9L;

    @Mock
    RegisterSessionRepository sessionRepository;

    @Mock
    JooqRegisterRepository registerRepository;

    @Mock
    StoreRepository storeRepository;

    @Mock
    SecurityUtils securityUtils;

    @InjectMocks
    RegisterSessionService service;

    @AfterEach
    void clear() {
        CurrentUserContextSupport.clear();
    }

    private void stubStoreInOrganization() {
        when(storeRepository.findByIdAndOrganizationId(STORE_ID, ORG_ID))
                .thenReturn(Optional.of(DomainFixtures.store(STORE_ID, ORG_ID)));
    }

    @Test
    void openSessionBuildsOpenSessionForResolvedStoreAndUser() {
        CurrentUserContextSupport.asUserInStore(USER_ID, ORG_ID, STORE_ID);
        stubStoreInOrganization();
        when(registerRepository.findByIdAndStoreId(REGISTER_ID, STORE_ID))
                .thenReturn(Optional.of(DomainFixtures.register(REGISTER_ID, ORG_ID, STORE_ID)));
        when(sessionRepository.sessionExists(REGISTER_ID, STORE_ID)).thenReturn(0L);
        when(sessionRepository.findByOpenedUser(USER_ID, STORE_ID, ORG_ID)).thenReturn(0L);
        when(sessionRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        var response = service.openSession(
                new OpenSessionRequest(REGISTER_ID, BigDecimal.valueOf(500), LocalDate.now()), null);

        ArgumentCaptor<RegisterSession> captor = ArgumentCaptor.forClass(RegisterSession.class);
        verify(sessionRepository).save(captor.capture());
        RegisterSession saved = captor.getValue();
        assertThat(saved.getStatus()).isEqualTo("OPEN");
        assertThat(saved.getOpenedBy()).isEqualTo(USER_ID);
        assertThat(saved.getOpeningCash()).isEqualByComparingTo(BigDecimal.valueOf(500));
        assertThat(response.status()).isEqualTo("OPEN");
    }

    @Test
    void openSessionThrowsWhenRegisterNotInStore() {
        CurrentUserContextSupport.asUserInStore(USER_ID, ORG_ID, STORE_ID);
        stubStoreInOrganization();
        when(registerRepository.findByIdAndStoreId(REGISTER_ID, STORE_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.openSession(
                new OpenSessionRequest(REGISTER_ID, BigDecimal.valueOf(500), LocalDate.now()), null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Register not found");
        verify(sessionRepository, never()).save(any());
    }

    @Test
    void openSessionRejectsWhenActiveSessionExistsForRegister() {
        CurrentUserContextSupport.asUserInStore(USER_ID, ORG_ID, STORE_ID);
        stubStoreInOrganization();
        when(registerRepository.findByIdAndStoreId(REGISTER_ID, STORE_ID))
                .thenReturn(Optional.of(DomainFixtures.register(REGISTER_ID, ORG_ID, STORE_ID)));
        when(sessionRepository.sessionExists(REGISTER_ID, STORE_ID)).thenReturn(1L);

        assertThatThrownBy(() -> service.openSession(
                new OpenSessionRequest(REGISTER_ID, BigDecimal.valueOf(500), LocalDate.now()), null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("active session already exists for register");
        verify(sessionRepository, never()).save(any());
    }

    @Test
    void openSessionRejectsWhenActiveSessionExistsForUser() {
        CurrentUserContextSupport.asUserInStore(USER_ID, ORG_ID, STORE_ID);
        stubStoreInOrganization();
        when(registerRepository.findByIdAndStoreId(REGISTER_ID, STORE_ID))
                .thenReturn(Optional.of(DomainFixtures.register(REGISTER_ID, ORG_ID, STORE_ID)));
        when(sessionRepository.sessionExists(REGISTER_ID, STORE_ID)).thenReturn(0L);
        when(sessionRepository.findByOpenedUser(USER_ID, STORE_ID, ORG_ID)).thenReturn(1L);

        assertThatThrownBy(() -> service.openSession(
                new OpenSessionRequest(REGISTER_ID, BigDecimal.valueOf(500), LocalDate.now()), null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("active session already exists for user");
        verify(sessionRepository, never()).save(any());
    }

    @Test
    void closeSessionThrowsWhenNotFound() {
        CurrentUserContextSupport.asUserInStore(USER_ID, ORG_ID, STORE_ID);
        stubStoreInOrganization();
        when(sessionRepository.findByIdAndStoreId(1L, STORE_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.closeSession(1L,
                new CloseSessionRequest(BigDecimal.valueOf(1200), null), null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not found");
        verify(sessionRepository, never()).save(any());
    }

    @Test
    void closeSessionThrowsWhenAlreadyClosed() {
        CurrentUserContextSupport.asUserInStore(USER_ID, ORG_ID, STORE_ID);
        stubStoreInOrganization();
        when(sessionRepository.findByIdAndStoreId(1L, STORE_ID))
                .thenReturn(Optional.of(DomainFixtures.closedSession(1L, REGISTER_ID, USER_ID, USER_ID)));

        assertThatThrownBy(() -> service.closeSession(1L,
                new CloseSessionRequest(BigDecimal.valueOf(1200), null), null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Session is already closed.");
        verify(sessionRepository, never()).save(any());
    }

    @Test
    void closeSessionThrowsWhenClosingAnotherUsersSession() {
        CurrentUserContextSupport.asUserInStore(USER_ID, ORG_ID, STORE_ID);
        stubStoreInOrganization();
        when(sessionRepository.findByIdAndStoreId(1L, STORE_ID))
                .thenReturn(Optional.of(DomainFixtures.openSession(1L, REGISTER_ID, 99L)));
        when(sessionRepository.hasAnyRole(eq(USER_ID), eq(ORG_ID), anyList())).thenReturn(false);

        assertThatThrownBy(() -> service.closeSession(1L,
                new CloseSessionRequest(BigDecimal.valueOf(1200), null), null))
                .isInstanceOf(SecurityException.class)
                .hasMessageContaining("another user");
        verify(sessionRepository, never()).save(any());
    }

    @Test
    void closeSessionAllowsPrivilegedManagerToCloseAnotherUsersSession() {
        CurrentUserContextSupport.asUserInStore(USER_ID, ORG_ID, STORE_ID);
        stubStoreInOrganization();
        when(sessionRepository.findByIdAndStoreId(1L, STORE_ID))
                .thenReturn(Optional.of(DomainFixtures.openSession(1L, REGISTER_ID, 99L)));
        when(sessionRepository.hasAnyRole(eq(USER_ID), eq(ORG_ID), anyList())).thenReturn(true);
        when(sessionRepository.sumNetCashMovement(1L)).thenReturn(BigDecimal.ZERO);
        when(sessionRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        var response = service.closeSession(1L,
                new CloseSessionRequest(BigDecimal.valueOf(500), null), null);

        assertThat(response.status()).isEqualTo("CLOSED");
        assertThat(response.closingCash()).isEqualByComparingTo(BigDecimal.valueOf(500));
        // Expected cash stays server-side: opening cash (500) + zero net movement.
        assertThat(response.expectedCash()).isEqualByComparingTo(BigDecimal.valueOf(500));
        verify(sessionRepository).hasAnyRole(eq(USER_ID), eq(ORG_ID), anyList());
    }

    @Test
    void closeSessionComputesExpectedCashFromOpeningCashPlusNetCashMovement() {
        CurrentUserContextSupport.asUserInStore(USER_ID, ORG_ID, STORE_ID);
        stubStoreInOrganization();
        // openSession fixture uses openingCash = 500
        when(sessionRepository.findByIdAndStoreId(1L, STORE_ID))
                .thenReturn(Optional.of(DomainFixtures.openSession(1L, REGISTER_ID, USER_ID)));
        when(sessionRepository.sumNetCashMovement(1L)).thenReturn(BigDecimal.valueOf(50));
        when(sessionRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        service.closeSession(1L,
                new CloseSessionRequest(BigDecimal.valueOf(560), null), null);

        ArgumentCaptor<RegisterSession> captor = ArgumentCaptor.forClass(RegisterSession.class);
        verify(sessionRepository).save(captor.capture());
        RegisterSession saved = captor.getValue();
        assertThat(saved.getStatus()).isEqualTo("CLOSED");
        assertThat(saved.getExpectedCash()).isEqualByComparingTo(BigDecimal.valueOf(550));
        assertThat(saved.getVariance()).isEqualByComparingTo(BigDecimal.valueOf(10));
    }

    @Test
    void closeSessionIgnoresTheClientProvidedExpectedCash() {
        CurrentUserContextSupport.asUserInStore(USER_ID, ORG_ID, STORE_ID);
        stubStoreInOrganization();
        // openSession fixture uses openingCash = 500
        when(sessionRepository.findByIdAndStoreId(1L, STORE_ID))
                .thenReturn(Optional.of(DomainFixtures.openSession(1L, REGISTER_ID, USER_ID)));
        when(sessionRepository.sumNetCashMovement(1L)).thenReturn(BigDecimal.ZERO);
        when(sessionRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        // The client claims an expected cash of 1180; the server must ignore it and
        // compute expected = opening (500) + net cash movement (0) = 500 instead.
        service.closeSession(1L,
                new CloseSessionRequest(BigDecimal.valueOf(520), BigDecimal.valueOf(1180)), null);

        ArgumentCaptor<RegisterSession> captor = ArgumentCaptor.forClass(RegisterSession.class);
        verify(sessionRepository).save(captor.capture());
        RegisterSession saved = captor.getValue();
        assertThat(saved.getExpectedCash()).isEqualByComparingTo(BigDecimal.valueOf(500));
        assertThat(saved.getVariance()).isEqualByComparingTo(BigDecimal.valueOf(20));
    }

    @Test
    void closeSessionComputesVarianceAgainstOpeningCashWhenNetMovementIsZero() {
        CurrentUserContextSupport.asUserInStore(USER_ID, ORG_ID, STORE_ID);
        stubStoreInOrganization();
        // openSession fixture uses openingCash = 500
        when(sessionRepository.findByIdAndStoreId(1L, STORE_ID))
                .thenReturn(Optional.of(DomainFixtures.openSession(1L, REGISTER_ID, USER_ID)));
        when(sessionRepository.sumNetCashMovement(1L)).thenReturn(BigDecimal.ZERO);
        when(sessionRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        service.closeSession(1L, new CloseSessionRequest(BigDecimal.valueOf(650), null), null);

        ArgumentCaptor<RegisterSession> captor = ArgumentCaptor.forClass(RegisterSession.class);
        verify(sessionRepository).save(captor.capture());
        assertThat(captor.getValue().getVariance()).isEqualByComparingTo(BigDecimal.valueOf(150));
    }

    @Test
    void getSessionByIdThrowsWhenNotFound() {
        CurrentUserContextSupport.asUserInStore(USER_ID, ORG_ID, STORE_ID);
        when(sessionRepository.findByIdAndStoreId(1L, STORE_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getSessionById(1L, STORE_ID))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Register session not found");
    }

    @Test
    void getSessionByIdReturnsMappedResponse() {
        CurrentUserContextSupport.asUserInStore(USER_ID, ORG_ID, STORE_ID);
        when(sessionRepository.findByIdAndStoreId(1L, STORE_ID))
                .thenReturn(Optional.of(DomainFixtures.openSession(1L, REGISTER_ID, USER_ID)));

        var response = service.getSessionById(1L, STORE_ID);

        assertThat(response.id()).isEqualTo(1L);
    }

    @Test
    void getAllSessionsThrowsWhenStoreNotInOrganization() {
        CurrentUserContextSupport.asUserInStore(USER_ID, ORG_ID, STORE_ID);
        when(storeRepository.findByIdAndOrganizationId(STORE_ID, ORG_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getAllSessions(0, 10, STORE_ID, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid store or access denied");
    }

    @Test
    void getAllSessionsResolvesScopeAndOffset() {
        CurrentUserContextSupport.asUserInStore(USER_ID, ORG_ID, STORE_ID);
        when(storeRepository.findByIdAndOrganizationId(STORE_ID, ORG_ID))
                .thenReturn(Optional.of(DomainFixtures.store(STORE_ID, ORG_ID)));
        when(securityUtils.resolveDataScopeForPermission("register-sessions:read"))
                .thenReturn(DataScopeType.ORGANIZATION);
        var pageResult = new ResponseDto.PageResult<>(
                List.of(DomainFixtures.openSession(1L, REGISTER_ID, USER_ID)), 1L);
        when(sessionRepository.findAllByStoreId(ORG_ID, STORE_ID, "s", 10, 20, DataScopeType.ORGANIZATION))
                .thenReturn(pageResult);

        PageResponse<?> page = service.getAllSessions(2, 10, STORE_ID, "s");

        assertThat(page.totalElements()).isEqualTo(1L);
        verify(sessionRepository).findAllByStoreId(ORG_ID, STORE_ID, "s", 10, 20, DataScopeType.ORGANIZATION);
    }
}
