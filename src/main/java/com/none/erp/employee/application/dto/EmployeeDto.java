package com.none.erp.employee.application.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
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

    public record AttendanceRequest(
            @NotNull Long employeeId,
            @NotNull LocalDate attendanceDate,
            @NotBlank String status,
            OffsetDateTime checkIn,
            OffsetDateTime checkOut,
            @Size(max = 300) String notes
    ) {}

    public record AttendanceResponse(
            Long id, Long organizationId, Long employeeId, LocalDate attendanceDate,
            String status, OffsetDateTime checkIn, OffsetDateTime checkOut, String notes
    ) {}

    public record SalaryRunRequest(
            @NotNull LocalDate periodStart,
            @NotNull LocalDate periodEnd,
            @NotNull @DecimalMin("0.00") BigDecimal totalAmount
    ) {}

    public record SalaryRunResponse(
            Long id, Long organizationId, LocalDate periodStart,
            LocalDate periodEnd, String status, BigDecimal totalAmount
    ) {}
}