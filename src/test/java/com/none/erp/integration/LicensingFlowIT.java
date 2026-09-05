package com.none.erp.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.TestcontainersConfiguration;
import com.none.erp.licensing.application.dto.LicenseDto;
import com.none.erp.licensing.application.service.LicenseService;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Offline licensing flow against real PostgreSQL: a paid subscription with plan features
 * is seeded for the tenant, a license is issued and bound to a hardware fingerprint, and
 * the signed key validates. A second organization with no subscription resolves to the
 * seeded FREE plan (V547). The signing key pair is generated in-test and injected through
 * the same {@code license.signing.*} properties a deployment would use — no key material
 * is committed anywhere.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class LicensingFlowIT {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static KeyPair signingKeys;

    @Autowired private LicenseService licenseService;
    @Autowired private JdbcTemplate jdbcTemplate;

    private Long organizationId;
    private Long userId;

    @BeforeAll
    static void generateSigningKeys() throws Exception {
        // ECDSA P-384 keeps test startup fast; the RSA-4096 path is covered by unit tests.
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(384);
        signingKeys = generator.generateKeyPair();
    }

    @DynamicPropertySource
    static void registerTestProperties(DynamicPropertyRegistry registry) {
        registry.add("jwt.secret", () -> UUID.randomUUID() + UUID.randomUUID().toString());
        registry.add("license.issuance-enabled", () -> "true");
        registry.add("license.signing.algorithm", () -> "ES384");
        registry.add("license.signing.private-key", () -> pem(
                "-----BEGIN PRIVATE KEY-----\n", Base64.getMimeEncoder().encodeToString(signingKeys.getPrivate().getEncoded()),
                "\n-----END PRIVATE KEY-----"));
        registry.add("license.signing.public-key", () -> pem(
                "-----BEGIN PUBLIC KEY-----\n", Base64.getMimeEncoder().encodeToString(signingKeys.getPublic().getEncoded()),
                "\n-----END PUBLIC KEY-----"));
    }

    private static String pem(String begin, String body, String end) {
        return begin + body + end;
    }

    @BeforeEach
    void seedTenant() {
        List<Long> orgs = jdbcTemplate.queryForList("SELECT id FROM organizations ORDER BY id LIMIT 1", Long.class);
        List<Long> users = jdbcTemplate.queryForList("SELECT id FROM users ORDER BY id LIMIT 1", Long.class);
        Assumptions.assumeTrue(!orgs.isEmpty() && !users.isEmpty(), "Seeded org and user required");
        organizationId = orgs.getFirst();
        userId = users.getFirst();
    }

    @AfterEach
    void clearContext() {
        CurrentUserContext.clear();
    }

    @Test
    void issuesAndValidatesALicenseBoundToThePaidPlanAndItsFeatures() throws Exception {
        CurrentUserContext.set(userId, organizationId, List.of("ORG_ADMIN"));
        // Seed a paid plan with quotas and an active subscription for the tenant.
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Long planId = jdbcTemplate.queryForObject(
                "INSERT INTO plans (code, name, billing_cycle, price, currency, grace_period_days, is_active, is_public, version) " +
                        "VALUES (?, ?, 'MONTHLY', 999.00, 'INR', 7, TRUE, TRUE, 1) RETURNING id",
                Long.class, "PRO-" + suffix, "Professional " + suffix);
        jdbcTemplate.update("INSERT INTO plan_features (plan_id, feature_key, is_enabled, quota_limit, version) VALUES " +
                        "(?, 'MAX_STORES', TRUE, 10, 1), (?, 'MAX_USERS', TRUE, 25, 1), (?, 'DISABLED_FEATURE', FALSE, NULL, 1)",
                planId, planId, planId);
        jdbcTemplate.update("INSERT INTO subscriptions (organization_id, plan_id, status, billing_cycle, start_date, end_date) " +
                        "VALUES (?, ?, 'ACTIVE', 'MONTHLY', now(), now() + interval '30 days')",
                organizationId, planId);

        LicenseDto.LicenseIssuedResponse issued = licenseService.issue(
                new LicenseDto.IssueLicenseRequest(null, "HW-POS-001"));

        assertThat(issued.planCode()).isEqualTo("PRO-" + suffix);
        assertThat(issued.gracePeriodDays()).isEqualTo(7);
        assertThat(issued.expiresAt()).isNotNull();
        assertThat(issued.features()).containsEntry("MAX_STORES", 10L).containsEntry("MAX_USERS", 25L);
        // Disabled features are never embedded.
        assertThat(issued.features()).doesNotContainKey("DISABLED_FEATURE");

        // The signed key persists as the single active license row for the organization.
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT license_key, hardware_fingerprint, is_active, issued_at, expires_at " +
                        "FROM license_keys WHERE organization_id = ?", organizationId);
        assertThat(row.get("license_key")).isEqualTo(issued.licenseKey());
        assertThat(row.get("hardware_fingerprint")).isEqualTo("HW-POS-001");
        assertThat(row.get("is_active")).isEqualTo(true);

        // Offline validation: right hardware, valid window.
        LicenseDto.LicenseValidationResponse valid = licenseService.validate(
                new LicenseDto.ValidateLicenseRequest(issued.licenseKey(), "HW-POS-001"));
        assertThat(valid.valid()).isTrue();
        assertThat(valid.planCode()).isEqualTo(issued.planCode());
        assertThat(valid.features()).containsEntry("MAX_STORES", 10L);

        // Online path recorded the verification on the active license row.
        OffsetDateTimeSummary summary = jdbcTemplate.queryForObject(
                "SELECT count(*) AS c, max(last_verified_at) AS v FROM license_keys " +
                        "WHERE organization_id = ? AND is_active",
                (rs, i) -> new OffsetDateTimeSummary(rs.getInt(1), rs.getTimestamp(2) != null), organizationId);
        assertThat(summary.count()).isEqualTo(1);
        assertThat(summary.verified()).isTrue();

        // Wrong hardware is a business-level rejection.
        LicenseDto.LicenseValidationResponse wrongHardware = licenseService.validate(
                new LicenseDto.ValidateLicenseRequest(issued.licenseKey(), "HW-OTHER"));
        assertThat(wrongHardware.valid()).isFalse();
        assertThat(wrongHardware.reason()).contains("different hardware fingerprint");

        // Re-issuance (e.g. hardware change) retires the old row.
        LicenseDto.LicenseIssuedResponse reissued = licenseService.issue(
                new LicenseDto.IssueLicenseRequest(null, "HW-POS-002"));
        Integer activeCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM license_keys WHERE organization_id = ? AND is_active", Integer.class, organizationId);
        assertThat(activeCount).isEqualTo(1);
        LicenseDto.LicenseValidationResponse oldKey = licenseService.validate(
                new LicenseDto.ValidateLicenseRequest(issued.licenseKey(), "HW-POS-001"));
        // The old key still verifies cryptographically (offline) — but the DB tracks only
        // the newest active row.
        assertThat(oldKey.valid()).isTrue();
        assertThat(reissued.licenseKey()).isNotEqualTo(issued.licenseKey());
    }

    @Test
    void anOrganizationWithoutSubscriptionResolvesToTheSeededFreePlan() {
        // A superadmin issues for the new organization explicitly (regular users are bound
        // to their own organization).
        CurrentUserContext.set(userId, organizationId, List.of("ORG_ADMIN", "SUPERADMIN"));
        Long orgWithoutSubscription = jdbcTemplate.queryForObject(
                "INSERT INTO organizations (code, name, legal_name, base_currency, timezone, is_active, created_at, updated_at, created_by, updated_by) " +
                        "VALUES (?, ?, ?, 'INR', 'Asia/Kolkata', TRUE, now(), now(), ?, ?) RETURNING id",
                Long.class, "FREEORG-" + UUID.randomUUID().toString().substring(0, 6),
                "Free org", "Free org legal", userId, userId);

        LicenseDto.PlanResponse plan = licenseService.currentPlan(orgWithoutSubscription);

        assertThat(plan.planCode()).isEqualTo("FREE");
        assertThat(plan.planName()).isEqualTo("Free");
        assertThat(plan.expiresAt()).isNull();

        LicenseDto.LicenseIssuedResponse issued = licenseService.issue(
                new LicenseDto.IssueLicenseRequest(orgWithoutSubscription, "HW-FREE-1"));
        assertThat(issued.planCode()).isEqualTo("FREE");
        assertThat(issued.expiresAt()).isNull();

        LicenseDto.LicenseValidationResponse validated = licenseService.validate(
                new LicenseDto.ValidateLicenseRequest(issued.licenseKey(), "HW-FREE-1"));
        assertThat(validated.valid()).isTrue();
    }

    private record OffsetDateTimeSummary(int count, boolean verified) {}
}
