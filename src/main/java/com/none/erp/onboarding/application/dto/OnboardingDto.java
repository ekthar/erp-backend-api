package com.none.erp.onboarding.application.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Request/response payloads for the onboarding creation endpoint. Lives in the
 * onboarding module (not organization) because first-run provisioning inputs and
 * outputs are onboarding concerns.
 */
public class OnboardingDto {

    public record CreateOrganizationRequest(
            @NotBlank @Size(max = 30) @Pattern(regexp = "^[A-Z0-9_-]+$", message = "Code must be uppercase alphanumeric") String code,
            @NotBlank @Size(max = 150) String name,
            @Size(max = 200) String legalName,
            @Size(min = 3, max = 3) String baseCurrency,
            @Size(max = 50) String timezone,
            // Optional onboarding inputs; when omitted, defaults are provisioned
            // (admin: "<org code lowercase>-admin" with a generated password, store: MAIN).
            @Size(max = 80) String adminUsername,
            @Size(max = 255) String adminEmail,
            @Size(min = 8, max = 100, message = "Password must be at least 8 characters") String adminPassword,
            @Size(max = 30) @Pattern(regexp = "^[A-Za-z0-9_-]*$", message = "Store code must be alphanumeric") String storeCode,
            @Size(max = 150) String storeName
    ) {}

    public record OrganizationResponse(
            Long id,
            String code,
            String name,
            String legalName,
            String baseCurrency,
            String timezone,
            Boolean isActive,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt,
            OffsetDateTime onboardingCompletedAt
    ) {}

    /** Provisioned onboarding artifacts for a newly created organization. */
    public record OnboardingInfo(
            int accountsSeeded,
            List<String> rolesCreated,
            Long storeId,
            String storeCode,
            Long adminUserId,
            String adminUsername,
            // Present ONLY when the caller did not supply a password — one-time display.
            String generatedPassword
    ) {}

    public record CreateOrganizationResponse(
            OrganizationResponse organization,
            OnboardingInfo onboarding
    ) {}

    /**
     * Progressive signup payload: just enough to create a usable workspace and the first
     * administrator. Legal name, phone, address, and GST details are deliberately NOT
     * collected here; they belong to the authenticated activation step so a new customer
     * can start in seconds and finish the business profile when ready.
     */
    public record RegisterRequest(
            @NotBlank @Size(max = 150) String companyName,
            @NotBlank @Size(max = 120) String adminFullName,
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Size(min = 8, max = 100, message = "Password must be at least 8 characters") String password
    ) {}

    /** Provisioned identifiers returned to the public registration client. */
    public record RegisterResponse(
            Long organizationId,
            String organizationCode,
            String organizationName,
            Long adminUserId,
            String adminUsername,
            String email,
            Long storeId,
            String storeCode
    ) {}

    /**
     * Authenticated post-signup activation payload. Address fields are optional but must
     * be supplied together. GSTIN is optional; when present it registers the first store
     * and derives the state code from its first two characters.
     */
    public record CompleteProfileRequest(
            @Size(max = 200) String legalName,
            @Size(max = 30) String phoneNumber,
            @Size(max = 15) String gstin,
            @Size(max = 255) String street,
            @Size(max = 100) String city,
            @Size(max = 100) String state,
            @Size(max = 100) String country,
            @Size(max = 20) String postalCode
    ) {}

    /** Activation result; the onboarding timestamp is what unlocks the normal workspace. */
    public record CompleteProfileResponse(
            Long organizationId,
            String organizationCode,
            String organizationName,
            String legalName,
            Long storeId,
            Long addressId,
            Long gstRegistrationId,
            OffsetDateTime onboardingCompletedAt
    ) {}
}
