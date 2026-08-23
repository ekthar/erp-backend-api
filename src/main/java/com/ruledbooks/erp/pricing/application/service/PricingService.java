package com.ruledbooks.erp.pricing.application.service;

import com.ruledbooks.erp.pricing.application.dto.PricingDto;
import com.ruledbooks.erp.pricing.domain.exception.PricingExceptions;
import com.ruledbooks.erp.pricing.domain.model.PricingModels.PriceItem;
import com.ruledbooks.erp.pricing.domain.model.PricingModels.PriceList;
import com.ruledbooks.erp.pricing.domain.repository.PricingRepository;
import com.ruledbooks.erp.coupon.domain.model.Coupon;
import com.ruledbooks.erp.coupon.domain.repository.CouponRepository;
import com.ruledbooks.erp.pricing.domain.repository.PromotionRepository;
import com.ruledbooks.erp.pricing.domain.model.PromotionModels.Promotion;
import com.ruledbooks.erp.shared.application.dto.PageResponse;
import com.ruledbooks.erp.shared.infrastructure.audit.AuditLogWriter;
import com.ruledbooks.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.ruledbooks.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class PricingService {
    private static final int MAX_PAGE_SIZE = 100;
    private final PricingRepository repository;
    private final PromotionRepository promotionRepository;
    private final CouponRepository couponRepository;
    private final AuditLogWriter auditLogWriter;

    public PricingService(PricingRepository repository, AuditLogWriter auditLogWriter) { this(repository, null, null, auditLogWriter); }
    public PricingService(PricingRepository repository, PromotionRepository promotionRepository, AuditLogWriter auditLogWriter) { this(repository, promotionRepository, null, auditLogWriter); }
    @org.springframework.beans.factory.annotation.Autowired
    public PricingService(PricingRepository repository, PromotionRepository promotionRepository, CouponRepository couponRepository, AuditLogWriter auditLogWriter) { this.repository = repository; this.promotionRepository = promotionRepository; this.couponRepository = couponRepository; this.auditLogWriter = auditLogWriter; }

    @Transactional
    public PricingDto.PriceListResponse createPriceList(PricingDto.CreatePriceListRequest request) {
        Long org = org(); validateDates(request.validFrom(), request.validTo()); String code = upper(request.code()); String currency = upper(request.currency());
        if (request.storeId() != null && !repository.storeBelongsToOrganization(org, request.storeId())) throw new PricingExceptions.NotFound("Store", request.storeId());
        if (repository.priceListCodeExists(org, code, null)) throw new PricingExceptions.Conflict("Price list code already exists: " + code);
        OffsetDateTime now = OffsetDateTime.now();
        PriceList saved = repository.createPriceList(new PriceList(null, org, request.storeId(), code, request.name().trim(), currency, request.taxInclusive(), request.validFrom(), request.validTo(), true, 0L, now, now, List.of()));
        auditLogWriter.write(org, user(), "PRICE_LIST", saved.id(), "CREATE", null, saved.toString()); return response(saved);
    }
    @Transactional(readOnly = true) public PricingDto.PriceListResponse getPriceList(Long id) { return response(load(id)); }
    @Transactional(readOnly = true) public PageResponse<PricingDto.PriceListResponse> listPriceLists(int page, int size) { page(page, size); Long org = org(); return PageResponse.of(repository.findPriceLists(org, size, page * size).stream().map(this::response).toList(), page, size, repository.countPriceLists(org)); }
    @Transactional public PricingDto.PriceListResponse updatePriceList(Long id, PricingDto.UpdatePriceListRequest request) {
        Long org = org(); PriceList existing = load(id); validateDates(request.validFrom(), request.validTo()); String currency = upper(request.currency());
        PriceList changed = new PriceList(id, org, existing.storeId(), existing.code(), request.name().trim(), currency, request.taxInclusive(), request.validFrom(), request.validTo(), request.active(), existing.version(), existing.createdAt(), OffsetDateTime.now(), existing.items());
        PriceList saved = repository.updatePriceList(changed, request.expectedVersion()).orElseThrow(() -> new PricingExceptions.VersionConflict(id)); auditLogWriter.write(org, user(), "PRICE_LIST", id, "UPDATE", existing.toString(), saved.toString()); return response(saved);
    }
    @Transactional public PricingDto.PriceItemResponse addItem(Long priceListId, PricingDto.AddPriceItemRequest request) {
        Long org = org(); PriceList list = load(priceListId); BigDecimal min = scaleQty(request.minQty()); BigDecimal max = request.maxQty() == null ? null : scaleQty(request.maxQty());
        if (max != null && max.compareTo(min) < 0) throw new PricingExceptions.Conflict("maxQty must be greater than or equal to minQty");
        if (repository.itemScopeExists(org, priceListId, request.productId(), request.productVariantId(), request.productUnitId(), request.productBatchId(), min, null)) throw new PricingExceptions.Conflict("An item with the same price scope and minimum quantity already exists");
        PriceItem saved = repository.createItem(org, new PriceItem(null, priceListId, request.productId(), request.productVariantId(), request.productUnitId(), request.productBatchId(), money(request.price()), min, max, 0L, OffsetDateTime.now(), OffsetDateTime.now())); auditLogWriter.write(org, user(), "PRICE_LIST_ITEM", saved.id(), "CREATE", null, saved.toString()); return itemResponse(saved);
    }
    @Transactional public PricingDto.PriceItemResponse updateItem(Long priceListId, Long itemId, PricingDto.UpdatePriceItemRequest request) {
        Long org = org(); PriceList list = load(priceListId); PriceItem existing = list.items().stream().filter(i -> i.id().equals(itemId)).findFirst().orElseThrow(() -> new PricingExceptions.NotFound("Price list item", itemId));
        BigDecimal min = scaleQty(request.minQty()); BigDecimal max = request.maxQty() == null ? null : scaleQty(request.maxQty()); if (max != null && max.compareTo(min) < 0) throw new PricingExceptions.Conflict("maxQty must be greater than or equal to minQty");
        if (repository.itemScopeExists(org, priceListId, existing.productId(), existing.productVariantId(), existing.productUnitId(), existing.productBatchId(), min, itemId)) throw new PricingExceptions.Conflict("An item with the same price scope and minimum quantity already exists");
        PriceItem changed = new PriceItem(itemId, priceListId, existing.productId(), existing.productVariantId(), existing.productUnitId(), existing.productBatchId(), money(request.price()), min, max, existing.version(), existing.createdAt(), OffsetDateTime.now()); PriceItem saved = repository.updateItem(org, changed, request.expectedVersion()).orElseThrow(() -> new PricingExceptions.VersionConflict(itemId)); return itemResponse(saved);
    }
    @Transactional(readOnly = true) public PricingDto.CalculateResponse calculate(PricingDto.CalculateRequest request) {
        Long org = org(); if (!repository.storeBelongsToOrganization(org, request.storeId())) throw new PricingExceptions.NotFound("Store", request.storeId()); OffsetDateTime at = request.at() == null ? OffsetDateTime.now() : request.at();
        Long groupPriceListId = request.customerGroupId() == null ? null : repository.findCustomerGroupPriceList(org, request.customerGroupId()).orElseThrow(() -> new PricingExceptions.NotFound("Customer group", request.customerGroupId()));
        BigDecimal groupDiscount = request.customerGroupId() == null ? BigDecimal.ZERO : repository.findCustomerGroupDiscount(org, request.customerGroupId()).orElse(BigDecimal.ZERO);
        List<Promotion> promotions = selectPromotions(org, at, request.couponCode());
        List<PriceItem> items = request.lines().stream().map(line -> repository.findApplicableItem(org, request.storeId(), line.productId(), line.productVariantId(), line.productUnitId(), line.quantity(), at, groupPriceListId).orElseThrow(() -> new PricingExceptions.Conflict("No applicable price for product " + line.productId()))).toList();
        BigDecimal subtotal = BigDecimal.ZERO.setScale(2); for (int i = 0; i < request.lines().size(); i++) subtotal = subtotal.add(money(items.get(i).price().multiply(scaleQty(request.lines().get(i).quantity())))); subtotal = money(subtotal);
        List<PricingDto.CalculatedLine> lines = new ArrayList<>(); List<String> trace = new ArrayList<>(); BigDecimal discount = BigDecimal.ZERO.setScale(2);
        for (int i = 0; i < request.lines().size(); i++) { PricingDto.CalculateLine line = request.lines().get(i); PriceItem item = items.get(i); BigDecimal qty = scaleQty(line.quantity()); BigDecimal gross = money(item.price().multiply(qty)); BigDecimal groupLineDiscount = money(gross.multiply(groupDiscount).divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP)); BigDecimal promotionDiscount = promotionDiscount(org, promotions, line.productId(), qty, gross, subtotal, item.price()); BigDecimal lineDiscount = money(groupLineDiscount.add(promotionDiscount).min(gross)); BigDecimal net = gross.subtract(lineDiscount).setScale(2, RoundingMode.HALF_UP); List<String> lineTrace = List.of("priceList=" + item.priceListId(), "tierMinQty=" + item.minQty(), "quantity=" + qty, "customerGroupDiscountPercent=" + groupDiscount, "promotionDiscount=" + promotionDiscount); lines.add(new PricingDto.CalculatedLine(line.productId(), line.productVariantId(), line.productUnitId(), qty, money(item.price()), gross, lineDiscount, net, item.priceListId(), lineTrace)); discount = discount.add(lineDiscount); trace.addAll(lineTrace); }
        return new PricingDto.CalculateResponse(request.storeId(), request.customerId(), subtotal, money(discount), money(subtotal.subtract(discount)), lines, trace);
    }

    private List<Promotion> selectPromotions(Long organizationId, OffsetDateTime at, String couponCode) { if (couponCode == null || couponCode.isBlank()) return promotionRepository == null ? List.of() : promotionRepository.findActive(organizationId, at); if (couponRepository == null || promotionRepository == null) throw new PricingExceptions.Conflict("Coupon pricing is not configured"); Coupon coupon = couponRepository.findByCode(organizationId, couponCode.trim().toUpperCase(Locale.ROOT)).orElseThrow(() -> new PricingExceptions.Conflict("Coupon was not found")); if (!"ACTIVE".equals(coupon.status()) || at.isBefore(coupon.validFrom()) || !at.isBefore(coupon.validTo())) throw new PricingExceptions.Conflict("Coupon is not currently valid"); if (coupon.promotionId() == null) throw new PricingExceptions.Conflict("Coupon is not linked to a promotion"); return List.of(promotionRepository.findById(organizationId, coupon.promotionId()).filter(p -> p.active() && !at.isBefore(p.validFrom()) && at.isBefore(p.validTo())).orElseThrow(() -> new PricingExceptions.Conflict("Coupon promotion is not active"))); }

    private BigDecimal promotionDiscount(Long organizationId, List<Promotion> promotions, Long productId, BigDecimal quantity, BigDecimal gross, BigDecimal cartSubtotal, BigDecimal unitPrice) { var classification = repository.findProductClassification(organizationId, productId).orElse(new PricingRepository.ProductClassification(null, null)); BigDecimal best = BigDecimal.ZERO; BigDecimal stacked = BigDecimal.ZERO; for (Promotion promotion : promotions) { boolean matches = promotion.rules().isEmpty() || promotion.rules().stream().anyMatch(rule -> ruleMatches(rule, productId, classification.categoryId(), classification.brandId(), quantity, gross, cartSubtotal)); if (!matches || promotion.rewards().isEmpty()) continue; BigDecimal candidate = promotion.rewards().stream().map(reward -> rewardAmount(reward.rewardType(), reward.productId(), productId, reward.discountPercent(), reward.discountAmount(), reward.freeQty(), gross, unitPrice)).max(BigDecimal::compareTo).orElse(BigDecimal.ZERO); if ("STACK".equals(promotion.stackingMode())) stacked = stacked.add(candidate); else best = best.max(candidate); if (promotion.exclusive()) break; } return money(stacked.add(best).min(gross)); }
    private boolean ruleMatches(com.ruledbooks.erp.pricing.domain.model.PromotionModels.Rule rule, Long productId, Long categoryId, Long brandId, BigDecimal quantity, BigDecimal gross, BigDecimal cartSubtotal) { return switch (rule.ruleType()) { case "PRODUCT" -> rule.productId() != null && rule.productId().equals(productId) && (rule.minQty() == null || quantity.compareTo(rule.minQty()) >= 0); case "CATEGORY" -> rule.categoryId() != null && rule.categoryId().equals(categoryId); case "BRAND" -> rule.brandId() != null && rule.brandId().equals(brandId); case "QUANTITY" -> rule.minQty() != null && quantity.compareTo(rule.minQty()) >= 0; case "MIN_CART" -> rule.minAmount() != null && cartSubtotal.compareTo(rule.minAmount()) >= 0; default -> false; }; }
    private BigDecimal rewardAmount(String type, Long rewardProductId, Long productId, BigDecimal percent, BigDecimal amount, BigDecimal freeQty, BigDecimal gross, BigDecimal unitPrice) { return switch (type) { case "PERCENTAGE" -> gross.multiply(percent == null ? BigDecimal.ZERO : percent).divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP); case "FIXED", "FIXED_AMOUNT" -> amount == null ? BigDecimal.ZERO : amount; case "BOGO" -> (rewardProductId == null || rewardProductId.equals(productId)) && freeQty != null ? unitPrice.multiply(freeQty).setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO; default -> BigDecimal.ZERO; }; }

    private PriceList load(Long id) { return repository.findPriceList(org(), id).orElseThrow(() -> new PricingExceptions.NotFound("Price list", id)); }
    private Long org() { return CurrentUserContext.getCurrentOrganizationId().orElseThrow(MissingOrganizationContextException::new); }
    private Long user() { return CurrentUserContext.getCurrentUserId().orElse(null); }
    private String upper(String s) { return s.trim().toUpperCase(Locale.ROOT); }
    private BigDecimal money(BigDecimal v) { try { return v.setScale(2, RoundingMode.HALF_UP); } catch (ArithmeticException e) { throw new PricingExceptions.Conflict("Invalid monetary value"); } }
    private BigDecimal scaleQty(BigDecimal v) { try { return v.setScale(6, RoundingMode.UNNECESSARY); } catch (ArithmeticException e) { throw new PricingExceptions.Conflict("Quantity must have at most six decimal places"); } }
    private void validateDates(OffsetDateTime from, OffsetDateTime to) { if (from != null && to != null && !to.isAfter(from)) throw new PricingExceptions.Conflict("validTo must be after validFrom"); }
    private void page(int p, int s) { if (p < 0 || s <= 0 || s > MAX_PAGE_SIZE) throw new IllegalArgumentException("Page must be >= 0 and size must be between 1 and " + MAX_PAGE_SIZE); }
    private PricingDto.PriceListResponse response(PriceList p) { return new PricingDto.PriceListResponse(p.id(), p.organizationId(), p.storeId(), p.code(), p.name(), p.currency(), p.taxInclusive(), p.validFrom(), p.validTo(), p.active(), p.version(), p.createdAt(), p.updatedAt(), p.items().stream().map(this::itemResponse).toList()); }
    private PricingDto.PriceItemResponse itemResponse(PriceItem i) { return new PricingDto.PriceItemResponse(i.id(), i.priceListId(), i.productId(), i.productVariantId(), i.productUnitId(), i.productBatchId(), i.price(), i.minQty(), i.maxQty(), i.version(), i.createdAt(), i.updatedAt()); }
}
