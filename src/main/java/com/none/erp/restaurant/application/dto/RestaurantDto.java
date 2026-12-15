package com.none.erp.restaurant.application.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public final class RestaurantDto {

    private RestaurantDto() { }

    public record CreateRestaurantTableRequest(@NotBlank @Size(max = 40) String tableCode,
                                               Long storeId, @Positive int capacity) { }

    public record RestaurantTableResponse(Long id, Long organizationId, String tableCode,
                                          Long storeId, int capacity, String status) { }

    public record CreateRestaurantOrderRequest(Long tableId, @NotNull @DecimalMin("0.00") BigDecimal total) { }

    public record RestaurantOrderResponse(Long id, Long organizationId, Long tableId, String orderNo,
                                          String status, BigDecimal total) { }

    public record StatusRequest(@NotBlank String status) { }
}
