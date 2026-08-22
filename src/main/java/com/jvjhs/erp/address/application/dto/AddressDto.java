package com.jvjhs.erp.address.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

public class AddressDto {

    public record CreateAddressRequest(
            @NotBlank @Size(max = 255) String street,
            @NotBlank @Size(max = 100) String city,
            @NotBlank @Size(max = 100) String state,
            @NotBlank @Size(max = 100) String country,
            @NotBlank @Size(max = 20) String postalCode,
            Boolean isDefault
    ) {}

    public record UpdateAddressRequest(
            @NotBlank @Size(max = 255) String street,
            @NotBlank @Size(max = 100) String city,
            @NotBlank @Size(max = 100) String state,
            @NotBlank @Size(max = 100) String country,
            @NotBlank @Size(max = 20) String postalCode,
            Boolean isDefault
    ) {}

    public record AddressResponse(
            Long id,
            Long organizationId,
            Long storeId,
            Long createdBy,
            Long updatedBy,
            String street,
            String city,
            String state,
            String country,
            String postalCode,
            Boolean isDefault,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt
    ) {}
}