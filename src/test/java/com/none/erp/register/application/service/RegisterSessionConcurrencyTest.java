package com.none.erp.register.application.service;

import com.none.erp.register.application.dto.RegisterSessionDto.CloseSessionRequest;
import com.none.erp.register.application.dto.RegisterSessionDto.OpenSessionRequest;
import com.none.erp.register.domain.repository.RegisterSessionRepository;
import com.none.erp.register.infrastructure.persistence.jooq.JooqRegisterRepository;
import com.none.erp.shared.infrastructure.security.SecurityUtils;
import com.none.erp.store.domain.repository.StoreRepository;
import com.none.erp.support.CurrentUserContextSupport;
import com.none.erp.support.DomainFixtures;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Application-level concurrency guards for register sessions. These assert the single-active-session
 * invariant and the close state-machine that protect against two operators opening the same register in
 * parallel or racing to close the same session:
 * <ul>
 *   <li>openSession rejects when sessionRepository.sessionExists(registerId, storeId) &gt; 0 (a register is
 *       already open) and when findByOpenedUser(...) &gt; 0 (the user already holds an open session), with
 *       NO save on either rejection;</li>
 *   <li>closeSession rejects a double-close on an already-CLOSED session with IllegalStateException and
 *       performs NO save, so a concurrent/duplicate close cannot overwrite the closing balance;</li>
 *   <li>a concurrently-deleted (stale-read) session short-circuits to not-found before any save.</li>
 * </ul>
 *
 * OPTIMISTIC-LOCK / VERSION NOTE: RegisterSessionService (and the other EPIC-H target modules) build a new
 * domain object on update and call repository.save(entity); there is NO expectedVersion-based
 * repository.update(entity, expectedVersion) signature on mainline for these modules (unlike Brand/Unit).
 * There is therefore no optimistic-lock version-conflict code path to assert here; inventing a version
 * parameter would not reflect mainline. Concurrency for register sessions is instead enforced by the
 * sessionExists/findByOpenedUser guards and the CLOSED-state guard, plus the findByIdAndStoreId
 * not-found-on-stale-read short-circuit, all asserted below. Row-version/enum concerns are owned by
 * EPIC-B/E on their branches.
 */
@ExtendWith(MockitoExtension.class)
class RegisterSessionConcurrencyTest {

    private static final Long USER_ID = 7L;
    private static final Long ORG_ID = 42L;
    private static final Long STORE_ID = 3L;
    private static final Long REGISTER_ID = 9L;
    private static final Long SESSION_ID = 1L;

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
    void openSessionRejectsSecondOpenWhenRegisterAlreadyHasActiveSession() {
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
    void openSessionRejectsSecondOpenWhenUserAlreadyHoldsActiveSession() {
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
    void closeSessionRejectsDoubleCloseOnAlreadyClosedSession() {
        CurrentUserContextSupport.asUserInStore(USER_ID, ORG_ID, STORE_ID);
        stubStoreInOrganization();
        when(sessionRepository.findByIdAndStoreId(SESSION_ID, STORE_ID))
                .thenReturn(Optional.of(DomainFixtures.closedSession(SESSION_ID, REGISTER_ID, USER_ID, USER_ID)));

        assertThatThrownBy(() -> service.closeSession(SESSION_ID,
                new CloseSessionRequest(BigDecimal.valueOf(1200), null), null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Session is already closed.");

        verify(sessionRepository, never()).save(any());
    }

    @Test
    void closeSessionShortCircuitsToNotFoundWhenSessionConcurrentlyDeleted() {
        CurrentUserContextSupport.asUserInStore(USER_ID, ORG_ID, STORE_ID);
        stubStoreInOrganization();
        when(sessionRepository.findByIdAndStoreId(SESSION_ID, STORE_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.closeSession(SESSION_ID,
                new CloseSessionRequest(BigDecimal.valueOf(1200), null), null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not found");

        verify(sessionRepository, never()).save(any());
    }
}
