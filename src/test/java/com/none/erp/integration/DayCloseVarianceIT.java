package com.none.erp.integration;

import com.none.erp.TestcontainersConfiguration;
import com.none.erp.accounting.application.contract.LedgerPostingContract;
import com.none.erp.accounting.contract.ChartOfAccountsProvisioningContract;
import com.none.erp.onboarding.application.dto.OnboardingDto;
import com.none.erp.onboarding.application.service.OnboardingOrganizationService;
import com.none.erp.register.application.dto.RegisterSessionDto;
import com.none.erp.register.application.dto.RegisterSessionDto.RegisterSessionResponse;
import com.none.erp.register.application.service.RegisterSessionService;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Back-office day-close with cash variance against real PostgreSQL (Flyway V1..V557
 * applied by the application context). A fully provisioned tenant is created through the
 * real onboarding orchestration, a register is seeded against the provisioned MAIN store
 * (the register needs a cash account, hence the provisioned CASH account id), then a
 * session is opened and closed with a shortage through {@link RegisterSessionService}.
 * The test pins the day-close workflow guarantees:
 * <ol>
 *   <li>closing with less cash than expected records a negative variance and leaves the
 *       session PENDING_VERIFICATION;</li>
 *   <li>verifyDayClose moves PENDING_VERIFICATION -&gt; VERIFIED;</li>
 *   <li>postVariance with the cash + variance accounts posts one balanced REGISTER_VARIANCE
 *       entry with the shortage direction (DEBIT variance account, CREDIT cash) and
 *       terminates the workflow (VERIFIED -&gt; CLOSED, journal id stored on the session);</li>
 *   <li>the posting is idempotent: a second service-level postVariance is rejected by the
 *       VERIFIED -&gt; CLOSED compare-and-swap, and a second engine-level posting of the same
 *       source returns the SAME journal id without duplicating the entry.</li>
 * </ol>
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class DayCloseVarianceIT {

    @Autowired private OnboardingOrganizationService onboardingOrganizationService;
    @Autowired private ChartOfAccountsProvisioningContract chartOfAccountsProvisioningContract;
    @Autowired private RegisterSessionService registerSessionService;
    @Autowired private LedgerPostingContract ledgerPostingContract;
    @Autowired private JdbcTemplate jdbcTemplate;

    private Long organizationId;
    private Long adminUserId;
    private Long storeId;
    private Long cashAccountId;
    private Long varianceAccountId;
    private Long registerId;
    private final BigDecimal openingCash = new BigDecimal("100.00");
    private final BigDecimal countedCash = new BigDecimal("80.00");
    private final BigDecimal shortage = new BigDecimal("20.00");

    @DynamicPropertySource
    static void registerTestProperties(DynamicPropertyRegistry registry) {
        registry.add("jwt.secret", () -> UUID.randomUUID() + UUID.randomUUID().toString());
    }

    @BeforeEach
    void seedOnboardedTenantWithRegister() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT);
        // organizations.created_by is NOT NULL + FK to users: provision as the
        // V4-seeded superadmin actor.
        Long actorId = jdbcTemplate.queryForObject(
                "SELECT id FROM users WHERE username = 'superadmin'", Long.class);
        CurrentUserContext.set(actorId, null);
        OnboardingDto.CreateOrganizationResponse created = onboardingOrganizationService.createWithOnboarding(
                new OnboardingDto.CreateOrganizationRequest(
                        "IT" + suffix, "Day Close IT Org " + suffix, "Day Close IT Org " + suffix + " Ltd.",
                        "INR", "UTC", null, "dayclose-" + suffix.toLowerCase(Locale.ROOT) + "@it.test",
                        null, null, null));
        organizationId = created.organization().id();
        adminUserId = created.onboarding().adminUserId();
        storeId = created.onboarding().storeId();

        Map<String, Long> accounts = chartOfAccountsProvisioningContract.provisionBaseline(organizationId, "INR");
        cashAccountId = accounts.get("CASH");
        varianceAccountId = accounts.get("CASH_EXCESS_SHORTAGE");

        // A register only needs a code, its store and its cash account to serve a session.
        registerId = jdbcTemplate.queryForObject(
                "INSERT INTO registers (organization_id, store_id, code, name, cash_account_id, is_active, created_by) " +
                        "VALUES (?, ?, ?, ?, ?, TRUE, ?) RETURNING id",
                Long.class, organizationId, storeId, "R-" + suffix, "Day close register " + suffix,
                cashAccountId, adminUserId);

        // resolveWriteStoreId falls back to the active store when no explicit target is given.
        CurrentUserContext.set(adminUserId, organizationId, List.of("ORG_ADMIN"), storeId);
    }

    @AfterEach
    void clearContext() {
        CurrentUserContext.clear();
    }

    @Test
    void dayCloseWithShortageVerifiesThenPostsOneVarianceEntryInTheCorrectDirectionAndIsIdempotent() {
        // 1. Open, then close with a physical count SHORT by 20.00. Expected cash is
        //    computed server-side (opening cash + net cash movement, no movement here).
        RegisterSessionResponse opened = registerSessionService.openSession(
                new RegisterSessionDto.OpenSessionRequest(registerId, openingCash, LocalDate.now()), null);
        Long sessionId = opened.id();

        RegisterSessionResponse closed = registerSessionService.closeSession(sessionId,
                new RegisterSessionDto.CloseSessionRequest(countedCash, null), null);
        assertThat(closed.status()).isEqualTo("CLOSED");
        assertThat(closed.expectedCash()).isEqualByComparingTo(openingCash);
        assertThat(closed.variance()).isEqualByComparingTo(countedCash.subtract(openingCash));

        Map<String, Object> sessionRow = jdbcTemplate.queryForMap(
                "SELECT day_close_status, variance FROM register_sessions WHERE id = ?", sessionId);
        assertThat(sessionRow.get("day_close_status")).isEqualTo("PENDING_VERIFICATION");

        // 2. Back-office verification: PENDING_VERIFICATION -> VERIFIED.
        registerSessionService.verifyDayClose(sessionId, null);
        String verifiedStatus = jdbcTemplate.queryForObject(
                "SELECT day_close_status FROM register_sessions WHERE id = ?", String.class, sessionId);
        assertThat(verifiedStatus).isEqualTo("VERIFIED");

        // 3. Post the variance: shortage DEBITS the variance account (5140) and CREDITS
        //    the cash account (1010); the CAS terminates the day-close workflow.
        RegisterSessionResponse dayClosed = registerSessionService.postVariance(sessionId,
                new RegisterSessionDto.PostVarianceRequest(cashAccountId, varianceAccountId, false, null), null);
        assertThat(dayClosed.status()).isEqualTo("CLOSED");

        Map<String, Object> varianceEntry = jdbcTemplate.queryForMap(
                "SELECT max(e.id) AS entry_id, max(e.source_type) AS source_type, count(l.id) AS lines, " +
                        "COALESCE(sum(l.debit) FILTER (WHERE l.account_id = ?), 0) AS variance_debit, " +
                        "COALESCE(sum(l.credit) FILTER (WHERE l.account_id = ?), 0) AS cash_credit " +
                        "FROM journal_entries e JOIN journal_entry_lines l ON l.journal_entry_id = e.id " +
                        "WHERE e.organization_id = ? AND e.source_type = 'REGISTER_VARIANCE' AND e.source_id = ?",
                varianceAccountId, cashAccountId, organizationId, sessionId);
        assertThat(((Number) varianceEntry.get("lines")).intValue()).isEqualTo(2);
        assertThat((BigDecimal) varianceEntry.get("variance_debit")).isEqualByComparingTo(shortage);
        assertThat((BigDecimal) varianceEntry.get("cash_credit")).isEqualByComparingTo(shortage);
        Long journalId = ((Number) varianceEntry.get("entry_id")).longValue();

        sessionRow = jdbcTemplate.queryForMap(
                "SELECT day_close_status, variance_posted_journal_id FROM register_sessions WHERE id = ?", sessionId);
        assertThat(sessionRow.get("day_close_status")).isEqualTo("CLOSED");
        assertThat(((Number) sessionRow.get("variance_posted_journal_id")).longValue()).isEqualTo(journalId);

        // 4a. Service-level idempotency guard: the session is no longer VERIFIED, so the
        //     VERIFIED -> CLOSED compare-and-swap rejects a second postVariance.
        assertThatThrownBy(() -> registerSessionService.postVariance(sessionId,
                new RegisterSessionDto.PostVarianceRequest(cashAccountId, varianceAccountId, false, null), null))
                .isInstanceOf(IllegalStateException.class);

        // 4b. Engine-level idempotency: posting the same source again returns the SAME
        //     journal id and does NOT duplicate the entry.
        Long repeated = ledgerPostingContract.postBalancedEntry(new LedgerPostingContract.LedgerPostingCommand(
                organizationId, storeId, LocalDate.now(), "REGISTER_VARIANCE", sessionId,
                "Register session " + sessionId + " cash variance " + shortage.negate().toPlainString(),
                List.of(new LedgerPostingContract.LedgerLine(varianceAccountId, shortage, null,
                                null, null, null, null),
                        new LedgerPostingContract.LedgerLine(cashAccountId, null, shortage,
                                null, null, null, null))));
        assertThat(repeated).isEqualTo(journalId);
        Integer entryCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM journal_entries WHERE organization_id = ? " +
                        "AND source_type = 'REGISTER_VARIANCE' AND source_id = ?",
                Integer.class, organizationId, sessionId);
        assertThat(entryCount).isEqualTo(1);
    }
}
