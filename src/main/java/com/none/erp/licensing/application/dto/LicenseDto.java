package com.none.erp.licensing.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;
import java.util.Map;

public final class LicenseDto {
    private LicenseDto() {}

    public record IssueLicenseRequest(
            /** Target organization; superadmins may issue for another organization. */
            Long organizationId,
            @NotBlank @Size(max = 255) String hardwareFingerprint
    ) {}

    public record LicenseIssuedResponse(
            String licenseId,
            String licenseKey,
            String organizationCode,
            String planCode,
            OffsetDateTime issuedAt,
            OffsetDateTime expiresAt,
            int gracePeriodDays,
            Map<String, Long> features
    ) {}

    public record ValidateLicenseRequest(
            @NotBlank String licenseKey,
            @Size(max = 255) String hardwareFingerprint
    ) {}

    public record LicenseValidationResponse(
            boolean valid,
            String reason,
            String licenseId,
            Long organizationId,
            String organizationCode,
            String planCode,
            OffsetDateTime issuedAt,
            OffsetDateTime expiresAt,
            int gracePeriodDays,
            Map<String, Long> features
    ) {}

    public record PlanResponse(
            String planCode,
            String planName,
            int gracePeriodDays,
            OffsetDateTime expiresAt,
            Map<String, Long> features
    ) {}
}
