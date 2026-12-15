package com.none.erp.customer.application.dto;

import com.none.erp.shared.infrastructure.validation.Exists;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public final class CustomerDto {
    private CustomerDto() {}

    public record CreateCustomerRequest(
            @NotBlank @Size(max = 40) String code,
            @NotBlank @Size(max = 200) String legalName,
            @NotBlank @Size(max = 200) String displayName,
            @Size(max = 30) String taxNumber,
            @Size(max = 30) String phone,
            @Email @Size(max = 150) String email,
            @Exists(table = "customer_groups") Long customerGroupId,
            @NotNull @DecimalMin("0.00") BigDecimal creditLimit,
            @NotNull @DecimalMin("0") Integer creditDays,
            @Size(max = 8) String customerType,
            Boolean billWiseEnabled,
            @Size(max = 40) String routeCode,
            Boolean ecommerceFlag
    ) {}

    public record UpdateCustomerRequest(
            @NotBlank @Size(max = 200) String legalName,
            @NotBlank @Size(max = 200) String displayName,
            @Size(max = 30) String taxNumber,
            @Size(max = 30) String phone,
            @Email @Size(max = 150) String email,
            @Exists(table = "customer_groups") Long customerGroupId,
            @NotNull @DecimalMin("0.00") BigDecimal creditLimit,
            @NotNull @DecimalMin("0") Integer creditDays,
            @Size(max = 8) String customerType,
            Boolean billWiseEnabled,
            @Size(max = 40) String routeCode,
            Boolean ecommerceFlag,
            @NotNull Boolean active,
            @NotNull Long expectedVersion
    ) {}

    public record StatusChangeRequest(@NotNull Long expectedVersion) {}

    public record CreateGroupRequest(
            @NotBlank @Size(max = 100) String name,
            Long priceListId,
            @NotNull @DecimalMin("0.00") BigDecimal discountPercent
    ) {}

    public record UpdateGroupRequest(
            @NotBlank @Size(max = 100) String name,
            Long priceListId,
            @NotNull @DecimalMin("0.00") BigDecimal discountPercent,
            @NotNull Long expectedVersion
    ) {}

    public record CreateAddressRequest(
            @NotBlank @Size(max = 30) String addressType,
            @NotBlank @Size(max = 200) String line1,
            @Size(max = 200) String line2,
            @NotBlank @Size(max = 100) String city,
            @NotBlank @Size(max = 100) String state,
            @Size(max = 10) String stateCode,
            @NotBlank @Size(max = 20) String postalCode,
            @NotBlank @Size(min = 2, max = 2) String countryCode,
            @Size(max = 100) String country,
            @NotNull Boolean isDefault
    ) {}

    public record UpdateAddressRequest(
            @NotBlank @Size(max = 30) String addressType,
            @NotBlank @Size(max = 200) String line1,
            @Size(max = 200) String line2,
            @NotBlank @Size(max = 100) String city,
            @NotBlank @Size(max = 100) String state,
            @Size(max = 10) String stateCode,
            @NotBlank @Size(max = 20) String postalCode,
            @NotBlank @Size(min = 2, max = 2) String countryCode,
            @Size(max = 100) String country,
            @NotNull Boolean isDefault,
            @NotNull Long expectedVersion
    ) {}

    public record CustomerResponse(Long id, Long organizationId, String code, String legalName,
                                   String displayName, String taxNumber, String phone, String email,
                                   Long customerGroupId, BigDecimal creditLimit, Integer creditDays,
                                   String customerType, Boolean billWiseEnabled, String routeCode,
                                   Boolean ecommerceFlag,
                                   Boolean active, Long version, OffsetDateTime createdAt,
                                   OffsetDateTime updatedAt, List<AddressResponse> addresses) {}

    public record GroupResponse(Long id, Long organizationId, String name, Long priceListId,
                                BigDecimal discountPercent, Long version, OffsetDateTime createdAt,
                                OffsetDateTime updatedAt) {}

    public record AddressResponse(Long id, Long customerId, String addressType, String line1,
                                  String line2, String city, String state, String stateCode,
                                  String postalCode, String countryCode, String country,
                                  Boolean isDefault,
                                  Long version, OffsetDateTime createdAt, OffsetDateTime updatedAt) {}
}
