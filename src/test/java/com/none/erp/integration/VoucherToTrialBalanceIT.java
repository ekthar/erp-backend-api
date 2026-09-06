package com.none.erp.integration;

import com.none.erp.TestcontainersConfiguration;
import com.none.erp.accounting.application.dto.AccountingDto;
import com.none.erp.accounting.application.service.AccountingService;
import com.none.erp.accounting.contract.ChartOfAccountsProvisioningContract;
import com.none.erp.accounting.voucher.application.dto.VoucherDto;
import com.none.erp.accounting.voucher.application.service.VoucherService;
import com.none.erp.onboarding.application.dto.OnboardingDto;
import com.none.erp.onboarding.application.service.OnboardingOrganizationService;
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

/**
 * Voucher-to-trial-balance flow against real PostgreSQL (Flyway V1..V557 applied by the
 * application context). A fully provisioned tenant is created through the real onboarding
 * orchestration ({@link OnboardingOrganizationService}), the well-known accounts are
 * resolved through the chart-of-accounts provisioning contract, then a CASH_PAYMENT
 * voucher is posted through the real {@link VoucherService}. The test pins:
 * <ol>
 *   <li>the voucher posts exactly one balanced journal entry with sourceType
 *       VOUCHER_CASH_PAYMENT and sourceId = voucher id (debit = credit = amount);</li>
 *   <li>the trial balance service reflects the movement on both touched accounts;</li>
 *   <li>voiding flips the voucher to VOID while the journal entry stays untouched
 *       (no reversal entry, status still POSTED).</li>
 * </ol>
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class VoucherToTrialBalanceIT {

    @Autowired private OnboardingOrganizationService onboardingOrganizationService;
    @Autowired private ChartOfAccountsProvisioningContract chartOfAccountsProvisioningContract;
    @Autowired private VoucherService voucherService;
    @Autowired private AccountingService accountingService;
    @Autowired private JdbcTemplate jdbcTemplate;

    private Long organizationId;
    private Long adminUserId;
    private Long storeId;
    private Map<String, Long> accounts;
    private final BigDecimal amount = new BigDecimal("250.00");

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
                        "IT" + suffix, "Voucher IT Org " + suffix, "Voucher IT Org " + suffix + " Ltd.",
                        "INR", "UTC", null, "voucher-" + suffix.toLowerCase(Locale.ROOT) + "@it.test",
                        null, null, null));
        organizationId = created.organization().id();
        adminUserId = created.onboarding().adminUserId();
        storeId = created.onboarding().storeId();
        assertThat(created.organization().isActive()).isTrue();

        CurrentUserContext.set(adminUserId, organizationId, List.of("ORG_ADMIN"), storeId);

        // The organization already has its chart of accounts from onboarding, so the
        // contract takes the idempotent resolve-existing path and hands back the
        // well-known key -> account id map (CASH, BANK, SALES, PURCHASE, ...).
        accounts = chartOfAccountsProvisioningContract.provisionBaseline(organizationId, "INR");
        assertThat(accounts).containsKeys("CASH", "BANK", "SALES", "PURCHASE");
    }

    @AfterEach
    void clearContext() {
        CurrentUserContext.clear();
    }

    @Test
    void cashPaymentVoucherPostsABalancedJournalEntryShowsUpInTheTrialBalanceAndVoidLeavesTheJournalUntouched() {
        LocalDate voucherDate = LocalDate.now();
        VoucherDto.VoucherResponse voucher = voucherService.create(new VoucherDto.CreateVoucherRequest(
                "CASH_PAYMENT", voucherDate, null, accounts.get("CASH"), null, null,
                "IT cash purchase payment", false, null, null,
                List.of(new VoucherDto.VoucherLineRequest(accounts.get("PURCHASE"), amount, null,
                                null, null, null, null, "Cash purchase"),
                        new VoucherDto.VoucherLineRequest(accounts.get("CASH"), null, amount,
                                null, null, null, null, "Cash paid"))));

        // 1. One balanced journal entry stamped VOUCHER_CASH_PAYMENT / voucher id.
        assertThat(voucher.status()).isEqualTo("POSTED");
        assertThat(voucher.journalEntryId()).isNotNull();
        assertThat(voucher.totalAmount()).isEqualByComparingTo(amount);

        Map<String, Object> posting = jdbcTemplate.queryForMap(
                "SELECT count(l.id) AS lines, COALESCE(sum(l.debit), 0) AS debits, COALESCE(sum(l.credit), 0) AS credits, " +
                        "max(e.status) AS status, max(e.source_id) AS source_id " +
                        "FROM journal_entries e JOIN journal_entry_lines l ON l.journal_entry_id = e.id " +
                        "WHERE e.organization_id = ? AND e.source_type = 'VOUCHER_CASH_PAYMENT'",
                organizationId);
        assertThat(((Number) posting.get("source_id")).longValue()).isEqualTo(voucher.id());
        assertThat(((Number) posting.get("lines")).intValue()).isEqualTo(2);
        assertThat((BigDecimal) posting.get("debits")).isEqualByComparingTo(amount);
        assertThat((BigDecimal) posting.get("credits")).isEqualByComparingTo(amount);
        assertThat(posting.get("status")).isEqualTo("POSTED");

        // The voucher header carries the same direction as the lines: the cash account
        // was credited and the purchase account debited.
        Integer cashCreditLines = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM voucher_lines vl JOIN vouchers v ON v.id = vl.voucher_id " +
                        "WHERE v.organization_id = ? AND vl.account_id = ? AND vl.credit > 0",
                Integer.class, organizationId, accounts.get("CASH"));
        Integer purchaseDebitLines = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM voucher_lines vl JOIN vouchers v ON v.id = vl.voucher_id " +
                        "WHERE v.organization_id = ? AND vl.account_id = ? AND vl.debit > 0",
                Integer.class, organizationId, accounts.get("PURCHASE"));
        assertThat(cashCreditLines).isEqualTo(1);
        assertThat(purchaseDebitLines).isEqualTo(1);

        // 2. The trial balance reflects the movement on both touched accounts and still
        //    balances in total.
        AccountingDto.TrialBalanceResponse trialBalance = accountingService.trialBalance(voucherDate, voucherDate);
        AccountingDto.TrialBalanceLine purchaseLine = lineFor(trialBalance, "5010");
        AccountingDto.TrialBalanceLine cashLine = lineFor(trialBalance, "1010");
        assertThat(purchaseLine.debit()).isEqualByComparingTo(amount);
        assertThat(purchaseLine.credit()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(cashLine.credit()).isEqualByComparingTo(amount);
        assertThat(cashLine.debit()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(trialBalance.totalDebit()).isEqualByComparingTo(trialBalance.totalCredit());

        // 3. Void: POSTED -> VOID with the original journal entry deliberately untouched.
        VoucherDto.VoucherResponse voided = voucherService.voidVoucher(voucher.id(), voucher.version());
        assertThat(voided.status()).isEqualTo("VOID");

        Integer entryCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM journal_entries WHERE organization_id = ? " +
                        "AND source_type = 'VOUCHER_CASH_PAYMENT' AND source_id = ?",
                Integer.class, organizationId, voucher.id());
        assertThat(entryCount).isEqualTo(1);
        Map<String, Object> journalAfterVoid = jdbcTemplate.queryForMap(
                "SELECT max(e.status) AS status, count(l.id) AS lines, " +
                        "COALESCE(sum(l.debit), 0) AS debits, COALESCE(sum(l.credit), 0) AS credits " +
                        "FROM journal_entries e JOIN journal_entry_lines l ON l.journal_entry_id = e.id " +
                        "WHERE e.organization_id = ? AND e.source_type = 'VOUCHER_CASH_PAYMENT' AND e.source_id = ?",
                organizationId, voucher.id());
        assertThat(journalAfterVoid.get("status")).isEqualTo("POSTED");
        assertThat(((Number) journalAfterVoid.get("lines")).intValue()).isEqualTo(2);
        assertThat((BigDecimal) journalAfterVoid.get("debits")).isEqualByComparingTo(amount);
        assertThat((BigDecimal) journalAfterVoid.get("credits")).isEqualByComparingTo(amount);
    }

    private AccountingDto.TrialBalanceLine lineFor(AccountingDto.TrialBalanceResponse trialBalance, String code) {
        return trialBalance.lines().stream()
                .filter(l -> l.code().equals(code))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Trial balance is missing account " + code));
    }
}
