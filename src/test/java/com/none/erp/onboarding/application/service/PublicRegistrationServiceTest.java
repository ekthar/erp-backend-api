package com.none.erp.onboarding.application.service;

import com.none.erp.onboarding.application.dto.OnboardingDto;
import com.none.erp.organization.contract.OrganizationContract;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.user.contract.UserProvisioningContract;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class PublicRegistrationServiceTest {

    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-01-01T00:00:00Z");

    private final OrganizationContract organizationContract = mock(OrganizationContract.class);
    private final OnboardingProvisioningService provisioningService = mock(OnboardingProvisioningService.class);
    private final UserProvisioningContract userProvisioningContract = mock(UserProvisioningContract.class);

    private final PublicRegistrationService service = new PublicRegistrationService(
            organizationContract, provisioningService, userProvisioningContract);

    @AfterEach
    void clearContext() {
        CurrentUserContext.clear();
    }

    @Test
    void registersAUsableWorkspaceFromTheMinimalSignupPayload() {
        stubSuccessfulProvisioning();

        OnboardingDto.RegisterResponse response = service.register(minimalRequest());

        ArgumentCaptor<OrganizationContract.CreateCommand> createCommand =
                ArgumentCaptor.forClass(OrganizationContract.CreateCommand.class);
        verify(organizationContract).create(createCommand.capture());
        assertThat(createCommand.getValue().code()).matches("^ACME-RETAIL-[A-Z2-9]{6}$");
        assertThat(createCommand.getValue().name()).isEqualTo("Acme Retail");
        assertThat(createCommand.getValue().legalName()).isNull();
        assertThat(createCommand.getValue().baseCurrency()).isNull();
        assertThat(createCommand.getValue().timezone()).isNull();

        verify(provisioningService).provisionWithAdminProfile(
                eq(10L), eq("ACME-RETAIL-ABC234"), eq("Acme Retail"),
                eq("INR"), isNull(), eq("owner@example.com"), eq("Owner Name"),
                eq("secret123"), isNull(), isNull());

        assertThat(response.organizationId()).isEqualTo(10L);
        assertThat(response.organizationCode()).isEqualTo("ACME-RETAIL-ABC234");
        assertThat(response.adminUserId()).isEqualTo(30L);
        assertThat(response.adminUsername()).isEqualTo("acme-retail-abc234-admin");
        assertThat(response.email()).isEqualTo("owner@example.com");
        assertThat(response.storeId()).isEqualTo(20L);
        assertThat(response.storeCode()).isEqualTo("MAIN");
    }

    @Test
    void normalizesTheAdminEmailBeforeCheckingForDuplicates() {
        stubSuccessfulProvisioning();

        OnboardingDto.RegisterResponse response = service.register(
                new OnboardingDto.RegisterRequest(
                        "Acme Retail", "Owner Name", " Owner@Example.com ", "secret123"));

        verify(userProvisioningContract).existsByEmail("owner@example.com");
        assertThat(response.email()).isEqualTo("owner@example.com");
    }

    @Test
    void rejectsDuplicateEmailBeforeCreatingTheTenant() {
        when(userProvisioningContract.existsByEmail("owner@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service.register(minimalRequest()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("email already exists");

        verifyNoInteractions(organizationContract, provisioningService);
    }

    @Test
    void retriesGeneratedCodeWhenTheFirstCandidateExists() {
        stubSuccessfulProvisioning();
        when(organizationContract.existsByCode(anyString())).thenReturn(true, false);

        service.register(minimalRequest());

        verify(organizationContract, times(2)).existsByCode(anyString());
        verify(organizationContract).create(any());
    }

    @Test
    void restoresTheCallersSecurityContextAfterProvisioning() {
        stubSuccessfulProvisioning();
        CurrentUserContext.set(99L, 88L, List.of("SUPERADMIN"), 77L);

        service.register(minimalRequest());

        assertThat(CurrentUserContext.getCurrentUserId()).contains(99L);
        assertThat(CurrentUserContext.getCurrentOrganizationId()).contains(88L);
        assertThat(CurrentUserContext.isSuperAdmin()).isTrue();
        assertThat(CurrentUserContext.getCurrentActiveStoreId()).contains(77L);
    }

    private void stubSuccessfulProvisioning() {
        when(userProvisioningContract.existsByEmail("owner@example.com")).thenReturn(false);
        when(userProvisioningContract.findPlatformActorId()).thenReturn(Optional.of(1L));
        when(organizationContract.existsByCode(anyString())).thenReturn(false);
        when(organizationContract.create(any())).thenReturn(new OrganizationContract.Created(
                10L, "ACME-RETAIL-ABC234", "Acme Retail", null,
                "INR", "Asia/Kolkata", true, NOW, NOW, null));
        when(provisioningService.provisionWithAdminProfile(
                eq(10L), eq("ACME-RETAIL-ABC234"), eq("Acme Retail"), eq("INR"),
                isNull(), eq("owner@example.com"), eq("Owner Name"), eq("secret123"),
                isNull(), isNull()))
                .thenReturn(new OnboardingProvisioningService.OnboardingResult(
                        26, List.of("Organization Admin"), 20L, "MAIN", 30L,
                        "acme-retail-abc234-admin", null));
    }

    private OnboardingDto.RegisterRequest minimalRequest() {
        return new OnboardingDto.RegisterRequest(
                "Acme Retail", "Owner Name", "Owner@Example.com", "secret123");
    }
}
