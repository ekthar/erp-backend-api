package com.none.erp.register.application.service;

import com.none.erp.accounting.application.contract.LedgerPostingContract;
import com.none.erp.register.application.dto.RegisterSessionDto.DayReportResponse;
import com.none.erp.register.application.dto.RegisterSessionDto.PostVarianceRequest;
import com.none.erp.register.domain.model.RegisterSession;
import com.none.erp.register.domain.model.RegisterSessionDayTotals;
import com.none.erp.register.domain.repository.RegisterSessionRepository;
import com.none.erp.register.infrastructure.persistence.jooq.JooqRegisterRepository;
import com.none.erp.shared.infrastructure.security.SecurityUtils;
import com.none.erp.store.domain.repository.StoreRepository;
import com.none.erp.support.CurrentUserContextSupport;
import com.none.erp.support.DomainFixtures;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for the back-office day-close workflow: session verification,
 * variance posting through the {@link LedgerPostingContract} (both directions +
 * idempotency guard) and the day-report composition. Follows
 * {@link RegisterSessionServiceTest} conventions.
 */
@ExtendWith(MockitoExtension.class)
class RegisterSessionDayCloseServiceTest {

    private static final Long USER_ID = 7L;
    private static final Long ORG_ID = 42L;
    private static final Long STORE_ID = 3L;
    private static final Long REGISTER_ID = 9L;
    private static final Long SESSION_ID = 11L;
    private static final Long CASH_ACCOUNT_ID = 101L;
    private static final Long VARIANCE_ACCOUNT_ID = 202L;
    private static final Long JOURNAL_ID = 555L;

    @Mock
    RegisterSessionRepository sessionRepository;

    @Mock
    JooqRegisterRepository registerRepository;

    @Mock
    StoreRepository storeRepository;

    @Mock
    SecurityUtils securityUtils;

    @Mock
    LedgerPostingContract ledgerPostingContract;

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

    /** A closed session with a cash SHORTAGE (negative variance), as per DomainFixtures. */
    private RegisterSession shortageSession() {
        return DomainFixtures.closedSession(SESSION_ID, REGISTER_ID, USER_ID, 8L);
    }

    /** A closed session with a cash EXCESS (positive variance). */
    private RegisterSession excessSession() {
        OffsetDateTime now = OffsetDateTime.now();
        return new RegisterSession(SESSION_ID, REGISTER_ID, null, USER_ID, null, 8L, null,
                now, now.plusHours(8),
                BigDecimal.valueOf(500), BigDecimal.valueOf(1200), BigDecimal.valueOf(1220),
                BigDecimal.valueOf(20), "CLOSED", LocalDate.now(), now, now.plusHours(8));
    }

    @Nested
    class VerifyDayClose {

        @Test
        void verifiesPendingSessionAndRecordsVerifier() {
            CurrentUserContextSupport.asUserInStore(USER_ID, ORG_ID, STORE_ID);
            stubStoreInOrganization();
            when(sessionRepository.findByIdAndStoreId(SESSION_ID, STORE_ID))
                    .thenReturn(Optional.of(shortageSession()));
            when(sessionRepository.markDayCloseVerified(eq(SESSION_ID), eq(USER_ID), any(OffsetDateTime.class)))
                    .thenReturn(1);

            var response = service.verifyDayClose(SESSION_ID, null);

            assertThat(response.id()).isEqualTo(SESSION_ID);
            verify(sessionRepository).markDayCloseVerified(eq(SESSION_ID), eq(USER_ID), any(OffsetDateTime.class));
        }

        @Test
        void rejectsVerificationOfOpenSession() {
            CurrentUserContextSupport.asUserInStore(USER_ID, ORG_ID, STORE_ID);
            stubStoreInOrganization();
            when(sessionRepository.findByIdAndStoreId(SESSION_ID, STORE_ID))
                    .thenReturn(Optional.of(DomainFixtures.openSession(SESSION_ID, REGISTER_ID, USER_ID)));

            assertThatThrownBy(() -> service.verifyDayClose(SESSION_ID, null))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Only closed sessions can be verified");
            verify(sessionRepository, never()).markDayCloseVerified(any(), any(), any());
        }

        @Test
        void conflictsWhenSessionNotPendingVerification() {
            CurrentUserContextSupport.asUserInStore(USER_ID, ORG_ID, STORE_ID);
            stubStoreInOrganization();
            when(sessionRepository.findByIdAndStoreId(SESSION_ID, STORE_ID))
                    .thenReturn(Optional.of(shortageSession()));
            when(sessionRepository.markDayCloseVerified(eq(SESSION_ID), eq(USER_ID), any(OffsetDateTime.class)))
                    .thenReturn(0);

            assertThatThrownBy(() -> service.verifyDayClose(SESSION_ID, null))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("not pending day-close verification");
        }
    }

    @Nested
    class PostVariance {

        @Test
        void shortageDebitsVarianceAccountAndCreditsCashAccount() {
            CurrentUserContextSupport.asUserInStore(USER_ID, ORG_ID, STORE_ID);
            stubStoreInOrganization();
            when(sessionRepository.findByIdAndStoreId(SESSION_ID, STORE_ID))
                    .thenReturn(Optional.of(shortageSession()));
            when(ledgerPostingContract.postBalancedEntry(any())).thenReturn(JOURNAL_ID);
            when(sessionRepository.postDayCloseVariance(SESSION_ID, JOURNAL_ID, null)).thenReturn(1);

            var request = new PostVarianceRequest(CASH_ACCOUNT_ID, VARIANCE_ACCOUNT_ID, false, null);
            service.postVariance(SESSION_ID, request, null);

            ArgumentCaptor<LedgerPostingContract.LedgerPostingCommand> captor =
                    ArgumentCaptor.forClass(LedgerPostingContract.LedgerPostingCommand.class);
            verify(ledgerPostingContract).postBalancedEntry(captor.capture());
            var command = captor.getValue();
            assertThat(command.organizationId()).isEqualTo(ORG_ID);
            assertThat(command.sourceType()).isEqualTo(RegisterSessionService.VARIANCE_SOURCE_TYPE);
            assertThat(command.sourceId()).isEqualTo(SESSION_ID);
            assertThat(command.lines()).hasSize(2);
            // Shortage: debit the variance account, credit the cash account.
            assertThat(command.lines().get(0).accountId()).isEqualTo(VARIANCE_ACCOUNT_ID);
            assertThat(command.lines().get(0).debit()).isEqualByComparingTo(BigDecimal.valueOf(20));
            assertThat(command.lines().get(0).credit()).isNull();
            assertThat(command.lines().get(1).accountId()).isEqualTo(CASH_ACCOUNT_ID);
            assertThat(command.lines().get(1).credit()).isEqualByComparingTo(BigDecimal.valueOf(20));
            assertThat(command.lines().get(1).debit()).isNull();

            verify(sessionRepository).postDayCloseVariance(SESSION_ID, JOURNAL_ID, null);
        }

        @Test
        void excessReversesPostingDirection() {
            CurrentUserContextSupport.asUserInStore(USER_ID, ORG_ID, STORE_ID);
            stubStoreInOrganization();
            when(sessionRepository.findByIdAndStoreId(SESSION_ID, STORE_ID))
                    .thenReturn(Optional.of(excessSession()));
            when(ledgerPostingContract.postBalancedEntry(any())).thenReturn(JOURNAL_ID);
            when(sessionRepository.postDayCloseVariance(SESSION_ID, JOURNAL_ID, null)).thenReturn(1);

            service.postVariance(SESSION_ID,
                    new PostVarianceRequest(CASH_ACCOUNT_ID, VARIANCE_ACCOUNT_ID, false, null), null);

            ArgumentCaptor<LedgerPostingContract.LedgerPostingCommand> captor =
                    ArgumentCaptor.forClass(LedgerPostingContract.LedgerPostingCommand.class);
            verify(ledgerPostingContract).postBalancedEntry(captor.capture());
            var command = captor.getValue();
            // Excess: debit the cash account, credit the variance account.
            assertThat(command.lines().get(0).accountId()).isEqualTo(CASH_ACCOUNT_ID);
            assertThat(command.lines().get(0).debit()).isEqualByComparingTo(BigDecimal.valueOf(20));
            assertThat(command.lines().get(1).accountId()).isEqualTo(VARIANCE_ACCOUNT_ID);
            assertThat(command.lines().get(1).credit()).isEqualByComparingTo(BigDecimal.valueOf(20));
        }

        @Test
        void rejectsZeroVarianceWithoutTouchingLedger() {
            CurrentUserContextSupport.asUserInStore(USER_ID, ORG_ID, STORE_ID);
            stubStoreInOrganization();
            OffsetDateTime now = OffsetDateTime.now();
            RegisterSession zeroVariance = new RegisterSession(SESSION_ID, REGISTER_ID, null, USER_ID, null, 8L, null,
                    now, now.plusHours(8),
                    BigDecimal.valueOf(500), BigDecimal.valueOf(1200), BigDecimal.valueOf(1200),
                    BigDecimal.ZERO, "CLOSED", LocalDate.now(), now, now.plusHours(8));
            when(sessionRepository.findByIdAndStoreId(SESSION_ID, STORE_ID))
                    .thenReturn(Optional.of(zeroVariance));

            assertThatThrownBy(() -> service.postVariance(SESSION_ID,
                    new PostVarianceRequest(CASH_ACCOUNT_ID, VARIANCE_ACCOUNT_ID, false, null), null))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("variance is zero");
            verify(ledgerPostingContract, never()).postBalancedEntry(any());
            verify(sessionRepository, never()).postDayCloseVariance(any(), any(), any());
        }

        @Test
        void conflictsWhenSessionNotVerifiedForDayClose() {
            CurrentUserContextSupport.asUserInStore(USER_ID, ORG_ID, STORE_ID);
            stubStoreInOrganization();
            when(sessionRepository.findByIdAndStoreId(SESSION_ID, STORE_ID))
                    .thenReturn(Optional.of(shortageSession()));
            when(ledgerPostingContract.postBalancedEntry(any())).thenReturn(JOURNAL_ID);
            when(sessionRepository.postDayCloseVariance(SESSION_ID, JOURNAL_ID, null)).thenReturn(0);

            assertThatThrownBy(() -> service.postVariance(SESSION_ID,
                    new PostVarianceRequest(CASH_ACCOUNT_ID, VARIANCE_ACCOUNT_ID, false, null), null))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("not verified for day close");
        }

        @Test
        void recordsEmployeeWhenVarianceIsPostedToEmployee() {
            CurrentUserContextSupport.asUserInStore(USER_ID, ORG_ID, STORE_ID);
            stubStoreInOrganization();
            when(sessionRepository.findByIdAndStoreId(SESSION_ID, STORE_ID))
                    .thenReturn(Optional.of(shortageSession()));
            when(ledgerPostingContract.postBalancedEntry(any())).thenReturn(JOURNAL_ID);
            when(sessionRepository.postDayCloseVariance(SESSION_ID, JOURNAL_ID, 5L)).thenReturn(1);

            service.postVariance(SESSION_ID,
                    new PostVarianceRequest(CASH_ACCOUNT_ID, VARIANCE_ACCOUNT_ID, true, 5L), null);

            verify(sessionRepository).postDayCloseVariance(SESSION_ID, JOURNAL_ID, 5L);
        }

        @Test
        void requiresEmployeeIdWhenPostingToEmployee() {
            CurrentUserContextSupport.asUserInStore(USER_ID, ORG_ID, STORE_ID);
            stubStoreInOrganization();
            when(sessionRepository.findByIdAndStoreId(SESSION_ID, STORE_ID))
                    .thenReturn(Optional.of(shortageSession()));

            assertThatThrownBy(() -> service.postVariance(SESSION_ID,
                    new PostVarianceRequest(CASH_ACCOUNT_ID, VARIANCE_ACCOUNT_ID, true, null), null))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("postToEmployee requires an employeeId");
            verify(ledgerPostingContract, never()).postBalancedEntry(any());
        }
    }

    @Nested
    class DayReport {

        @Test
        void composesSessionHeaderWithSourceTableTotals() {
            CurrentUserContextSupport.asUserInStore(USER_ID, ORG_ID, STORE_ID);
            stubStoreInOrganization();
            RegisterSession withOperator = new RegisterSession(
                    SESSION_ID, REGISTER_ID, null, USER_ID,
                    new RegisterSession.UserSummary(USER_ID, "Alice Cashier", "alice@acme.test"),
                    8L, null, OffsetDateTime.now(), OffsetDateTime.now().plusHours(8),
                    BigDecimal.valueOf(500), BigDecimal.valueOf(1200), BigDecimal.valueOf(1180),
                    BigDecimal.valueOf(-20), "CLOSED", LocalDate.now(), OffsetDateTime.now(),
                    OffsetDateTime.now().plusHours(8));
            when(sessionRepository.findByIdAndStoreId(SESSION_ID, STORE_ID))
                    .thenReturn(Optional.of(withOperator));
            RegisterSessionDayTotals totals = new RegisterSessionDayTotals(
                    "MORNING", "PENDING_VERIFICATION",
                    BigDecimal.valueOf(800), BigDecimal.valueOf(300), BigDecimal.valueOf(100),
                    BigDecimal.valueOf(290), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.valueOf(50),
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.valueOf(60), BigDecimal.ZERO, BigDecimal.ZERO,
                    BigDecimal.valueOf(1240), BigDecimal.valueOf(1180));
            when(sessionRepository.findDayTotals(SESSION_ID, STORE_ID)).thenReturn(Optional.of(totals));

            DayReportResponse report = service.getDayReport(SESSION_ID, STORE_ID);

            assertThat(report.sessionId()).isEqualTo(SESSION_ID);
            assertThat(report.shiftName()).isEqualTo("MORNING");
            assertThat(report.dayCloseStatus()).isEqualTo("PENDING_VERIFICATION");
            // opening physical = system = session opening cash (documented assumption)
            assertThat(report.openingPhysicalCash()).isEqualByComparingTo(BigDecimal.valueOf(500));
            assertThat(report.openingSystemCash()).isEqualByComparingTo(BigDecimal.valueOf(500));
            assertThat(report.cashSaleAmount()).isEqualByComparingTo(BigDecimal.valueOf(800));
            assertThat(report.cardAmount()).isEqualByComparingTo(BigDecimal.valueOf(290));
            assertThat(report.creditAmount()).isEqualByComparingTo(BigDecimal.valueOf(50));
            assertThat(report.refundAmount()).isEqualByComparingTo(BigDecimal.valueOf(60));
            // only nonexistent concepts stay zero
            assertThat(report.srAdjustedAmount()).isEqualByComparingTo(BigDecimal.ZERO);
            assertThat(report.prepaidCouponAmount()).isEqualByComparingTo(BigDecimal.ZERO);
            assertThat(report.adjustAmount()).isEqualByComparingTo(BigDecimal.ZERO);
            assertThat(report.cashBalance()).isEqualByComparingTo(BigDecimal.valueOf(1240));
            assertThat(report.closingPhysicalCash()).isEqualByComparingTo(BigDecimal.valueOf(1180));
            assertThat(report.closingSystemCash()).isEqualByComparingTo(BigDecimal.valueOf(1200));
            assertThat(report.grandTotal()).isEqualByComparingTo(BigDecimal.valueOf(1180));
            assertThat(report.employee()).isNotNull();
        }
    }
}
