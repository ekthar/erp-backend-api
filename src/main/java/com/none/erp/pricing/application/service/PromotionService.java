package com.none.erp.pricing.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.pricing.application.dto.PromotionDto;
import com.none.erp.pricing.domain.exception.PricingExceptions;
import com.none.erp.pricing.domain.model.PromotionModels.Promotion;
import com.none.erp.pricing.domain.model.PromotionModels.Reward;
import com.none.erp.pricing.domain.model.PromotionModels.Rule;
import com.none.erp.pricing.domain.repository.PromotionRepository;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import com.none.erp.shared.domain.type.ActionType;

@Service
public class PromotionService {

    private static final List<String> SUPPORTED_RULE_TYPES = List.of(
            "PRODUCT", "QUANTITY", "MIN_CART", "CATEGORY", "BRAND");
    private static final List<String> SUPPORTED_REWARD_TYPES = List.of(
            "PERCENTAGE", "FIXED", "FIXED_AMOUNT", "BOGO");
    private static final List<String> SUPPORTED_STACKING_MODES = List.of(
            "BEST_ONLY", "STACK", "CONFIGURABLE");

    private final PromotionRepository repository;
    private final AuditLogWriter auditLogWriter;
    private final ObjectMapper objectMapper;

    public PromotionService(PromotionRepository repository, AuditLogWriter auditLogWriter, ObjectMapper objectMapper) {
        this.repository = repository;
        this.auditLogWriter = auditLogWriter;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public PromotionDto.PromotionResponse create(PromotionDto.CreatePromotionRequest request) {
        Long organizationId = organizationId();
        validatePromotion(
                request.priority(),
                request.validFrom(),
                request.validTo(),
                request.stackingMode(),
                request.usageLimit(),
                request.rules(),
                request.rewards());

        String code = uppercase(request.code());
        if (repository.codeExists(organizationId, code, null)) {
            throw new PricingExceptions.Conflict("Promotion code already exists: " + code);
        }

        Promotion saved = repository.create(toModel(
                null,
                organizationId,
                request.storeId(),
                code,
                request.name(),
                request.promotionType(),
                request.priority(),
                request.validFrom(),
                request.validTo(),
                request.exclusive(),
                request.stackingMode(),
                request.usageLimit(),
                true,
                0L,
                request.rules(),
                request.rewards()));
        auditLogWriter.write(
                organizationId,
                currentUserId(),
                "PROMOTION",
                saved.id(),
                ActionType.CREATE.name(),
                null,
                audit(saved));
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public PromotionDto.PromotionResponse get(Long id) {
        return toResponse(load(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<PromotionDto.PromotionResponse> list(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Page must be >= 0 and size must be between 1 and 100");
        }
        Long organizationId = effectiveOrganizationId();
        return PageResponse.of(
                repository.findAll(organizationId, size, page * size).stream()
                        .map(this::toResponse)
                        .toList(),
                page,
                size,
                repository.count(organizationId));
    }

    @Transactional
    public PromotionDto.PromotionResponse update(
            Long id,
            PromotionDto.UpdatePromotionRequest request) {
        Long organizationId = organizationId();
        Promotion existing = load(id);
        validatePromotion(
                request.priority(),
                request.validFrom(),
                request.validTo(),
                request.stackingMode(),
                request.usageLimit(),
                request.rules(),
                request.rewards());

        Promotion changed = toModel(
                id,
                organizationId,
                request.storeId(),
                existing.code(),
                request.name(),
                existing.promotionType(),
                request.priority(),
                request.validFrom(),
                request.validTo(),
                request.exclusive(),
                request.stackingMode(),
                request.usageLimit(),
                request.active(),
                existing.version(),
                request.rules(),
                request.rewards());
        Promotion saved = repository.update(changed, request.expectedVersion())
                .orElseThrow(() -> new PricingExceptions.VersionConflict(id));
        auditLogWriter.write(
                organizationId,
                currentUserId(),
                "PROMOTION",
                id,
                ActionType.UPDATE.name(),
                audit(existing),
                audit(saved));
        return toResponse(saved);
    }

    private Promotion toModel(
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
            String stackingMode,
            Long usageLimit,
            boolean active,
            Long version,
            List<PromotionDto.RuleRequest> ruleRequests,
            List<PromotionDto.RewardRequest> rewardRequests) {
        List<Rule> rules = ruleRequests == null
                ? List.of()
                : ruleRequests.stream()
                        .map(rule -> new Rule(
                                null,
                                id,
                                uppercase(rule.ruleType()),
                                rule.productId(),
                                rule.categoryId(),
                                rule.brandId(),
                                quantity(rule.minQty()),
                                moneyNullable(rule.minAmount()),
                                rule.ruleJson()))
                        .toList();
        List<Reward> rewards = rewardRequests == null
                ? List.of()
                : rewardRequests.stream()
                        .map(reward -> new Reward(
                                null,
                                id,
                                uppercase(reward.rewardType()),
                                reward.productId(),
                                percentageNullable(reward.discountPercent()),
                                moneyNullable(reward.discountAmount()),
                                quantity(reward.freeQty()),
                                reward.rewardJson()))
                        .toList();
        return new Promotion(
                id,
                organizationId,
                storeId,
                uppercase(code),
                name.trim(),
                uppercase(promotionType),
                priority,
                validFrom,
                validTo,
                exclusive,
                active,
                uppercase(stackingMode),
                usageLimit,
                0L,
                version,
                rules,
                rewards);
    }

    private void validatePromotion(
            Integer priority,
            OffsetDateTime validFrom,
            OffsetDateTime validTo,
            String stackingMode,
            Long usageLimit,
            List<PromotionDto.RuleRequest> rules,
            List<PromotionDto.RewardRequest> rewards) {
        if (priority == null || priority < 0) {
            throw new IllegalArgumentException("priority must be a non-negative integer");
        }
        if (validFrom == null || validTo == null) {
            throw new IllegalArgumentException("validFrom and validTo are required");
        }
        if (!validTo.isAfter(validFrom)) {
            throw new IllegalArgumentException("validTo must be after validFrom");
        }
        if (stackingMode == null || !SUPPORTED_STACKING_MODES.contains(uppercase(stackingMode))) {
            throw new IllegalArgumentException(
                    "stackingMode must be one of " + SUPPORTED_STACKING_MODES);
        }
        if (usageLimit != null && usageLimit < 1) {
            throw new IllegalArgumentException("usageLimit must be positive");
        }

        if (rules != null) {
            for (PromotionDto.RuleRequest rule : rules) {
                validateRule(rule);
            }
        }
        if (rewards != null) {
            for (PromotionDto.RewardRequest reward : rewards) {
                validateReward(reward);
            }
        }
    }

    private void validateRule(PromotionDto.RuleRequest rule) {
        if (rule == null || rule.ruleType() == null) {
            throw new IllegalArgumentException("Each promotion rule must specify a ruleType");
        }
        String type = uppercase(rule.ruleType());
        if (!SUPPORTED_RULE_TYPES.contains(type)) {
            throw new IllegalArgumentException("Unsupported promotion rule type: " + type);
        }
        switch (type) {
            case "PRODUCT" -> require(rule.productId(), "PRODUCT rule must specify a product");
            case "CATEGORY" -> require(rule.categoryId(), "CATEGORY rule must specify a category");
            case "BRAND" -> require(rule.brandId(), "BRAND rule must specify a brand");
            case "QUANTITY" -> require(rule.minQty(), "QUANTITY rule must specify minQty");
            case "MIN_CART" -> require(rule.minAmount(), "MIN_CART rule must specify minAmount");
            default -> throw new IllegalArgumentException("Unhandled promotion rule type: " + type);
        }
    }

    private void validateReward(PromotionDto.RewardRequest reward) {
        if (reward == null || reward.rewardType() == null) {
            throw new IllegalArgumentException("Each promotion reward must specify a rewardType");
        }
        String type = uppercase(reward.rewardType());
        if (!SUPPORTED_REWARD_TYPES.contains(type)) {
            throw new IllegalArgumentException("Unsupported promotion reward type: " + type);
        }
        if ("PERCENTAGE".equals(type)
                && (reward.discountPercent() == null
                || reward.discountPercent().signum() < 0
                || reward.discountPercent().compareTo(BigDecimal.valueOf(100)) > 0)) {
            throw new IllegalArgumentException("Percentage reward must be between 0 and 100");
        }
        if (("FIXED".equals(type) || "FIXED_AMOUNT".equals(type))
                && (reward.discountAmount() == null || reward.discountAmount().signum() < 0)) {
            throw new IllegalArgumentException("Fixed reward must specify a non-negative amount");
        }
        if ("BOGO".equals(type)
                && (reward.freeQty() == null || reward.freeQty().signum() <= 0)) {
            throw new IllegalArgumentException("BOGO reward must specify a positive free quantity");
        }
    }

    private void require(Object value, String message) {
        if (value == null) {
            throw new IllegalArgumentException(message);
        }
    }

    private Promotion load(Long id) {
        return repository.findById(effectiveOrganizationId(), id)
                .orElseThrow(() -> new PricingExceptions.NotFound("Promotion", id));
    }

    private PromotionDto.PromotionResponse toResponse(Promotion promotion) {
        return new PromotionDto.PromotionResponse(
                promotion.id(),
                promotion.organizationId(),
                promotion.storeId(),
                promotion.code(),
                promotion.name(),
                promotion.promotionType(),
                promotion.priority(),
                promotion.validFrom(),
                promotion.validTo(),
                promotion.exclusive(),
                promotion.active(),
                promotion.stackingMode(),
                promotion.usageLimit(),
                promotion.redemptionCount(),
                promotion.version(),
                promotion.rules().stream()
                        .map(rule -> new PromotionDto.RuleResponse(
                                rule.id(),
                                rule.ruleType(),
                                rule.productId(),
                                rule.categoryId(),
                                rule.brandId(),
                                rule.minQty(),
                                rule.minAmount(),
                                rule.ruleJson()))
                        .toList(),
                promotion.rewards().stream()
                        .map(reward -> new PromotionDto.RewardResponse(
                                reward.id(),
                                reward.rewardType(),
                                reward.productId(),
                                reward.discountPercent(),
                                reward.discountAmount(),
                                reward.freeQty(),
                                reward.rewardJson()))
                        .toList());
    }

    private BigDecimal quantity(BigDecimal value) {
        return value == null ? null : value.setScale(6, RoundingMode.UNNECESSARY);
    }

    private BigDecimal moneyNullable(BigDecimal value) {
        return value == null ? null : value.setScale(2, RoundingMode.UNNECESSARY);
    }

    private BigDecimal percentageNullable(BigDecimal value) {
        return value == null ? null : value.setScale(4, RoundingMode.UNNECESSARY);
    }

    private String uppercase(String value) {
        return value == null ? null : value.trim().toUpperCase(Locale.ROOT);
    }

    private Long organizationId() {
        return CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(MissingOrganizationContextException::new);
    }

    private Long effectiveOrganizationId() {
        return CurrentUserContext.getEffectiveOrganizationId();
    }

    private Long currentUserId() {
        return CurrentUserContext.getCurrentUserId().orElse(null);
    }

    private String audit(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Unable to serialize promotion audit snapshot", e);
        }
    }
}
