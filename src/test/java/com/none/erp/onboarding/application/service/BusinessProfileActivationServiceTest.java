package com.none.erp.onboarding.application.service;

import com.none.erp.address.application.dto.AddressDto;
import com.none.erp.address.application.service.AddressService;
import com.none.erp.onboarding.application.dto.OnboardingDto;
import com.none.erp.organization.contract.OrganizationContract;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.store.contract.StoreProvisioningContract;
import com.none.erp.tax.application.dto.TaxDto;
import com.none.erp.tax.application.service.TaxConfigurationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class BusinessProfileActivationServiceTest {

    private static final Long ORG_ID = 10L;
    private static final Long STORE_ID = 20L;
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-01-01T00:00:00Z");

    private final OrganizationContract organizationContract = mock(OrganizationContract.class);
    private final StoreProvisioningContract storeProvisioningContract = mock(StoreProvisioningContract.class);
    private final AddressService addressService = mock(AddressService.class);
    private final TaxConfigurationService taxConfigurationService = mock(TaxConfigurationService.class);

    private final BusinessProfileActivationService service = new BusinessProfileActivationService(
            organizationContract, storeProvisioningContract, addressService, taxConfigurationService);

    @BeforeEach
    void setUp() {
        CurrentUserContext.set(30L, ORG_ID, List.of("Organization Admin"), STORE_ID);
        when(organizationContract.findProfile(ORG_ID)).thenReturn(Optional.of(
                new OrganizationContract.Profile(
                        ORG_ID, "ACME-ABC234", "Acme Retail", null,
                        "INR", "Asia/Kolkata", null)));
        when(storeProvisioningContract.findFirstStoreId(ORG_ID)).thenReturn(Optional.of(STORE_ID));
    }

    @AfterEach
    void clearContext() {
        CurrentUserContext.clear();
    }

    @Test
    void completesTheProfileWithAddressGstAndStoreDetails() {
        when(addressService.createAddress(eq(ORG_ID), any())).thenReturn(new AddressDto.AddressResponse(
                40L, ORG_ID, null, 30L, null, "1 Main Street", "Pune",
                "Maharashtra", "India", "411001", true, NOW, NOW));
        when(taxConfigurationService.registrations()).thenReturn(List.of());
        when(taxConfigurationService.createRegistration(any())).thenReturn(
                new TaxDto.RegistrationResponse(
                        50L, STORE_ID, "27AAAAA0000A1Z5", "27", "Acme Pvt Ltd", true, 0L));
        when(organizationContract.completeProfile(ORG_ID, "Acme Pvt Ltd")).thenReturn(NOW);

        OnboardingDto.CompleteProfileResponse response = service.completeProfile(fullRequest());

        ArgumentCaptor<StoreProvisioningContract.StoreProfile> profile =
                ArgumentCaptor.forClass(StoreProvisioningContract.StoreProfile.class);
        verify(storeProvisioningContract).updateStoreProfile(eq(ORG_ID), eq(STORE_ID), profile.capture());
        assertThat(profile.getValue().gstin()).isEqualTo("27AAAAA0000A1Z5");
        assertThat(profile.getValue().phone()).isEqualTo("9876543210");
        assertThat(profile.getValue().addressId()).isEqualTo(40L);

        ArgumentCaptor<TaxDto.RegistrationRequest> gstRequest =
                ArgumentCaptor.forClass(TaxDto.RegistrationRequest.class);
        verify(taxConfigurationService).createRegistration(gstRequest.capture());
        assertThat(gstRequest.getValue().storeId()).isEqualTo(STORE_ID);
        assertThat(gstRequest.getValue().stateCode()).isEqualTo("27");
        assertThat(gstRequest.getValue().legalName()).isEqualTo("Acme Pvt Ltd");

        assertThat(response.organizationId()).isEqualTo(ORG_ID);
        assertThat(response.legalName()).isEqualTo("Acme Pvt Ltd");
        assertThat(response.addressId()).isEqualTo(40L);
        assertThat(response.gstRegistrationId()).isEqualTo(50L);
        assertThat(response.onboardingCompletedAt()).isEqualTo(NOW);
    }

    @Test
    void defaultsLegalNameToTheCompanyNameWhenNotSupplied() {
        when(organizationContract.completeProfile(ORG_ID, "Acme Retail")).thenReturn(NOW);

        OnboardingDto.CompleteProfileResponse response = service.completeProfile(
                new OnboardingDto.CompleteProfileRequest(null, null, null, null, null, null, null, null));

        assertThat(response.legalName()).isEqualTo("Acme Retail");
        verifyNoInteractions(addressService, taxConfigurationService);
        verify(storeProvisioningContract, never()).updateStoreProfile(any(), any(), any());
    }

    @Test
    void reusesAnExistingGstRegistrationForTheSameStore() {
        when(taxConfigurationService.registrations()).thenReturn(List.of(
                new TaxDto.RegistrationResponse(
                        88L, STORE_ID, "27AAAAA0000A1Z5", "27", "Acme Retail", true, 0L)));
        when(organizationContract.completeProfile(ORG_ID, "Acme Retail")).thenReturn(NOW);

        OnboardingDto.CompleteProfileResponse response = service.completeProfile(
                new OnboardingDto.CompleteProfileRequest(
                        null, null, "27aaaaa0000a1z5", null, null, null, null, null));

        assertThat(response.gstRegistrationId()).isEqualTo(88L);
        verify(taxConfigurationService, never()).createRegistration(any());
    }

    @Test
    void rejectsAPartialAddress() {
        assertThatThrownBy(() -> service.completeProfile(
                new OnboardingDto.CompleteProfileRequest(
                        null, null, null, "1 Main Street", null, "Maharashtra", "India", "411001")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Provide street, city, state, and postal code together");

        verifyNoInteractions(addressService, taxConfigurationService);
    }

    @Test
    void rejectsAnInvalidGstin() {
        assertThatThrownBy(() -> service.completeProfile(
                new OnboardingDto.CompleteProfileRequest(
                        null, null, "not-a-gstin", null, null, null, null, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("GSTIN must be 15 characters");

        verifyNoInteractions(addressService, taxConfigurationService);
    }

    @Test
    void requiresAnAuthenticatedOrganizationContext() {
        CurrentUserContext.clear();

        assertThatThrownBy(() -> service.completeProfile(fullRequest()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("organization account");
    }

    private OnboardingDto.CompleteProfileRequest fullRequest() {
        return new OnboardingDto.CompleteProfileRequest(
                "Acme Pvt Ltd", "9876543210", "27aaaaa0000a1z5",
                "1 Main Street", "Pune", "Maharashtra", "India", "411001");
    }
}
