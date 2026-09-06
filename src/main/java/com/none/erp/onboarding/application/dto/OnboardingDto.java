package com.none.erp.onboarding.application.dto;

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
            OffsetDateTime updatedAt
    ) {}

    /** Provisioned onboarding artifacts for a newly created organization. */
    public record OnboardingInfo(
            int accountsSeeded,
            List<String> rolesCreated,
            Long storeId,
            String storeCode,
            Long adminUserId,
            // Present ONLY when the caller did not supply a password — one-time display.
            String generatedPassword
    ) {}

    public record CreateOrganizationResponse(
            OrganizationResponse organization,
            OnboardingInfo onboarding
    ) {}
}
