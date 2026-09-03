package com.none.erp.pricing.domain.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public final class PromotionModels {

    private PromotionModels() {
    }

    public record Promotion(
            Long id,
            Long organizationId,
            Long storeId,
            String code,
            String name,
            String promotionType,
            Integer priority,
            OffsetDateTime validFrom,
            OffsetDateTime validTo,
            boolean exclusive,
            boolean active,
            String stackingMode,
            Long usageLimit,
            Long redemptionCount,
            Long version,
            List<Rule> rules,
            List<Reward> rewards) {
    }

    public record Rule(
            Long id,
            Long promotionId,
            String ruleType,
            Long productId,
            Long categoryId,
            Long brandId,
            BigDecimal minQty,
            BigDecimal minAmount,
            String ruleJson) {
    }

    public record Reward(
            Long id,
            Long promotionId,
            String rewardType,
            Long productId,
            BigDecimal discountPercent,
            BigDecimal discountAmount,
            BigDecimal freeQty,
            String rewardJson) {
    }
}
