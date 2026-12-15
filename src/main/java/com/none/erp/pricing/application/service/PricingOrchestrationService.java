package com.none.erp.pricing.application.service;

import com.none.erp.pricing.application.dto.PricingDto;
import com.none.erp.pricing.domain.exception.PricingExceptions;
import com.none.erp.pricing.domain.model.PricingModels.PriceItem;
import com.none.erp.pricing.domain.model.PromotionModels.Promotion;
import com.none.erp.pricing.domain.repository.PricingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Single responsibility: orchestrates the cart pricing pipeline in its fixed rule order —
 * store scoping check, timestamp guard, customer-group price list/discount resolution,
 * promotion/coupon selection and redemption reservation, per-line price resolution, then
 * per-line discount application (group discount first, promotion discount second, capped at
 * gross) and response/trace assembly. Delegates the actual lookups to
 * {@link PriceResolutionService} and the promotion maths to {@link PromotionEvaluator}.
 */
@Service
public class PricingOrchestrationService {

    private final PricingRepository repository;
    private final PriceResolutionService priceResolutionService;
    private final PromotionEvaluator promotionEvaluator;

    public PricingOrchestrationService(
            PricingRepository repository,
            PriceResolutionService priceResolutionService,
            PromotionEvaluator promotionEvaluator) {
        this.repository = repository;
        this.priceResolutionService = priceResolutionService;
        this.promotionEvaluator = promotionEvaluator;
    }

    /**
     * Single-line price preview for POS barcode scans. Reuses the full calculate
     * pipeline (price list precedence, customer-group price list/discount, active
     * promotions) without a coupon, so the preview matches cart pricing.
     */
    @Transactional
    public PricingDto.ResolveResponse resolve(PricingDto.ResolveRequest request) {
        PricingDto.CalculateResponse response = calculate(new PricingDto.CalculateRequest(
                request.storeId(),
                null,
                request.customerGroupId(),
                List.of(new PricingDto.CalculateLine(
                        request.line().productId(),
                        request.line().productVariantId(),
                        request.line().productUnitId(),
                        request.line().quantity())),
                request.at(),
                null));
        PricingDto.CalculatedLine line = response.lines().get(0);
        return new PricingDto.ResolveResponse(
                request.storeId(),
                line.productId(),
                line.productVariantId(),
                line.productUnitId(),
                line.quantity(),
                line.unitPrice(),
                line.discountAmount(),
                line.netAmount(),
                line.priceListId(),
                response.trace());
    }

    @Transactional
    public PricingDto.CalculateResponse calculate(PricingDto.CalculateRequest request) {
        Long organizationId = PricingContext.organizationId();
        if (!repository.storeBelongsToOrganization(organizationId, request.storeId())) {
            throw new PricingExceptions.NotFound("Store", request.storeId());
        }

        OffsetDateTime now = OffsetDateTime.now();
        if (request.at() != null && request.at().isAfter(now)) {
            throw new IllegalArgumentException("Price calculation timestamp must not be in the future");
        }
        OffsetDateTime at = request.at() == null ? now : request.at();
        Long groupPriceListId = priceResolutionService.findGroupPriceList(organizationId, request);
        BigDecimal groupDiscount = priceResolutionService.findGroupDiscount(organizationId, request);
        List<Promotion> promotions = promotionEvaluator.selectPromotions(
                organizationId, request.storeId(), at, request.couponCode());
        promotionEvaluator.reservePromotionRedemptions(organizationId, request.couponCode(), promotions);
        List<PriceItem> items = priceResolutionService.loadApplicableItems(
                organizationId,
                request,
                groupPriceListId,
                at);

        BigDecimal subtotal = priceResolutionService.calculateSubtotal(request.lines(), items);
        List<PricingDto.CalculatedLine> calculatedLines = new ArrayList<>();
        List<String> trace = new ArrayList<>();
        BigDecimal totalDiscount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        for (int index = 0; index < request.lines().size(); index++) {
            PricingDto.CalculateLine line = request.lines().get(index);
            PriceItem item = items.get(index);
            BigDecimal quantity = PricingMath.scaleQuantity(line.quantity());
            BigDecimal gross = PricingMath.money(item.price().multiply(quantity));
            BigDecimal groupLineDiscount =
                    priceResolutionService.calculateGroupDiscount(gross, groupDiscount);
            BigDecimal promotionDiscount = promotionEvaluator.promotionDiscount(
                    organizationId,
                    promotions,
                    line.productId(),
                    quantity,
                    gross,
                    subtotal,
                    item.price());
            BigDecimal lineDiscount = PricingMath.money(groupLineDiscount.add(promotionDiscount).min(gross));
            BigDecimal net = gross.subtract(lineDiscount).setScale(2, RoundingMode.HALF_UP);
            List<String> lineTrace = List.of(
                    "priceList=" + item.priceListId(),
                    "tierMinQty=" + item.minQty(),
                    "quantity=" + quantity,
                    "customerGroupDiscountPercent=" + groupDiscount,
                    "promotionDiscount=" + promotionDiscount);

            calculatedLines.add(new PricingDto.CalculatedLine(
                    line.productId(),
                    line.productVariantId(),
                    line.productUnitId(),
                    quantity,
                    PricingMath.money(item.price()),
                    gross,
                    lineDiscount,
                    net,
                    item.priceListId(),
                    lineTrace));
            totalDiscount = totalDiscount.add(lineDiscount);
            trace.addAll(lineTrace);
        }

        return new PricingDto.CalculateResponse(
                request.storeId(),
                request.customerId(),
                subtotal,
                PricingMath.money(totalDiscount),
                PricingMath.money(subtotal.subtract(totalDiscount)),
                calculatedLines,
                trace);
    }
}
