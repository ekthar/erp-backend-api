package com.ruledbooks.erp.pricing.application.service;

import com.ruledbooks.erp.pricing.application.dto.PromotionDto;
import com.ruledbooks.erp.pricing.domain.exception.PricingExceptions;
import com.ruledbooks.erp.pricing.domain.model.PromotionModels.Promotion;
import com.ruledbooks.erp.pricing.domain.model.PromotionModels.Reward;
import com.ruledbooks.erp.pricing.domain.model.PromotionModels.Rule;
import com.ruledbooks.erp.pricing.domain.repository.PromotionRepository;
import com.ruledbooks.erp.shared.application.dto.PageResponse;
import com.ruledbooks.erp.shared.infrastructure.audit.AuditLogWriter;
import com.ruledbooks.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.ruledbooks.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;

@Service
public class PromotionService {
    private final PromotionRepository repository; private final AuditLogWriter auditLogWriter;
    public PromotionService(PromotionRepository repository, AuditLogWriter auditLogWriter) { this.repository = repository; this.auditLogWriter = auditLogWriter; }
    @Transactional public PromotionDto.PromotionResponse create(PromotionDto.CreatePromotionRequest r) {
        Long org = org(); validate(r.priority(), r.validFrom(), r.validTo(), r.stackingMode(), r.usageLimit(), r.rules(), r.rewards()); String code = upper(r.code());
        if (repository.codeExists(org, code, null)) throw new PricingExceptions.Conflict("Promotion code already exists: " + code);
        Promotion saved = repository.create(model(null, org, code, r.name().trim(), r.promotionType(), r.priority(), r.validFrom(), r.validTo(), r.exclusive(), r.stackingMode(), r.usageLimit(), true, 0L, r.rules(), r.rewards())); auditLogWriter.write(org, user(), "PROMOTION", saved.id(), "CREATE", null, saved.toString()); return response(saved);
    }
    @Transactional(readOnly = true) public PromotionDto.PromotionResponse get(Long id) { return response(load(id)); }
    @Transactional(readOnly = true) public PageResponse<PromotionDto.PromotionResponse> list(int page, int size) { if (page < 0 || size < 1 || size > 100) throw new IllegalArgumentException("Page must be >= 0 and size must be between 1 and 100"); Long org = org(); return PageResponse.of(repository.findAll(org, size, page * size).stream().map(this::response).toList(), page, size, repository.count(org)); }
    @Transactional public PromotionDto.PromotionResponse update(Long id, PromotionDto.UpdatePromotionRequest r) {
        Long org = org(); Promotion old = load(id); validate(r.priority(), r.validFrom(), r.validTo(), r.stackingMode(), r.usageLimit(), r.rules(), r.rewards()); Promotion changed = model(id, org, old.code(), r.name().trim(), old.promotionType(), r.priority(), r.validFrom(), r.validTo(), r.exclusive(), r.stackingMode(), r.usageLimit(), r.active(), old.version(), r.rules(), r.rewards()); Promotion saved = repository.update(changed, r.expectedVersion()).orElseThrow(() -> new PricingExceptions.VersionConflict(id)); auditLogWriter.write(org, user(), "PROMOTION", id, "UPDATE", old.toString(), saved.toString()); return response(saved);
    }
    private Promotion model(Long id, Long org, String code, String name, String type, Integer priority, OffsetDateTime from, OffsetDateTime to, boolean exclusive, String stacking, Long limit, boolean active, Long version, List<PromotionDto.RuleRequest> rr, List<PromotionDto.RewardRequest> rs) { return new Promotion(id, org, code, name, upper(type), priority, from, to, exclusive, active, upper(stacking), limit, 0L, version, rr == null ? List.of() : rr.stream().map(r -> new Rule(null, id, upper(r.ruleType()), r.productId(), r.categoryId(), r.brandId(), qty(r.minQty()), moneyNullable(r.minAmount()), r.ruleJson())).toList(), rs == null ? List.of() : rs.stream().map(r -> new Reward(null, id, upper(r.rewardType()), r.productId(), percentNullable(r.discountPercent()), moneyNullable(r.discountAmount()), qtyNullable(r.freeQty()), r.rewardJson())).toList()); }
    private void validate(Integer priority, OffsetDateTime from, OffsetDateTime to, String stacking, Long limit, List<PromotionDto.RuleRequest> rules, List<PromotionDto.RewardRequest> rewards) { if (priority < 0 || !to.isAfter(from)) throw new PricingExceptions.Conflict("Invalid promotion priority or validity window"); if (!List.of("BEST_ONLY", "STACK", "CONFIGURABLE").contains(upper(stacking))) throw new PricingExceptions.Conflict("Unsupported stacking mode"); if (limit != null && limit < 1) throw new PricingExceptions.Conflict("usageLimit must be positive"); if (rules != null) for (var rule : rules) { String type = upper(rule.ruleType()); if (!List.of("PRODUCT", "QUANTITY", "MIN_CART", "CATEGORY", "BRAND").contains(type)) throw new PricingExceptions.Conflict("Unsupported promotion rule type: " + type); if ("PRODUCT".equals(type) && rule.productId() == null) throw new PricingExceptions.Conflict("PRODUCT rule must specify a product"); if ("CATEGORY".equals(type) && rule.categoryId() == null) throw new PricingExceptions.Conflict("CATEGORY rule must specify a category"); if ("BRAND".equals(type) && rule.brandId() == null) throw new PricingExceptions.Conflict("BRAND rule must specify a brand"); if ("QUANTITY".equals(type) && rule.minQty() == null) throw new PricingExceptions.Conflict("QUANTITY rule must specify minQty"); if ("MIN_CART".equals(type) && rule.minAmount() == null) throw new PricingExceptions.Conflict("MIN_CART rule must specify minAmount"); if (rule.categoryId() == null && rule.brandId() == null && !"MIN_CART".equals(type) && !"QUANTITY".equals(type) && !"PRODUCT".equals(type)) throw new PricingExceptions.Conflict("Promotion rule target is required"); } if (rewards == null) rewards = List.of(); for (var reward : rewards) { String type = upper(reward.rewardType()); if (!List.of("PERCENTAGE", "FIXED", "FIXED_AMOUNT", "BOGO").contains(type)) throw new PricingExceptions.Conflict("Unsupported promotion reward type: " + type); if ("PERCENTAGE".equals(type) && (reward.discountPercent() == null || reward.discountPercent().signum() < 0 || reward.discountPercent().compareTo(new BigDecimal("100")) > 0)) throw new PricingExceptions.Conflict("Percentage reward must be between 0 and 100"); if (("FIXED".equals(type) || "FIXED_AMOUNT".equals(type)) && (reward.discountAmount() == null || reward.discountAmount().signum() < 0)) throw new PricingExceptions.Conflict("Fixed reward must specify a non-negative amount"); if ("BOGO".equals(type) && (reward.freeQty() == null || reward.freeQty().signum() <= 0)) throw new PricingExceptions.Conflict("BOGO reward must specify a positive free quantity"); } }
    private Promotion load(Long id) { return repository.findById(org(), id).orElseThrow(() -> new PricingExceptions.NotFound("Promotion", id)); }
    private Long org() { return CurrentUserContext.getCurrentOrganizationId().orElseThrow(MissingOrganizationContextException::new); }
    private Long user() { return CurrentUserContext.getCurrentUserId().orElse(null); }
    private String upper(String s) { return s.trim().toUpperCase(Locale.ROOT); }
    private BigDecimal qty(BigDecimal v) { return v == null ? null : v.setScale(6, RoundingMode.UNNECESSARY); }
    private BigDecimal qtyNullable(BigDecimal v) { return qty(v); }
    private BigDecimal moneyNullable(BigDecimal v) { return v == null ? null : v.setScale(2, RoundingMode.UNNECESSARY); }
    private BigDecimal percentNullable(BigDecimal v) { return v == null ? null : v.setScale(4, RoundingMode.UNNECESSARY); }
    private PromotionDto.PromotionResponse response(Promotion p) { return new PromotionDto.PromotionResponse(p.id(), p.organizationId(), p.code(), p.name(), p.promotionType(), p.priority(), p.validFrom(), p.validTo(), p.exclusive(), p.active(), p.stackingMode(), p.usageLimit(), p.redemptionCount(), p.version(), p.rules().stream().map(r -> new PromotionDto.RuleResponse(r.id(), r.ruleType(), r.productId(), r.categoryId(), r.minQty(), r.minAmount(), r.ruleJson())).toList(), p.rewards().stream().map(r -> new PromotionDto.RewardResponse(r.id(), r.rewardType(), r.productId(), r.discountPercent(), r.discountAmount(), r.freeQty(), r.rewardJson())).toList()); }
}
