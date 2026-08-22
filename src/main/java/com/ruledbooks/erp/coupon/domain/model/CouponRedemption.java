package com.ruledbooks.erp.coupon.domain.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record CouponRedemption(Long id, Long couponId, Long saleId, BigDecimal amount,
                               OffsetDateTime redeemedAt) {}
