package com.none.erp.pricing.application.dto;

import com.none.erp.shared.infrastructure.validation.Exists;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public final class PromotionDto {

    private PromotionDto() {
    }

    public record CreatePromotionRequest(
            @NotBlank @Size(max = 50) String code,
            @NotBlank @Size(max = 150) String name,
            @NotBlank @Size(max = 40) String promotionType,
            @NotNull Integer priority,
            @NotNull OffsetDateTime validFrom,
            @NotNull OffsetDateTime validTo,
            boolean exclusive,
            @NotBlank @Size(max = 20) String stackingMode,
            Long usageLimit,
            @Exists(table = "stores") Long storeId,
            @Valid List<RuleRequest> rules,
            @Valid List<RewardRequest> rewards) {
    }

    public record UpdatePromotionRequest(
            @NotBlank @Size(max = 150) String name,
            @NotNull Integer priority,
            @NotNull OffsetDateTime validFrom,
            @NotNull OffsetDateTime validTo,
            boolean exclusive,
            @NotBlank @Size(max = 20) String stackingMode,
            Long usageLimit,
            boolean active,
            @NotNull Long expectedVersion,
            @Exists(table = "stores") Long storeId,
            @Valid List<RuleRequest> rules,
            @Valid List<RewardRequest> rewards) {
    }

    public record RuleRequest(
            @NotBlank @Size(max = 40) String ruleType,
            Long productId,
            Long categoryId,
            Long brandId,
            BigDecimal minQty,
            BigDecimal minAmount,
            String ruleJson) {

        public RuleRequest(
                String ruleType,
                Long productId,
                Long categoryId,
                BigDecimal minQty,
                BigDecimal minAmount,
                String ruleJson) {
            this(ruleType, productId, categoryId, null, minQty, minAmount, ruleJson);
        }
    }

    public record RewardRequest(
            @NotBlank @Size(max = 40) String rewardType,
            Long productId,
            BigDecimal discountPercent,
            @DecimalMin("0.00") BigDecimal discountAmount,
            BigDecimal freeQty,
            String rewardJson) {
    }

    public record PromotionResponse(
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
            List<RuleResponse> rules,
            List<RewardResponse> rewards) {
    }

    public record RuleResponse(
            Long id,
            String ruleType,
            Long productId,
            Long categoryId,
            Long brandId,
            BigDecimal minQty,
            BigDecimal minAmount,
            String ruleJson) {
    }

    public record RewardResponse(
            Long id,
            String rewardType,
            Long productId,
            BigDecimal discountPercent,
            BigDecimal discountAmount,
            BigDecimal freeQty,
            String rewardJson) {
    }
}
