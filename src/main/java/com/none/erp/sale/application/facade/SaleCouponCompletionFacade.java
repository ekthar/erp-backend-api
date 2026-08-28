package com.none.erp.sale.application.facade;

import com.none.erp.coupon.application.dto.CouponDto;
import com.none.erp.coupon.application.service.CouponService;
import com.none.erp.sale.application.service.SaleService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SaleCouponCompletionFacade {
    private final SaleService saleService;
    private final CouponService couponService;

    public SaleCouponCompletionFacade(SaleService saleService, CouponService couponService) {
        this.saleService = saleService;
        this.couponService = couponService;
    }

    @Transactional
    public SaleCouponCompletionDto.Response complete(Long saleId, SaleCouponCompletionDto.Request request) {
        var completion = saleService.complete(saleId, request.completion());
        var redemption = couponService.redeem(request.couponCode(),
                new CouponDto.RedeemCouponRequest(saleId, request.couponAmount()));
        return new SaleCouponCompletionDto.Response(completion, redemption);
    }
}
