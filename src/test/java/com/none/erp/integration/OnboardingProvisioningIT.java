package com.none.erp.integration;

import com.none.erp.TestcontainersConfiguration;
import com.none.erp.accounting.contract.ChartOfAccountsProvisioningContract;
import com.none.erp.onboarding.application.dto.OnboardingDto;
import com.none.erp.onboarding.application.service.OnboardingOrganizationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * First-run tenant provisioning against real PostgreSQL (Flyway V1..V557 applied by the
 * application context). Exercises {@link OnboardingOrganizationService#createWithOnboarding}
 * end to end with a GENERATED admin password (the caller-supplied-password branch is
 * plain bcrypt in the same code path) and asserts a tenant comes out usable with no
 * manual steps:
 * <ol>
 *   <li>the organizations row is active;</li>
 *   <li>the standard chart of accounts is in place: 26 account groups and the 9 well-known
 *       keyed accounts (CASH, BANK, AR, AP, GST_PAYABLE, SALES, PURCHASE, CAPITAL,
 *       CASH_EXCESS_SHORTAGE) resolve through the provisioning contract;</li>
 *   <li>the 5 system roles exist and carry non-empty role_permissions grants;</li>
 *   <li>the MAIN store exists and the admin user has the ORGANIZATION ADMIN role plus a
 *       primary store link;</li>
 *   <li>the generated password is returned for one-time display, while only its bcrypt
 *       hash is stored (never the raw value);</li>
 *   <li>provisionBaseline is idempotent: a second call resolves the SAME account ids and
 *       creates no additional accounts.</li>
 * </ol>
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class OnboardingProvisioningIT {

    @Autowired private OnboardingOrganizationService onboardingOrganizationService;
    @Autowired private ChartOfAccountsProvisioningContract chartOfAccountsProvisioningContract;
    @Autowired private JdbcTemplate jdbcTemplate;

    @DynamicPropertySource
    static void registerTestProperties(DynamicPropertyRegistry registry) {
        registry.add("jwt.secret", () -> UUID.randomUUID() + UUID.randomUUID().toString());
    }

    @Test
    void createWithOnboardingProvisionsACompleteUsableTenantAndBaselineProvisioningIsIdempotent() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT);
        String code = "IT" + suffix;

        // organizations.created_by is NOT NULL + FK to users: provision as the
        // V4-seeded superadmin actor.
        Long actorId = jdbcTemplate.queryForObject(
                "SELECT id FROM users WHERE username = 'superadmin'", Long.class);
        CurrentUserContext.set(actorId, null);
        OnboardingDto.CreateOrganizationResponse created = onboardingOrganizationService.createWithOnboarding(
                new OnboardingDto.CreateOrganizationRequest(
                        code, "Onboarding IT Org " + suffix, "Onboarding IT Org " + suffix + " Ltd.",
                        "INR", "UTC", null, "onboarding-" + suffix.toLowerCase(Locale.ROOT) + "@it.test",
                        null, null, null));

        Long organizationId = created.organization().id();
        Long adminUserId = created.onboarding().adminUserId();
        Long storeId = created.onboarding().storeId();

        // 1. The tenant root row is active and the onboarding info reports what was seeded.
        assertThat(created.organization().isActive()).isTrue();
        Boolean activeInDb = jdbcTemplate.queryForObject(
                "SELECT is_active FROM organizations WHERE id = ?", Boolean.class, organizationId);
        assertThat(activeInDb).isTrue();

        // 2. Chart of accounts: 26 standard groups + the 9 well-known keyed accounts.
        Integer groupCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM account_groups WHERE organization_id = ?", Integer.class, organizationId);
        assertThat(groupCount).isEqualTo(26);

        Map<String, Long> accounts = chartOfAccountsProvisioningContract.provisionBaseline(organizationId, "INR");
        assertThat(accounts).containsOnlyKeys(
                "CASH", "BANK", "AR", "AP", "GST_PAYABLE", "SALES", "PURCHASE", "CAPITAL", "CASH_EXCESS_SHORTAGE");
        Integer accountCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM accounts WHERE organization_id = ?", Integer.class, organizationId);
        assertThat(accountCount).isEqualTo(9);

        // 3. The 5 V3 system roles exist for the org and carry real permission grants
        //    (role_permissions non-empty, ORGANIZATION data scope).
        List<String> roleNames = jdbcTemplate.queryForList(
                "SELECT name FROM roles WHERE organization_id = ? ORDER BY id", String.class, organizationId);
        assertThat(roleNames).hasSize(5);
        assertThat(roleNames).contains("Organization Admin");
        Integer permissionGrantCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM role_permissions rp JOIN roles r ON r.id = rp.role_id " +
                        "WHERE r.organization_id = ?",
                Integer.class, organizationId);
        assertThat(permissionGrantCount).isGreaterThan(0);

        // 4. MAIN store + admin user with the Organization Admin role and primary store link.
        Integer mainStoreCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM stores WHERE organization_id = ? AND code = 'MAIN'",
                Integer.class, organizationId);
        assertThat(mainStoreCount).isEqualTo(1);
        assertThat(created.onboarding().storeCode()).isEqualTo("MAIN");

        Map<String, Object> adminUser = jdbcTemplate.queryForMap(
                "SELECT username, is_active FROM users WHERE id = ?", adminUserId);
        assertThat(adminUser.get("is_active")).isEqualTo(true);
        Integer adminRoleCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM user_roles ur JOIN roles r ON r.id = ur.role_id " +
                        "WHERE ur.user_id = ? AND r.name = 'Organization Admin'",
                Integer.class, adminUserId);
        assertThat(adminRoleCount).isEqualTo(1);
        Long primaryStoreId = jdbcTemplate.queryForObject(
                "SELECT store_id FROM user_stores WHERE user_id = ? AND is_primary = TRUE",
                Long.class, adminUserId);
        assertThat(primaryStoreId).isEqualTo(storeId);

        // 5. Generated password: returned once for display, stored only as a bcrypt hash
        //    that is neither blank nor the raw value.
        String generatedPassword = created.onboarding().generatedPassword();
        assertThat(generatedPassword).isNotBlank();
        String storedHash = jdbcTemplate.queryForObject(
                "SELECT password_hash FROM users WHERE id = ?", String.class, adminUserId);
        assertThat(storedHash).isNotBlank().isNotEqualTo(generatedPassword);
        assertThat(storedHash).startsWith("$2");

        // 6. Idempotent skip: a second provisionBaseline call resolves the existing chart
        //    of accounts to the same ids and creates nothing new.
        Map<String, Long> secondRun = chartOfAccountsProvisioningContract.provisionBaseline(organizationId, "INR");
        assertThat(secondRun).isEqualTo(accounts);
        Integer accountCountAfter = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM accounts WHERE organization_id = ?", Integer.class, organizationId);
        assertThat(accountCountAfter).isEqualTo(9);
    }
}
