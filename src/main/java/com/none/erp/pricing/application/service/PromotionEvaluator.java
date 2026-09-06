package com.none.erp.pricing.application.service;

import com.none.erp.coupon.domain.model.Coupon;
import com.none.erp.coupon.domain.model.CouponStatus;
import com.none.erp.coupon.domain.repository.CouponRepository;
import com.none.erp.pricing.domain.exception.PricingExceptions;
import com.none.erp.pricing.domain.model.PromotionModels.Promotion;
import com.none.erp.pricing.domain.model.PromotionModels.Reward;
import com.none.erp.pricing.domain.model.PromotionModels.Rule;
import com.none.erp.pricing.domain.repository.PricingRepository;
import com.none.erp.pricing.domain.repository.PromotionRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;

/**
 * Single responsibility: evaluates promotions and coupons against a cart line and computes
 * the promotion discount. Owns promotion/coupon selection (including coupon validity
 * checks), usage-limit reservation, rule matching (PRODUCT/CATEGORY/BRAND/QUANTITY/MIN_CART),
 * reward computation (PERCENTAGE/FIXED/BOGO) and the STACK/best-of stacking semantics.
 * Knows nothing about price-list persistence or response assembly.
 */
@Service
public class PromotionEvaluator {

    private final PricingRepository repository;
    private final PromotionRepository promotionRepository;
    private final CouponRepository couponRepository;

    public PromotionEvaluator(
            PricingRepository repository,
            PromotionRepository promotionRepository,
            CouponRepository couponRepository) {
        this.repository = repository;
        this.promotionRepository = promotionRepository;
        this.couponRepository = couponRepository;
    }

    List<Promotion> selectPromotions(
            Long organizationId,
            Long storeId,
            OffsetDateTime at,
            String couponCode) {
        if (couponCode == null || couponCode.isBlank()) {
            return promotionRepository == null
                    ? List.of()
                    : promotionRepository.findActive(organizationId, storeId, at);
        }
        if (couponRepository == null || promotionRepository == null) {
            throw new PricingExceptions.Conflict("Coupon pricing is not configured");
        }

        Coupon coupon = couponRepository.findByCode(
                        organizationId,
                        couponCode.trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new PricingExceptions.Conflict("Coupon was not found"));
        if (!CouponStatus.ACTIVE.code().equals(coupon.status())
                || at.isBefore(coupon.validFrom())
                || !at.isBefore(coupon.validTo())) {
            throw new PricingExceptions.Conflict("Coupon is not currently valid");
        }
        if (coupon.promotionId() == null) {
            throw new PricingExceptions.Conflict("Coupon is not linked to a promotion");
        }

        Promotion promotion = promotionRepository.findById(organizationId, coupon.promotionId())
                .filter(value -> value.active()
                        && !at.isBefore(value.validFrom())
                        && at.isBefore(value.validTo()))
                .orElseThrow(() -> new PricingExceptions.Conflict(
                        "Coupon promotion is not active"));
        return List.of(promotion);
    }

    /**
     * Enforces usage limits for promotions applied through the non-coupon calculate
     * path: coupon-driven redemptions are reserved by CouponService, so only the
     * coupon-less path reserves here. Runs inside the calculate transaction; a
     * reservation failure rolls the whole calculation back.
     */
    void reservePromotionRedemptions(
            Long organizationId,
            String couponCode,
            List<Promotion> promotions) {
        if (couponCode != null && !couponCode.isBlank()) {
            return;
        }
        if (promotionRepository == null) {
            return;
        }
        for (Promotion promotion : promotions) {
            if (promotion.usageLimit() == null) {
                continue;
            }
            if (!promotionRepository.reserveRedemption(organizationId, promotion.id())) {
                throw new IllegalStateException(
                        "Promotion usage limit has been reached: " + promotion.code());
            }
        }
    }

    BigDecimal promotionDiscount(
            Long organizationId,
            List<Promotion> promotions,
            Long productId,
            BigDecimal quantity,
            BigDecimal gross,
            BigDecimal cartSubtotal,
            BigDecimal unitPrice) {
        PricingRepository.ProductClassification classification = repository
                .findProductClassification(organizationId, productId)
                .orElse(new PricingRepository.ProductClassification(null, null));
        BigDecimal bestDiscount = BigDecimal.ZERO;
        BigDecimal stackedDiscount = BigDecimal.ZERO;

        for (Promotion promotion : promotions) {
            boolean matches = promotion.rules().isEmpty()
                    || promotion.rules().stream().anyMatch(rule -> ruleMatches(
                            rule,
                            productId,
                            classification.categoryId(),
                            classification.brandId(),
                            quantity,
                            gross,
                            cartSubtotal));
            if (!matches || promotion.rewards().isEmpty()) {
                continue;
            }

            BigDecimal candidate = promotion.rewards().stream()
                    .map(reward -> rewardAmount(
                            reward,
                            productId,
                            gross,
                            unitPrice))
                    .max(BigDecimal::compareTo)
                    .orElse(BigDecimal.ZERO);
            if ("STACK".equals(promotion.stackingMode())) {
                stackedDiscount = stackedDiscount.add(candidate);
            } else {
                bestDiscount = bestDiscount.max(candidate);
            }
            if (promotion.exclusive()) {
                break;
            }
        }
        return PricingMath.money(stackedDiscount.add(bestDiscount).min(gross));
    }

    private boolean ruleMatches(
            Rule rule,
            Long productId,
            Long categoryId,
            Long brandId,
            BigDecimal quantity,
            BigDecimal gross,
            BigDecimal cartSubtotal) {
        return switch (rule.ruleType()) {
            case "PRODUCT" -> rule.productId() != null
                    && rule.productId().equals(productId)
                    && (rule.minQty() == null || quantity.compareTo(rule.minQty()) >= 0);
            case "CATEGORY" -> rule.categoryId() != null && rule.categoryId().equals(categoryId);
            case "BRAND" -> rule.brandId() != null && rule.brandId().equals(brandId);
            case "QUANTITY" -> rule.minQty() != null && quantity.compareTo(rule.minQty()) >= 0;
            case "MIN_CART" -> rule.minAmount() != null
                    && cartSubtotal.compareTo(rule.minAmount()) >= 0;
            default -> false;
        };
    }

    private BigDecimal rewardAmount(
            Reward reward,
            Long productId,
            BigDecimal gross,
            BigDecimal unitPrice) {
        return switch (reward.rewardType()) {
            case "PERCENTAGE" -> reward.discountPercent() == null
                    ? BigDecimal.ZERO
                    : PricingMath.percentOf(gross, reward.discountPercent());
            case "FIXED", "FIXED_AMOUNT" -> reward.discountAmount() == null
                    ? BigDecimal.ZERO
                    : reward.discountAmount();
            case "BOGO" -> reward.productId() == null
                    || reward.productId().equals(productId)
                    ? reward.freeQty() == null
                            ? BigDecimal.ZERO
                            : unitPrice.multiply(reward.freeQty())
                                    .setScale(2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;
            default -> BigDecimal.ZERO;
        };
    }
}
