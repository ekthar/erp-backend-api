package com.none.erp.optional.application.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

public final class OptionalErpDto {
    private OptionalErpDto() { }

    public record CreateServiceJobRequest(Long customerId, @NotBlank @Size(max = 500) String description) { }
    public record ServiceJobResponse(Long id, Long organizationId, String jobNo, Long customerId,
                                     String status, String description, OffsetDateTime openedAt, OffsetDateTime closedAt) { }
    public record StatusRequest(@NotBlank String status) { }

    public record CreateRestaurantTableRequest(@NotBlank @Size(max = 40) String tableCode,
                                               Long storeId, @Positive int capacity) { }
    public record RestaurantTableResponse(Long id, Long organizationId, String tableCode,
                                         Long storeId, int capacity, String status) { }
    public record CreateRestaurantOrderRequest(Long tableId, @NotNull @DecimalMin("0.00") BigDecimal total) { }
    public record RestaurantOrderResponse(Long id, Long organizationId, Long tableId, String orderNo,
                                          String status, BigDecimal total) { }

    public record AttendanceRequest(@NotNull Long employeeId, @NotNull LocalDate attendanceDate,
                                    @NotBlank String status, OffsetDateTime checkIn,
                                    OffsetDateTime checkOut, @Size(max = 300) String notes) { }
    public record AttendanceResponse(Long id, Long organizationId, Long employeeId, LocalDate attendanceDate,
                                    String status, OffsetDateTime checkIn, OffsetDateTime checkOut, String notes) { }

    public record SalaryRunRequest(@NotNull LocalDate periodStart, @NotNull LocalDate periodEnd,
                                   @NotNull @DecimalMin("0.00") BigDecimal totalAmount) { }
    public record SalaryRunResponse(Long id, Long organizationId, LocalDate periodStart,
                                    LocalDate periodEnd, String status, BigDecimal totalAmount) { }
}
