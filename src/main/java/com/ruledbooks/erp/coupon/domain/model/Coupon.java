package com.ruledbooks.erp.coupon.domain.model;

import java.time.OffsetDateTime;

public record Coupon(Long id, Long organizationId, String code, Long promotionId,
                     OffsetDateTime validFrom, OffsetDateTime validTo, String status,
                     Long version, OffsetDateTime createdAt, OffsetDateTime updatedAt) {}
