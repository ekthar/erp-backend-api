package com.jvjhs.erp.register.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

public class RegisterDto {

    public record CreateRegisterRequest(
            @NotBlank Long storeId,
            @NotBlank @Size(max = 30) @Pattern(regexp = "^[A-Z0-9_-]+$", message = "Code must be uppercase alphanumeric") String code,
            @NotBlank @Size(max = 80) String name,
            Long warehouseId,
            Long cashAccountId,
            Long defaultPriceListId,
            @Size(max = 100) String deviceId
    ) {}

    public record UpdateRegisterRequest(
            @NotBlank @Size(max = 80) String name,
            Long warehouseId,
            Long cashAccountId,
            Long defaultPriceListId,
            @Size(max = 100) String deviceId,
            Boolean isActive
    ) {}

    public record RegisterResponse(
            Long id,
            Long storeId,
            String code,
            String name,
            Long warehouseId,
            Long cashAccountId,
            Long defaultPriceListId,
            String deviceId,
            Boolean isActive,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt
    ) {}
}