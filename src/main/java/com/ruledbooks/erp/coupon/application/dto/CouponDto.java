package com.ruledbooks.erp.coupon.application.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public final class CouponDto {
    private CouponDto() {}

    public record CreateCouponRequest(
            @NotBlank @Size(max = 80) String code,
            Long promotionId,
            @NotNull OffsetDateTime validFrom,
            @NotNull OffsetDateTime validTo
    ) {}

    public record UpdateCouponRequest(
            @NotNull OffsetDateTime validFrom,
            @NotNull OffsetDateTime validTo,
            @NotBlank @Size(max = 20) String status,
            @NotNull Long expectedVersion
    ) {}

    public record ValidateCouponRequest(@NotBlank @Size(max = 80) String code) {}

    public record RedeemCouponRequest(
            @NotNull Long saleId,
            @NotNull @DecimalMin("0.00") BigDecimal amount
    ) {}

    public record CouponResponse(Long id, Long organizationId, String code, Long promotionId,
                                 OffsetDateTime validFrom, OffsetDateTime validTo, String status,
                                 Long version, OffsetDateTime createdAt, OffsetDateTime updatedAt) {}

    public record ValidationResponse(boolean valid, String message, CouponResponse coupon) {}

    public record RedemptionResponse(Long id, Long couponId, Long saleId, BigDecimal amount,
                                     OffsetDateTime redeemedAt) {}
}
