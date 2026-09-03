package com.none.erp.pricing.application.service;

import com.none.erp.coupon.domain.model.Coupon;
import com.none.erp.coupon.domain.model.CouponStatus;
import com.none.erp.coupon.domain.repository.CouponRepository;
import com.none.erp.pricing.application.dto.PricingDto;
import com.none.erp.pricing.domain.exception.PricingExceptions;
import com.none.erp.pricing.domain.model.PricingModels.PriceItem;
import com.none.erp.pricing.domain.model.PricingModels.PriceList;
import com.none.erp.pricing.domain.model.PromotionModels.Promotion;
import com.none.erp.pricing.domain.model.PromotionModels.Reward;
import com.none.erp.pricing.domain.model.PromotionModels.Rule;
import com.none.erp.pricing.domain.repository.PricingRepository;
import com.none.erp.pricing.domain.repository.PromotionRepository;
import com.none.erp.pricing.event.PriceChangedEvent;
import com.none.erp.outbox.application.OutboxEventAppender;
import com.none.erp.product.contract.ProductContract;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import com.none.erp.shared.infrastructure.validator.PageRequestValidator;
import com.none.erp.shared.domain.type.ActionType;

@Service
public class PricingService {

    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");

    private final PricingRepository repository;
    private final PromotionRepository promotionRepository;
    private final CouponRepository couponRepository;
    private final ProductContract productContract;
    private final AuditLogWriter auditLogWriter;
    private final OutboxEventAppender outboxEventAppender;

    public PricingService(PricingRepository repository, AuditLogWriter auditLogWriter,
                          OutboxEventAppender outboxEventAppender) {
        this(repository, null, null, null, auditLogWriter, outboxEventAppender);
    }

    public PricingService(
            PricingRepository repository,
            PromotionRepository promotionRepository,
            AuditLogWriter auditLogWriter,
            OutboxEventAppender outboxEventAppender) {
        this(repository, promotionRepository, null, null, auditLogWriter, outboxEventAppender);
    }

    @Autowired
    public PricingService(
            PricingRepository repository,
            PromotionRepository promotionRepository,
            CouponRepository couponRepository,
            ProductContract productContract,
            AuditLogWriter auditLogWriter,
            OutboxEventAppender outboxEventAppender) {
        this.repository = repository;
        this.promotionRepository = promotionRepository;
        this.couponRepository = couponRepository;
        this.productContract = productContract;
        this.auditLogWriter = auditLogWriter;
        this.outboxEventAppender = outboxEventAppender;
    }

    @Transactional
    public PricingDto.PriceListResponse createPriceList(PricingDto.CreatePriceListRequest request) {
        Long organizationId = organizationId();
        validateDates(request.validFrom(), request.validTo());
        String code = uppercase(request.code());
        String currency = uppercase(request.currency());

        if (request.storeId() != null
                && !repository.storeBelongsToOrganization(organizationId, request.storeId())) {
            throw new PricingExceptions.NotFound("Store", request.storeId());
        }
        if (repository.priceListCodeExists(organizationId, code, null)) {
            throw new PricingExceptions.Conflict("Price list code already exists: " + code);
        }

        OffsetDateTime now = OffsetDateTime.now();
        PriceList saved = repository.createPriceList(new PriceList(
                null,
                organizationId,
                request.storeId(),
                code,
                request.name().trim(),
                currency,
                request.taxInclusive(),
                request.validFrom(),
                request.validTo(),
                true,
                0L,
                now,
                now,
                List.of()));
        auditLogWriter.write(
                organizationId,
                currentUserId(),
                "PRICE_LIST",
                saved.id(),
                ActionType.CREATE.name(),
                null,
                saved.toString());
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public PricingDto.PriceListResponse getPriceList(Long id) {
        return toResponse(loadPriceList(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<PricingDto.PriceListResponse> listPriceLists(int page, int size) {
        PageRequestValidator.validate(page, size);
        Long organizationId = effectiveOrganizationId();
        return PageResponse.of(
                repository.findPriceLists(organizationId, size, page * size).stream()
                        .map(this::toResponse)
                        .toList(),
                page,
                size,
                repository.countPriceLists(organizationId));
    }

    @Transactional
    public PricingDto.PriceListResponse updatePriceList(
            Long id,
            PricingDto.UpdatePriceListRequest request) {
        Long organizationId = organizationId();
        PriceList existing = loadPriceList(id);
        validateDates(request.validFrom(), request.validTo());

        PriceList changed = new PriceList(
                id,
                organizationId,
                existing.storeId(),
                existing.code(),
                request.name().trim(),
                uppercase(request.currency()),
                request.taxInclusive(),
                request.validFrom(),
                request.validTo(),
                request.active(),
                existing.version(),
                existing.createdAt(),
                OffsetDateTime.now(),
                existing.items());
        PriceList saved = repository.updatePriceList(changed, request.expectedVersion())
                .orElseThrow(() -> new PricingExceptions.VersionConflict(id));
        auditLogWriter.write(
                organizationId,
                currentUserId(),
                "PRICE_LIST",
                id,
                ActionType.UPDATE.name(),
                existing.toString(),
                saved.toString());
        return toResponse(saved);
    }

    @Transactional
    public PricingDto.PriceItemResponse addItem(
            Long priceListId,
            PricingDto.AddPriceItemRequest request) {
        Long organizationId = organizationId();
        loadPriceList(priceListId);
        BigDecimal minimumQuantity = scaleQuantity(request.minQty());
        BigDecimal maximumQuantity = request.maxQty() == null
                ? null
                : scaleQuantity(request.maxQty());
        validateQuantityRange(minimumQuantity, maximumQuantity);
        validateItemTargets(
                organizationId,
                request.productId(),
                request.productVariantId(),
                request.productUnitId(),
                request.productBatchId());

        if (repository.itemScopeExists(
                organizationId,
                priceListId,
                request.productId(),
                request.productVariantId(),
                request.productUnitId(),
                request.productBatchId(),
                minimumQuantity,
                null)) {
            throw new PricingExceptions.Conflict(
                    "An item with the same price scope and minimum quantity already exists");
        }

        OffsetDateTime now = OffsetDateTime.now();
        PriceItem saved = repository.createItem(organizationId, new PriceItem(
                null,
                priceListId,
                request.productId(),
                request.productVariantId(),
                request.productUnitId(),
                request.productBatchId(),
                money(request.price()),
                minimumQuantity,
                maximumQuantity,
                0L,
                now,
                now));
        auditLogWriter.write(
                organizationId,
                currentUserId(),
                "PRICE_LIST_ITEM",
                saved.id(),
                ActionType.CREATE.name(),
                null,
                saved.toString());
        return toItemResponse(saved);
    }

    @Transactional
    public PricingDto.PriceItemResponse updateItem(
            Long priceListId,
            Long itemId,
            PricingDto.UpdatePriceItemRequest request) {
        Long organizationId = organizationId();
        PriceList priceList = loadPriceList(priceListId);
        PriceItem existing = priceList.items().stream()
                .filter(item -> item.id().equals(itemId))
                .findFirst()
                .orElseThrow(() -> new PricingExceptions.NotFound("Price list item", itemId));

        BigDecimal minimumQuantity = scaleQuantity(request.minQty());
        BigDecimal maximumQuantity = request.maxQty() == null
                ? null
                : scaleQuantity(request.maxQty());
        validateQuantityRange(minimumQuantity, maximumQuantity);

        if (repository.itemScopeExists(
                organizationId,
                priceListId,
                existing.productId(),
                existing.productVariantId(),
                existing.productUnitId(),
                existing.productBatchId(),
                minimumQuantity,
                itemId)) {
            throw new PricingExceptions.Conflict(
                    "An item with the same price scope and minimum quantity already exists");
        }

        PriceItem changed = new PriceItem(
                itemId,
                priceListId,
                existing.productId(),
                existing.productVariantId(),
                existing.productUnitId(),
                existing.productBatchId(),
                money(request.price()),
                minimumQuantity,
                maximumQuantity,
                existing.version(),
                existing.createdAt(),
                OffsetDateTime.now());
        PriceItem saved = repository.updateItem(
                        organizationId,
                        changed,
                        request.expectedVersion())
                .orElseThrow(() -> new PricingExceptions.VersionConflict(itemId));
        outboxEventAppender.append(new PriceChangedEvent(
                organizationId, saved.id(), saved.priceListId(), saved.productId(), saved.productVariantId(),
                saved.productUnitId(), saved.productBatchId(), existing.price(), saved.price(),
                saved.minQty(), saved.maxQty(), OffsetDateTime.now()));
        return toItemResponse(saved);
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
        Long organizationId = organizationId();
        if (!repository.storeBelongsToOrganization(organizationId, request.storeId())) {
            throw new PricingExceptions.NotFound("Store", request.storeId());
        }

        OffsetDateTime now = OffsetDateTime.now();
        if (request.at() != null && request.at().isAfter(now)) {
            throw new IllegalArgumentException("Price calculation timestamp must not be in the future");
        }
        OffsetDateTime at = request.at() == null ? now : request.at();
        Long groupPriceListId = findGroupPriceList(organizationId, request);
        BigDecimal groupDiscount = findGroupDiscount(organizationId, request);
        List<Promotion> promotions = selectPromotions(organizationId, request.storeId(), at, request.couponCode());
        reservePromotionRedemptions(organizationId, request.couponCode(), promotions);
        List<PriceItem> items = loadApplicableItems(
                organizationId,
                request,
                groupPriceListId,
                at);

        BigDecimal subtotal = calculateSubtotal(request.lines(), items);
        List<PricingDto.CalculatedLine> calculatedLines = new ArrayList<>();
        List<String> trace = new ArrayList<>();
        BigDecimal totalDiscount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        for (int index = 0; index < request.lines().size(); index++) {
            PricingDto.CalculateLine line = request.lines().get(index);
            PriceItem item = items.get(index);
            BigDecimal quantity = scaleQuantity(line.quantity());
            BigDecimal gross = money(item.price().multiply(quantity));
            BigDecimal groupLineDiscount = calculateGroupDiscount(gross, groupDiscount);
            BigDecimal promotionDiscount = promotionDiscount(
                    organizationId,
                    promotions,
                    line.productId(),
                    quantity,
                    gross,
                    subtotal,
                    item.price());
            BigDecimal lineDiscount = money(groupLineDiscount.add(promotionDiscount).min(gross));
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
                    money(item.price()),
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
                money(totalDiscount),
                money(subtotal.subtract(totalDiscount)),
                calculatedLines,
                trace);
    }

    private Long findGroupPriceList(
            Long organizationId,
            PricingDto.CalculateRequest request) {
        if (request.customerGroupId() == null) {
            return null;
        }
        // price_list_id is nullable by design (discount-only groups): an empty result
        // degrades to the group-discount path instead of failing the calculation.
        return repository.findCustomerGroupPriceList(organizationId, request.customerGroupId())
                .orElse(null);
    }

    private BigDecimal findGroupDiscount(
            Long organizationId,
            PricingDto.CalculateRequest request) {
        if (request.customerGroupId() == null) {
            return BigDecimal.ZERO;
        }
        return repository.findCustomerGroupDiscount(
                        organizationId,
                        request.customerGroupId())
                .orElse(BigDecimal.ZERO);
    }

    private List<PriceItem> loadApplicableItems(
            Long organizationId,
            PricingDto.CalculateRequest request,
            Long groupPriceListId,
            OffsetDateTime at) {
        return request.lines().stream()
                .map(line -> repository.findApplicableItem(
                                organizationId,
                                request.storeId(),
                                line.productId(),
                                line.productVariantId(),
                                line.productUnitId(),
                                null,
                                line.quantity(),
                                at,
                                groupPriceListId)
                        .orElseThrow(() -> new PricingExceptions.Conflict(
                                "No applicable price for product " + line.productId())))
                .toList();
    }

    /**
     * Org-validates price item targets: the product must belong to the caller's
     * organization and the variant/unit/batch must belong to that product.
     */
    private void validateItemTargets(
            Long organizationId,
            Long productId,
            Long variantId,
            Long unitId,
            Long batchId) {
        if (productContract == null) {
            return;
        }
        if (!productContract.existsInOrganization(organizationId, productId)) {
            throw new IllegalArgumentException(
                    "Product " + productId + " was not found in your organization");
        }
        if (!productContract.productUnitBelongsToProduct(organizationId, productId, unitId)) {
            throw new IllegalArgumentException(
                    "Product unit " + unitId + " does not belong to product " + productId);
        }
        if (variantId != null
                && !repository.productVariantBelongsToProduct(organizationId, productId, variantId)) {
            throw new IllegalArgumentException(
                    "Product variant " + variantId + " does not belong to product " + productId);
        }
        if (batchId != null
                && !repository.productBatchBelongsToProduct(organizationId, productId, batchId)) {
            throw new IllegalArgumentException(
                    "Product batch " + batchId + " does not belong to product " + productId);
        }
    }

    /**
     * Enforces usage limits for promotions applied through the non-coupon calculate
     * path: coupon-driven redemptions are reserved by CouponService, so only the
     * coupon-less path reserves here. Runs inside the calculate transaction; a
     * reservation failure rolls the whole calculation back.
     */
    private void reservePromotionRedemptions(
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

    private BigDecimal calculateSubtotal(
            List<PricingDto.CalculateLine> lines,
            List<PriceItem> items) {
        BigDecimal subtotal = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        for (int index = 0; index < lines.size(); index++) {
            BigDecimal quantity = scaleQuantity(lines.get(index).quantity());
            subtotal = subtotal.add(money(items.get(index).price().multiply(quantity)));
        }
        return money(subtotal);
    }

    private BigDecimal calculateGroupDiscount(BigDecimal gross, BigDecimal groupDiscount) {
        return money(gross.multiply(groupDiscount).divide(ONE_HUNDRED, 2, RoundingMode.HALF_UP));
    }

    private List<Promotion> selectPromotions(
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

    private BigDecimal promotionDiscount(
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
        return money(stackedDiscount.add(bestDiscount).min(gross));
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
            case "PERCENTAGE" -> gross.multiply(
                            reward.discountPercent() == null
                                    ? BigDecimal.ZERO
                                    : reward.discountPercent())
                    .divide(ONE_HUNDRED, 2, RoundingMode.HALF_UP);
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

    private PriceList loadPriceList(Long id) {
        return repository.findPriceList(effectiveOrganizationId(), id)
                .orElseThrow(() -> new PricingExceptions.NotFound("Price list", id));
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

    private String uppercase(String value) {
        return value.trim().toUpperCase(Locale.ROOT);
    }

    private BigDecimal money(BigDecimal value) {
        try {
            return value.setScale(2, RoundingMode.HALF_UP);
        } catch (ArithmeticException exception) {
            throw new PricingExceptions.Conflict("Invalid monetary value");
        }
    }

    private BigDecimal scaleQuantity(BigDecimal value) {
        try {
            return value.setScale(6, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException exception) {
            throw new PricingExceptions.Conflict(
                    "Quantity must have at most six decimal places");
        }
    }

    private void validateDates(OffsetDateTime from, OffsetDateTime to) {
        if (from != null && to != null && !to.isAfter(from)) {
            throw new PricingExceptions.Conflict("validTo must be after validFrom");
        }
    }

    private void validateQuantityRange(BigDecimal minimum, BigDecimal maximum) {
        if (maximum != null && maximum.compareTo(minimum) < 0) {
            throw new PricingExceptions.Conflict(
                    "maxQty must be greater than or equal to minQty");
        }
    }

    private PricingDto.PriceListResponse toResponse(PriceList priceList) {
        return new PricingDto.PriceListResponse(
                priceList.id(),
                priceList.organizationId(),
                priceList.storeId(),
                priceList.code(),
                priceList.name(),
                priceList.currency(),
                priceList.taxInclusive(),
                priceList.validFrom(),
                priceList.validTo(),
                priceList.active(),
                priceList.version(),
                priceList.createdAt(),
                priceList.updatedAt(),
                priceList.items().stream().map(this::toItemResponse).toList());
    }

    private PricingDto.PriceItemResponse toItemResponse(PriceItem item) {
        return new PricingDto.PriceItemResponse(
                item.id(),
                item.priceListId(),
                item.productId(),
                item.productVariantId(),
                item.productUnitId(),
                item.productBatchId(),
                item.price(),
                item.minQty(),
                item.maxQty(),
                item.version(),
                item.createdAt(),
                item.updatedAt());
    }
}
