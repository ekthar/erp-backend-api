package com.none.erp.supplier.application.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public final class SupplierDto {

    private SupplierDto() {
    }

    public record CreateSupplierRequest(
            @NotBlank @Size(max = 40) String code,
            @NotBlank @Size(max = 200) String legalName,
            @NotBlank @Size(max = 200) String displayName,
            @Size(max = 30) String taxNumber,
            @Size(max = 30) String phone,
            @Email @Size(max = 150) String email,
            @Size(max = 40) String supplierCode,
            @DecimalMin("0") Integer paymentTermsDays,
            @NotNull @DecimalMin("0.00") BigDecimal creditLimit,
            @Size(max = 8) String supplierType,
            Boolean billWiseEnabled,
            @Size(max = 40) String routeCode) {
    }

    public record UpdateSupplierRequest(
            @NotBlank @Size(max = 200) String legalName,
            @NotBlank @Size(max = 200) String displayName,
            @Size(max = 30) String taxNumber,
            @Size(max = 30) String phone,
            @Email @Size(max = 150) String email,
            @Size(max = 40) String supplierCode,
            @DecimalMin("0") Integer paymentTermsDays,
            @NotNull @DecimalMin("0.00") BigDecimal creditLimit,
            @Size(max = 8) String supplierType,
            Boolean billWiseEnabled,
            @Size(max = 40) String routeCode,
            @NotNull Boolean active,
            @NotNull Long expectedVersion) {
    }

    public record StatusChangeRequest(
            @NotNull Long expectedVersion) {
    }

    public record SupplierResponse(
            Long id,
            Long organizationId,
            String code,
            String legalName,
            String displayName,
            String taxNumber,
            String phone,
            String email,
            String supplierCode,
            Integer paymentTermsDays,
            BigDecimal creditLimit,
            String supplierType,
            Boolean billWiseEnabled,
            String routeCode,
            Boolean active,
            Long version,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt) {
    }
}
