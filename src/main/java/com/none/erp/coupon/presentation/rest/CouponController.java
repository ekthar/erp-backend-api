package com.none.erp.coupon.presentation.rest;

import com.none.erp.coupon.application.dto.CouponDto;
import com.none.erp.coupon.application.service.CouponService;
import com.none.erp.shared.application.dto.PageResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/coupons")
@Tag(name = "Coupons", description = "Coupon creation, validation, and redemption tracking")
public class CouponController {

    private final CouponService service;

    public CouponController(CouponService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('coupons:create')")
    public ResponseEntity<CouponDto.CouponResponse> create(
            @Valid @RequestBody CouponDto.CreateCouponRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('coupons:access')")
    public ResponseEntity<PageResponse<CouponDto.CouponResponse>> list(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(service.list(status, page, size));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('coupons:read')")
    public ResponseEntity<CouponDto.CouponResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(service.get(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('coupons:update')")
    public ResponseEntity<CouponDto.CouponResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody CouponDto.UpdateCouponRequest request) {
        return ResponseEntity.ok(service.update(id, request));
    }

    @PostMapping("/validate")
    @PreAuthorize("hasAuthority('coupons:validate')")
    public ResponseEntity<CouponDto.ValidationResponse> validate(
            @Valid @RequestBody CouponDto.ValidateCouponRequest request) {
        return ResponseEntity.ok(service.validate(request));
    }

    @PostMapping("/{code}/redeem")
    @PreAuthorize("hasAuthority('coupons:redeem')")
    public ResponseEntity<CouponDto.RedemptionResponse> redeem(
            @PathVariable String code,
            @Valid @RequestBody CouponDto.RedeemCouponRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.redeem(code, request));
    }
}
