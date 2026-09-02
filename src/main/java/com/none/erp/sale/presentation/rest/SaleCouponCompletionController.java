package com.none.erp.sale.presentation.rest;

import com.none.erp.sale.application.facade.SaleCouponCompletionDto;
import com.none.erp.sale.application.facade.SaleCouponCompletionFacade;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/sales")
public class SaleCouponCompletionController {
    private final SaleCouponCompletionFacade facade;

    public SaleCouponCompletionController(SaleCouponCompletionFacade facade) { this.facade = facade; }

    @PostMapping("/{id}/complete-with-coupon")
    @PreAuthorize("hasAuthority('sales:complete') and hasAuthority('coupons:redeem')")
    public ResponseEntity<SaleCouponCompletionDto.Response> completeWithCoupon(
            @PathVariable Long id,
            @Valid @RequestBody SaleCouponCompletionDto.Request request) {
        return ResponseEntity.ok(facade.complete(id, request));
    }
}
