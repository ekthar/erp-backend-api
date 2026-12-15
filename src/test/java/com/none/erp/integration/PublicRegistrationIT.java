package com.none.erp.integration;

import com.none.erp.TestcontainersConfiguration;
import com.none.erp.auth.domain.repository.UserRepository;
import com.none.erp.auth.contract.RoleProvisioningContract;
import com.none.erp.onboarding.application.dto.OnboardingDto;
import com.none.erp.onboarding.application.service.BusinessProfileActivationService;
import com.none.erp.onboarding.application.service.PublicRegistrationService;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Progressive onboarding against real PostgreSQL. Signup creates a usable workspace from
 * four fields and leaves it in onboarding; authenticated activation then attaches the
 * legal name, address, phone, and GST registration and marks onboarding complete.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class PublicRegistrationIT {

    @Autowired private PublicRegistrationService publicRegistrationService;
    @Autowired private BusinessProfileActivationService activationService;
    @Autowired private UserRepository authUserRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbcTemplate;

    @DynamicPropertySource
    static void registerTestProperties(DynamicPropertyRegistry registry) {
        registry.add("jwt.secret", () -> UUID.randomUUID() + UUID.randomUUID().toString());
    }

    @Test
    void registrationCreatesAUsableWorkspaceWithoutBusinessDetails() {
        String suffix = suffix();
        String email = "owner-" + suffix.toLowerCase(Locale.ROOT) + "@example.com";

        OnboardingDto.RegisterResponse response = publicRegistrationService.register(
                new OnboardingDto.RegisterRequest(
                        "Acme Retail " + suffix,
                        "Owner Name",
                        email.toUpperCase(Locale.ROOT),
                        "secret123"));

        assertThat(response.organizationCode())
                .matches("^ACME-RETAIL(?:-[A-Z0-9]+)*-[A-Z2-9]{6}$");
        assertThat(response.email()).isEqualTo(email);
        assertThat(response.adminUsername())
                .isEqualTo(response.organizationCode().toLowerCase(Locale.ROOT) + "-admin");
        assertThat(CurrentUserContext.getCurrentUserId()).isEmpty();
        assertThat(CurrentUserContext.getCurrentOrganizationId()).isEmpty();

        Long platformActorId = jdbcTemplate.queryForObject(
                "SELECT id FROM users WHERE username = 'superadmin'", Long.class);
        Map<String, Object> organization = jdbcTemplate.queryForMap(
                "SELECT created_by, legal_name, onboarding_completed_at FROM organizations WHERE id = ?",
                response.organizationId());
        assertThat(organization.get("created_by")).isEqualTo(platformActorId);
        assertThat(organization.get("legal_name")).isNull();
        assertThat(organization.get("onboarding_completed_at")).isNull();

        Map<String, Object> admin = jdbcTemplate.queryForMap(
                "SELECT organization_id, email, display_name, password_hash FROM users WHERE id = ?",
                response.adminUserId());
        assertThat(admin.get("organization_id")).isEqualTo(response.organizationId());
        assertThat(admin.get("email")).isEqualTo(email);
        assertThat(admin.get("display_name")).isEqualTo("Owner Name");
        assertThat(passwordEncoder.matches("secret123", (String) admin.get("password_hash"))).isTrue();

        assertThat(authUserRepository.findByEmail(email.toUpperCase(Locale.ROOT))).isPresent();

        Map<String, Object> store = jdbcTemplate.queryForMap(
                "SELECT code, gstin, phone, address_id, created_by FROM stores WHERE id = ?",
                response.storeId());
        assertThat(store.get("code")).isEqualTo("MAIN");
        assertThat(store.get("gstin")).isNull();
        assertThat(store.get("phone")).isNull();
        assertThat(store.get("address_id")).isNull();
        assertThat(store.get("created_by")).isEqualTo(platformActorId);

        Integer adminRoleCount = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM user_roles ur JOIN roles r ON r.id = ur.role_id " +
                        "WHERE ur.user_id = ? AND r.name = 'Organization Admin'",
                Integer.class, response.adminUserId());
        assertThat(adminRoleCount).isEqualTo(1);
    }

    @Test
    void activationAddsTheBusinessProfileAndCompletesOnboarding() {
        String suffix = suffix();
        String email = "activate-" + suffix.toLowerCase(Locale.ROOT) + "@example.com";
        String gstin = "27AAAAA0000A1Z5";

        OnboardingDto.RegisterResponse registration = publicRegistrationService.register(
                new OnboardingDto.RegisterRequest(
                        "Activation Retail " + suffix,
                        "Owner Name",
                        email,
                        "secret123"));

        CurrentUserContext.Snapshot previous = CurrentUserContext.snapshot();
        try {
            CurrentUserContext.set(
                    registration.adminUserId(),
                    registration.organizationId(),
                    List.of(RoleProvisioningContract.ORGANIZATION_ADMIN_ROLE),
                    registration.storeId());

            OnboardingDto.CompleteProfileResponse activation = activationService.completeProfile(
                    new OnboardingDto.CompleteProfileRequest(
                            "Activation Retail " + suffix + " Pvt Ltd",
                            "9876543210",
                            gstin.toLowerCase(Locale.ROOT),
                            "1 Main Street",
                            "Pune",
                            "Maharashtra",
                            "India",
                            "411001"));

            assertThat(activation.organizationId()).isEqualTo(registration.organizationId());
            assertThat(activation.legalName()).contains("Activation Retail");
            assertThat(activation.addressId()).isNotNull();
            assertThat(activation.gstRegistrationId()).isNotNull();
            assertThat(activation.onboardingCompletedAt()).isNotNull();
        } finally {
            CurrentUserContext.restore(previous);
        }

        Map<String, Object> organization = jdbcTemplate.queryForMap(
                "SELECT legal_name, onboarding_completed_at FROM organizations WHERE id = ?",
                registration.organizationId());
        assertThat((String) organization.get("legal_name")).contains("Activation Retail");
        assertThat(organization.get("onboarding_completed_at")).isNotNull();

        Map<String, Object> store = jdbcTemplate.queryForMap(
                "SELECT gstin, phone, email, address_id FROM stores WHERE id = ?",
                registration.storeId());
        assertThat(store.get("gstin")).isEqualTo(gstin);
        assertThat(store.get("phone")).isEqualTo("9876543210");
        assertThat(store.get("address_id")).isNotNull();

        Map<String, Object> address = jdbcTemplate.queryForMap(
                "SELECT organization_id, street, city, state, postal_code, created_by FROM addresses WHERE id = (SELECT address_id FROM stores WHERE id = ?)",
                registration.storeId());
        assertThat(address.get("organization_id")).isEqualTo(registration.organizationId());
        assertThat(address.get("street")).isEqualTo("1 Main Street");
        assertThat(address.get("city")).isEqualTo("Pune");
        assertThat(address.get("state")).isEqualTo("Maharashtra");
        assertThat(address.get("postal_code")).isEqualTo("411001");
        assertThat(address.get("created_by")).isEqualTo(registration.adminUserId());

        Map<String, Object> gst = jdbcTemplate.queryForMap(
                "SELECT store_id, gstin, state_code, legal_name, created_by FROM gst_registrations " +
                        "WHERE organization_id = ?",
                registration.organizationId());
        assertThat(gst.get("store_id")).isEqualTo(registration.storeId());
        assertThat(gst.get("gstin")).isEqualTo(gstin);
        assertThat(gst.get("state_code")).isEqualTo("27");
        assertThat((String) gst.get("legal_name")).contains("Activation Retail");
        assertThat(gst.get("created_by")).isEqualTo(registration.adminUserId());
    }

    private String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase(Locale.ROOT);
    }
}
