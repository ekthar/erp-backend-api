package com.none.erp.sale.application.facade;

import com.none.erp.sale.application.dto.SaleDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public final class SaleCouponCompletionDto {
    private SaleCouponCompletionDto() { }

    public record Request(@Valid @NotNull SaleDto.CompletionRequest completion,
                          @NotBlank @Size(max = 80) String couponCode,
                          @NotNull @DecimalMin("0.00") BigDecimal couponAmount) { }

    public record Response(SaleDto.CompletionResponse completion,
                           com.none.erp.coupon.application.dto.CouponDto.RedemptionResponse redemption) { }
}
