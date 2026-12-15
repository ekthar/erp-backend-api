package com.none.erp.onboarding.application.service;

import com.none.erp.address.application.dto.AddressDto;
import com.none.erp.address.application.service.AddressService;
import com.none.erp.onboarding.application.dto.OnboardingDto;
import com.none.erp.organization.contract.OrganizationContract;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.store.contract.StoreProvisioningContract;
import com.none.erp.tax.application.dto.TaxDto;
import com.none.erp.tax.application.service.TaxConfigurationService;
import com.none.erp.tax.domain.model.GstStateCodes;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Authenticated business-profile activation: the second half of progressive onboarding.
 * A newly registered tenant already has a workspace, chart of accounts, roles, store,
 * and admin. This service adds the details needed to issue tax documents and moves the
 * organization out of onboarding.
 *
 * <p>All writes run under the authenticated Organization Admin's context, so audit
 * columns reference the customer rather than the platform actor. Existing address/GST/
 * store-profile behavior is reused instead of duplicated.
 */
@Service
public class BusinessProfileActivationService {

    private static final Pattern GSTIN_PATTERN =
            Pattern.compile("^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][0-9A-Z]Z[0-9A-Z]$");
    private static final String DEFAULT_COUNTRY = "India";

    private final OrganizationContract organizationContract;
    private final StoreProvisioningContract storeProvisioningContract;
    private final AddressService addressService;
    private final TaxConfigurationService taxConfigurationService;

    public BusinessProfileActivationService(OrganizationContract organizationContract,
                                            StoreProvisioningContract storeProvisioningContract,
                                            AddressService addressService,
                                            TaxConfigurationService taxConfigurationService) {
        this.organizationContract = organizationContract;
        this.storeProvisioningContract = storeProvisioningContract;
        this.addressService = addressService;
        this.taxConfigurationService = taxConfigurationService;
    }

    @Transactional
    public OnboardingDto.CompleteProfileResponse completeProfile(
            OnboardingDto.CompleteProfileRequest request) {
        Long organizationId = CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Business profile activation requires an organization account."));

        OrganizationContract.Profile organization = organizationContract.findProfile(organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Organization not found"));

        String legalName = resolveLegalName(request.legalName(), organization);
        String phoneNumber = trimToNull(request.phoneNumber());
        String gstin = normalizeUpper(request.gstin());
        String gstStateCode = validateGstin(gstin);
        AddressInput address = validateAddress(request);

        Long storeId = storeProvisioningContract.findFirstStoreId(organizationId)
                .orElseThrow(() -> new IllegalStateException(
                        "The workspace has no store to attach the business profile to."));

        Long addressId = null;
        if (address != null) {
            AddressDto.AddressResponse createdAddress = addressService.createAddress(
                    organizationId,
                    new AddressDto.CreateAddressRequest(
                            address.street(), address.city(), address.state(),
                            address.country(), address.postalCode(), true));
            addressId = createdAddress.id();
        }

        if (gstin != null || phoneNumber != null || addressId != null) {
            storeProvisioningContract.updateStoreProfile(
                    organizationId, storeId,
                    new StoreProvisioningContract.StoreProfile(
                            gstin, phoneNumber, null, addressId));
        }

        Long gstRegistrationId = null;
        if (gstin != null) {
            gstRegistrationId = upsertRegistration(storeId, gstin, gstStateCode, legalName);
        }

        OffsetDateTime completedAt = organizationContract.completeProfile(organizationId, legalName);

        return new OnboardingDto.CompleteProfileResponse(
                organization.id(),
                organization.code(),
                organization.name(),
                legalName,
                storeId,
                addressId,
                gstRegistrationId,
                completedAt);
    }

    /**
     * Activation can be retried safely (network retry, reload, etc.). Reuse an existing
     * registration for the same GSTIN on this store instead of creating duplicates.
     */
    private Long upsertRegistration(Long storeId, String gstin, String stateCode, String legalName) {
        return taxConfigurationService.registrations().stream()
                .filter(registration -> registration.storeId().equals(storeId))
                .filter(registration -> gstin.equalsIgnoreCase(registration.gstin()))
                .findFirst()
                .map(TaxDto.RegistrationResponse::id)
                .orElseGet(() -> taxConfigurationService.createRegistration(
                        new TaxDto.RegistrationRequest(storeId, gstin, stateCode, legalName)).id());
    }

    private String resolveLegalName(String requested, OrganizationContract.Profile organization) {
        String legalName = trimToNull(requested);
        if (legalName != null) {
            return legalName;
        }
        if (organization.legalName() != null && !organization.legalName().isBlank()) {
            return organization.legalName().trim();
        }
        return organization.name();
    }

    private String validateGstin(String gstin) {
        if (gstin == null) {
            return null;
        }
        if (!GSTIN_PATTERN.matcher(gstin).matches()) {
            throw new IllegalArgumentException(
                    "GSTIN must be 15 characters in the standard Indian format (for example 27AAAAA0000A1Z5).");
        }
        return GstStateCodes.canonical(gstin.substring(0, 2));
    }

    private AddressInput validateAddress(OnboardingDto.CompleteProfileRequest request) {
        String street = trimToNull(request.street());
        String city = trimToNull(request.city());
        String state = trimToNull(request.state());
        String postalCode = trimToNull(request.postalCode());
        int supplied = (street != null ? 1 : 0) + (city != null ? 1 : 0)
                + (state != null ? 1 : 0) + (postalCode != null ? 1 : 0);
        if (supplied == 0) {
            return null;
        }
        if (supplied < 4) {
            throw new IllegalArgumentException(
                    "Provide street, city, state, and postal code together when adding a business address.");
        }
        String country = trimToNull(request.country());
        return new AddressInput(street, city, state,
                country != null ? country : DEFAULT_COUNTRY, postalCode);
    }

    private String normalizeUpper(String value) {
        String trimmed = trimToNull(value);
        return trimmed == null ? null : trimmed.toUpperCase(Locale.ROOT);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private record AddressInput(String street, String city, String state,
                                String country, String postalCode) {
    }
}
