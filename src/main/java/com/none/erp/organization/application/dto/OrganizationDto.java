package com.none.erp.organization.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

public class OrganizationDto {

    public record CreateOrganizationRequest(
            @NotBlank @Size(max = 30) @Pattern(regexp = "^[A-Z0-9_-]+$", message = "Code must be uppercase alphanumeric") String code,
            @NotBlank @Size(max = 150) String name,
            @Size(max = 200) String legalName,
            @Size(min = 3, max = 3) String baseCurrency,
            @Size(max = 50) String timezone
    ) {}

    public record UpdateOrganizationRequest(
            @NotBlank @Size(max = 150) String name,
            @Size(max = 200) String legalName,
            @Size(min = 3, max = 3) String baseCurrency,
            @Size(max = 50) String timezone,
            Boolean isActive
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
}
