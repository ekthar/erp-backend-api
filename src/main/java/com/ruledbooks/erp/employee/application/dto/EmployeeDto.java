package com.ruledbooks.erp.employee.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

public class EmployeeDto {

    public record CreateEmployeeRequest(
            @NotBlank @Size(max = 40) @Pattern(regexp = "^[A-Z0-9_-]+$", message = "Employee code must be uppercase alphanumeric") String employeeCode,
            @NotBlank @Size(max = 150) String name,
            @Size(max = 30) String phone,
            @Size(max = 100) String designation
    ) {}

    public record UpdateEmployeeRequest(
            @NotBlank @Size(max = 150) String name,
            @Size(max = 30) String phone,
            @Size(max = 100) String designation,
            Boolean isActive
    ) {}

    public record EmployeeResponse(
            Long id,
            Long organizationId,
            String employeeCode,
            String name,
            String phone,
            String designation,
            Boolean isActive,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt
    ) {}
}