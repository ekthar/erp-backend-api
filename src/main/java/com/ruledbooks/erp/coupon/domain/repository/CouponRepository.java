package com.ruledbooks.erp.coupon.domain.repository;

import com.ruledbooks.erp.coupon.domain.model.Coupon;
import com.ruledbooks.erp.coupon.domain.model.CouponRedemption;

import java.util.List;
import java.util.Optional;

public interface CouponRepository {
    boolean codeExists(Long organizationId, String code);
    boolean promotionExists(Long organizationId, Long promotionId);
    Coupon create(Coupon coupon);
    Optional<Coupon> findById(Long organizationId, Long id);
    Optional<Coupon> findByCode(Long organizationId, String code);
    List<Coupon> findAll(Long organizationId, String status, int limit, int offset);
    long count(Long organizationId, String status);
    Optional<Coupon> update(Coupon coupon, Long expectedVersion);
    void lockRedemption(Long organizationId, Long couponId, Long saleId);
    Optional<CouponRedemption> findRedemption(Long organizationId, Long couponId, Long saleId);
    CouponRedemption createRedemption(Long organizationId, CouponRedemption redemption);
}
