package com.none.erp.integration;

import com.none.erp.TestcontainersConfiguration;
import com.none.erp.accounting.contract.ChartOfAccountsProvisioningContract;
import com.none.erp.onboarding.application.dto.OnboardingDto;
import com.none.erp.onboarding.application.service.OnboardingOrganizationService;
import com.none.erp.pdc.application.dto.PdcDto;
import com.none.erp.pdc.application.service.PdcService;
import com.none.erp.pdc.domain.exception.PdcExceptions;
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
 * Post-dated cheque lifecycle against real PostgreSQL (Flyway V1..V557 applied by the
 * application context). A fully provisioned tenant is created through the real onboarding
 * orchestration, the BANK account (1020) plays the cheque's bank ledger and the Accounts
 * Payable account (2010) the counter ledger. The test pins the PDC module's guarantees:
 * <ol>
 *   <li>a per-day PAYMENT limit is enforced: a second cheque pushing the day's total
 *       over max_total is rejected with {@link PdcExceptions.LimitExceeded};</li>
 *   <li>CLEARING a PAYMENT cheque posts one balanced entry (sourceType
 *       PDC_PAYMENT_CLEARED) that CREDITS the bank and DEBITS the counter ledger;</li>
 *   <li>BOUNCING posts the reversal (sourceType PDC_PAYMENT_BOUNCE) that DEBITS the
 *       bank back, and the bounced cheque can be RESUBMITTED as a NEW pending cheque
 *       linked through resubmission_of_id;</li>
 *   <li>NOT_CLEARED changes status only — no journal entry is posted.</li>
 * </ol>
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class PdcLifecycleIT {

    @Autowired private OnboardingOrganizationService onboardingOrganizationService;
    @Autowired private ChartOfAccountsProvisioningContract chartOfAccountsProvisioningContract;
    @Autowired private PdcService pdcService;
    @Autowired private JdbcTemplate jdbcTemplate;

    private Long organizationId;
    private Long adminUserId;
    private Long storeId;
    private Long bankAccountId;
    private Long counterLedgerAccountId;
    private LocalDate today;

    @DynamicPropertySource
    static void registerTestProperties(DynamicPropertyRegistry registry) {
        registry.add("jwt.secret", () -> UUID.randomUUID() + UUID.randomUUID().toString());
    }

    @BeforeEach
    void seedOnboardedTenant() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT);
        // organizations.created_by is NOT NULL + FK to users: provision as the
        // V4-seeded superadmin actor.
        Long actorId = jdbcTemplate.queryForObject(
                "SELECT id FROM users WHERE username = 'superadmin'", Long.class);
        CurrentUserContext.set(actorId, null);
        OnboardingDto.CreateOrganizationResponse created = onboardingOrganizationService.createWithOnboarding(
                new OnboardingDto.CreateOrganizationRequest(
                        "IT" + suffix, "PDC IT Org " + suffix, "PDC IT Org " + suffix + " Ltd.",
                        "INR", "UTC", null, "pdc-" + suffix.toLowerCase(Locale.ROOT) + "@it.test",
                        null, null, null));
        organizationId = created.organization().id();
        adminUserId = created.onboarding().adminUserId();
        storeId = created.onboarding().storeId();
        CurrentUserContext.set(adminUserId, organizationId, List.of("ORG_ADMIN"), storeId);

        Map<String, Long> accounts = chartOfAccountsProvisioningContract.provisionBaseline(organizationId, "INR");
        bankAccountId = accounts.get("BANK");
        counterLedgerAccountId = accounts.get("AP");
        today = LocalDate.now();
    }

    @AfterEach
    void clearContext() {
        CurrentUserContext.clear();
    }

    @Test
    void paymentChequeLifecycleEnforcesDayLimitsAndPostsCorrectDirectionOnClearBounceAndNothingOnNotCleared() {
        // 1. Day limit of 100.00 for today; first 60.00 payment cheque fits, second 60.00
        //    would push the day to 120.00 and is rejected.
        pdcService.upsertLimit(new PdcDto.LimitRequest(today, new BigDecimal("100.00")));

        PdcDto.ChequeRequest chequeRequest = new PdcDto.ChequeRequest(
                "CH-IT-1", bankAccountId, counterLedgerAccountId, null,
                new BigDecimal("60.00"), today, today, null);
        PdcDto.ChequeResponse first = pdcService.createPayment(chequeRequest);
        assertThat(first.status()).isEqualTo("PENDING");
        assertThat(first.direction()).isEqualTo("PAYMENT");

        assertThatThrownBy(() -> pdcService.createPayment(new PdcDto.ChequeRequest(
                        "CH-IT-2", bankAccountId, counterLedgerAccountId, null,
                        new BigDecimal("60.00"), today, today, null)))
                .isInstanceOf(PdcExceptions.LimitExceeded.class);

        // 2. Clearing the payment cheque: the bank is CREDITED (money leaves), the
        //    counter ledger (payables) is DEBITED. One balanced PDC_PAYMENT_CLEARED entry.
        PdcDto.ChequeResponse cleared = pdcService.clear(first.id(),
                new PdcDto.ClearRequest("CLEARED", null, first.version()));
        assertThat(cleared.status()).isEqualTo("CLEARED");
        assertThat(cleared.journalEntryId()).isNotNull();
        assertThat(cleared.clearedAt()).isNotNull();

        Map<String, Object> clearingEntry = jdbcTemplate.queryForMap(
                "SELECT count(l.id) AS lines, " +
                        "COALESCE(sum(l.credit) FILTER (WHERE l.account_id = ?), 0) AS bank_credit, " +
                        "COALESCE(sum(l.debit) FILTER (WHERE l.account_id = ?), 0) AS counter_debit " +
                        "FROM journal_entries e JOIN journal_entry_lines l ON l.journal_entry_id = e.id " +
                        "WHERE e.organization_id = ? AND e.source_type = 'PDC_PAYMENT_CLEARED' AND e.source_id = ?",
                bankAccountId, counterLedgerAccountId, organizationId, first.id());
        assertThat(((Number) clearingEntry.get("lines")).intValue()).isEqualTo(2);
        assertThat((BigDecimal) clearingEntry.get("bank_credit")).isEqualByComparingTo(new BigDecimal("60.00"));
        assertThat((BigDecimal) clearingEntry.get("counter_debit")).isEqualByComparingTo(new BigDecimal("60.00"));

        // 3. Bounce on a different (unlimited) post date: the reversal entry DEBITS the
        //    bank back and CREDITS the counter ledger.
        LocalDate bounceDate = today.plusDays(1);
        PdcDto.ChequeResponse bounced = pdcService.createPayment(new PdcDto.ChequeRequest(
                "CH-IT-3", bankAccountId, counterLedgerAccountId, null,
                new BigDecimal("40.00"), bounceDate, bounceDate, null));
        PdcDto.ChequeResponse afterBounce = pdcService.clear(bounced.id(),
                new PdcDto.ClearRequest("BOUNCED", "cheque dishonoured", bounced.version()));
        assertThat(afterBounce.status()).isEqualTo("BOUNCED");
        assertThat(afterBounce.journalEntryId()).isNotNull();

        Map<String, Object> bounceEntry = jdbcTemplate.queryForMap(
                "SELECT COALESCE(sum(l.debit) FILTER (WHERE l.account_id = ?), 0) AS bank_debit, " +
                        "COALESCE(sum(l.credit) FILTER (WHERE l.account_id = ?), 0) AS counter_credit " +
                        "FROM journal_entries e JOIN journal_entry_lines l ON l.journal_entry_id = e.id " +
                        "WHERE e.organization_id = ? AND e.source_type = 'PDC_PAYMENT_BOUNCE' AND e.source_id = ?",
                bankAccountId, counterLedgerAccountId, organizationId, bounced.id());
        assertThat((BigDecimal) bounceEntry.get("bank_debit")).isEqualByComparingTo(new BigDecimal("40.00"));
        assertThat((BigDecimal) bounceEntry.get("counter_credit")).isEqualByComparingTo(new BigDecimal("40.00"));

        // 4. Resubmission of the bounced cheque: a NEW PENDING payment cheque, same
        //    direction/amount/accounts, linked back through resubmission_of_id. The
        //    bounced original stays for the audit trail.
        PdcDto.ChequeResponse resubmitted = pdcService.resubmit(bounced.id(),
                new PdcDto.ResubmitRequest(today.plusDays(2), null));
        assertThat(resubmitted.id()).isNotEqualTo(bounced.id());
        assertThat(resubmitted.status()).isEqualTo("PENDING");
        assertThat(resubmitted.direction()).isEqualTo("PAYMENT");
        assertThat(resubmitted.amount()).isEqualByComparingTo(new BigDecimal("40.00"));
        assertThat(resubmitted.resubmissionOfId()).isEqualTo(bounced.id());
        assertThat(resubmitted.journalEntryId()).isNull();

        // 5. NOT_CLEARED: status-only transition, NO ledger posting by design.
        LocalDate limboDate = today.plusDays(3);
        PdcDto.ChequeResponse limbo = pdcService.createPayment(new PdcDto.ChequeRequest(
                "CH-IT-4", bankAccountId, counterLedgerAccountId, null,
                new BigDecimal("10.00"), limboDate, limboDate, null));
        PdcDto.ChequeResponse notCleared = pdcService.clear(limbo.id(),
                new PdcDto.ClearRequest("NOT_CLEARED", null, limbo.version()));
        assertThat(notCleared.status()).isEqualTo("NOT_CLEARED");
        assertThat(notCleared.journalEntryId()).isNull();
        Integer postingsForLimbo = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM journal_entries WHERE organization_id = ? AND source_id = ? " +
                        "AND source_type LIKE 'PDC_%'",
                Integer.class, organizationId, limbo.id());
        assertThat(postingsForLimbo).isZero();
    }
}
