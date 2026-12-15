package com.none.erp.store.application.dto;

import com.none.erp.shared.infrastructure.validation.Exists;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

public class StoreDto {

    public record CreateStoreRequest(
            @NotBlank @Size(max = 30) @Pattern(regexp = "^[A-Z0-9_-]+$", message = "Code must be uppercase alphanumeric") String code,
            @NotBlank @Size(max = 150) String name,
            @Size(max = 15) String gstin,
            @Size(max = 30) String phone,
            @Email @Size(max = 150) String email,
            Long addressId,
            /** Optional business unit (franchise/brand group) of the store; validated V567 table. */
            @Exists(table = "business_units", organizationScoped = true) Long businessUnitId
    ) {}

    /** Body of PUT /api/v1/stores/{id}/business-unit — null unassigns the store. */
    public record AssignBusinessUnitRequest(
            @Exists(table = "business_units", organizationScoped = true) Long businessUnitId
    ) {}

    public record UpdateStoreRequest(
            @NotBlank @Size(max = 150) String name,
            @Size(max = 15) String gstin,
            @Size(max = 30) String phone,
            @Email @Size(max = 150) String email,
            Long addressId,
            Boolean isActive
    ) {}

    public record StoreResponse(
            Long id,
            Long organizationId,
            String code,
            String name,
            String gstin,
            String phone,
            String email,
            Long addressId,
            Long businessUnitId,
//            AddressDto.AddressResponse address,
            Boolean isActive,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt
    ) {}
}