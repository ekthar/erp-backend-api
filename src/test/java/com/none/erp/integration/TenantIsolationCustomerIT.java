package com.none.erp.integration;

import com.none.erp.TestcontainersConfiguration;
import com.none.erp.customer.application.dto.CustomerDto;
import com.none.erp.customer.application.service.CustomerService;
import com.none.erp.customer.domain.exception.CustomerExceptions;
import com.none.erp.onboarding.application.dto.OnboardingDto;
import com.none.erp.onboarding.application.service.OnboardingOrganizationService;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tenant isolation and PII-at-rest for the customer master against real PostgreSQL
 * (Flyway V1..V557 applied by the application context). Two fully provisioned tenants
 * are created through the real onboarding orchestration; {@code security.pii.encryption-key}
 * is pinned via {@link DynamicPropertySource} to a fixed base64 32-byte key so the
 * customer repository runs in ENCRYPTED (not degraded) mode. The test pins:
 * <ol>
 *   <li>a customer created in org A stores its phone AES-256-GCM encrypted in
 *       parties.phone: the raw column value differs from the plaintext;</li>
 *   <li>reading through the service in org A decrypts back to the exact plaintext;</li>
 *   <li>org B cannot read, update or status-change the customer — every cross-tenant
 *       access surfaces as the domain NotFound (no data leak through the exception).</li>
 * </ol>
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class TenantIsolationCustomerIT {

    /** 32 ASCII bytes -> a valid base64 256-bit key; fixed so the test is deterministic. */
    private static final String PII_KEY = Base64.getEncoder()
            .encodeToString("0123456789ABCDEF0123456789ABCDEF".getBytes(StandardCharsets.UTF_8));

    private static final String PHONE_PLAINTEXT = "+919876543210";

    @Autowired private OnboardingOrganizationService onboardingOrganizationService;
    @Autowired private CustomerService customerService;
    @Autowired private JdbcTemplate jdbcTemplate;

    private Long orgA;
    private Long adminA;
    private Long orgB;
    private Long adminB;

    @DynamicPropertySource
    static void registerTestProperties(DynamicPropertyRegistry registry) {
        registry.add("jwt.secret", () -> UUID.randomUUID() + UUID.randomUUID().toString());
        // Turns PiiCryptoService from DEGRADED (plaintext passthrough) into ENCRYPTED mode.
        registry.add("security.pii.encryption-key", () -> PII_KEY);
    }

    @AfterEach
    void clearContext() {
        CurrentUserContext.clear();
    }

    @Test
    void customerPhoneIsEncryptedAtRestDecryptsForTheOwningTenantAndIsInvisibleToAnotherTenant() {
        seedTwoTenants();

        // 1. Org A creates a customer carrying a phone number.
        CurrentUserContext.set(adminA, orgA, List.of("ORG_ADMIN"));
        String code = "C-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        CustomerDto.CustomerResponse customer = customerService.create(new CustomerDto.CreateCustomerRequest(
                code, "Isolated Customer Legal", "Isolated Customer", null,
                PHONE_PLAINTEXT, "isolated@example.test", null,
                new BigDecimal("0.00"), 0, "B2C", null, null, null));
        assertThat(customer.organizationId()).isEqualTo(orgA);

        // 2. At rest the phone column holds ciphertext, not the plaintext.
        String storedPhone = jdbcTemplate.queryForObject(
                "SELECT phone FROM parties WHERE id = ?", String.class, customer.id());
        assertThat(storedPhone).isNotBlank().isNotEqualTo(PHONE_PLAINTEXT);

        // 3. The owning tenant reads the decrypted value back.
        CustomerDto.CustomerResponse readByOwner = customerService.get(customer.id());
        assertThat(readByOwner.phone()).isEqualTo(PHONE_PLAINTEXT);
        assertThat(readByOwner.email()).isEqualTo("isolated@example.test");

        // 4. Org B gets the domain NotFound for read, update and status change — the
        //    organization scoping makes the row invisible, it is not a permission error.
        CurrentUserContext.set(adminB, orgB, List.of("ORG_ADMIN"));

        assertThatThrownBy(() -> customerService.get(customer.id()))
                .isInstanceOf(CustomerExceptions.NotFound.class);
        assertThatThrownBy(() -> customerService.update(customer.id(), new CustomerDto.UpdateCustomerRequest(
                "Hijacked Legal", "Hijacked", null, "+911111111111", "attacker@example.test",
                null, new BigDecimal("0.00"), 0, "B2C", null, null, null, true, customer.version())))
                .isInstanceOf(CustomerExceptions.NotFound.class);
        assertThatThrownBy(() -> customerService.changeStatus(customer.id(), false,
                        new CustomerDto.StatusChangeRequest(customer.version())))
                .isInstanceOf(CustomerExceptions.NotFound.class);

        // Nothing changed: the stored ciphertext is untouched by the cross-tenant attempts.
        String phoneAfter = jdbcTemplate.queryForObject(
                "SELECT phone FROM parties WHERE id = ?", String.class, customer.id());
        assertThat(phoneAfter).isEqualTo(storedPhone);
    }

    private void seedTwoTenants() {
        String suffixA = UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT);
        // organizations.created_by is NOT NULL + FK to users: provision as the
        // V4-seeded superadmin actor.
        Long actorId = jdbcTemplate.queryForObject(
                "SELECT id FROM users WHERE username = 'superadmin'", Long.class);
        CurrentUserContext.set(actorId, null);
        OnboardingDto.CreateOrganizationResponse a = onboardingOrganizationService.createWithOnboarding(
                new OnboardingDto.CreateOrganizationRequest(
                        "IT" + suffixA, "Tenant A " + suffixA, "Tenant A " + suffixA + " Ltd.",
                        "INR", "UTC", null, "tenant-a-" + suffixA.toLowerCase(Locale.ROOT) + "@it.test",
                        null, null, null));
        orgA = a.organization().id();
        adminA = a.onboarding().adminUserId();

        String suffixB = UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT);
        OnboardingDto.CreateOrganizationResponse b = onboardingOrganizationService.createWithOnboarding(
                new OnboardingDto.CreateOrganizationRequest(
                        "IT" + suffixB, "Tenant B " + suffixB, "Tenant B " + suffixB + " Ltd.",
                        "INR", "UTC", null, "tenant-b-" + suffixB.toLowerCase(Locale.ROOT) + "@it.test",
                        null, null, null));
        orgB = b.organization().id();
        adminB = b.onboarding().adminUserId();
    }
}
