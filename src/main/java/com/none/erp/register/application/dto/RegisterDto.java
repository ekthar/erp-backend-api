package com.none.erp.register.application.dto;

import com.none.erp.shared.infrastructure.validation.Exists;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;
import com.none.erp.shared.infrastructure.validation.Exists;
public class RegisterDto {

    public record CreateRegisterRequest(
            @NotNull
            @Exists(table = "stores", message = "Store does not exist")
            Long storeId,

            @NotBlank @Size(max = 30) @Pattern(regexp = "^[A-Z0-9_-]+$", message = "Code must be uppercase alphanumeric") String code,
            @NotBlank @Size(max = 80) String name,

            @Exists(table = "warehouses", organizationScoped = false, message = "Warehouse does not exist")
            Long warehouseId,

            @Exists(table = "accounts", message = "Cash account does not exist")
            Long cashAccountId,

            @Exists(table = "price_lists", message = "Default price list does not exist")
            Long defaultPriceListId,

            @Size(max = 100) String deviceId
    ) {}

    public record UpdateRegisterRequest(
            @NotBlank @Size(max = 80) String name,

            @Exists(table = "warehouses", organizationScoped = false, message = "Warehouse does not exist")
            Long warehouseId,

            @Exists(table = "accounts", message = "Cash account does not exist")
            Long cashAccountId,

            @Exists(table = "price_lists", message = "Default price list does not exist")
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