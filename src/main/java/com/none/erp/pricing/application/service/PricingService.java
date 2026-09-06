package com.none.erp.pricing.application.service;

import com.none.erp.pricing.application.dto.PricingDto;
import com.none.erp.shared.application.dto.PageResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Thin public entry point for the pricing module. Delegates to single-responsibility
 * collaborators and owns no business logic itself:
 * <ul>
 *   <li>{@link PriceListCrudService} — price list/item CRUD, audit and price-changed outbox events</li>
 *   <li>{@link PricingOrchestrationService} — the calculate/resolve pipeline, composing</li>
 *   <li>{@link PriceResolutionService} — price-list lookup / our-price resolution and</li>
 *   <li>{@link PromotionEvaluator} — promotion/coupon selection, rule matching and reward maths</li>
 * </ul>
 * Method signatures are the module's stable public API; controllers and the pricing contract
 * depend only on this facade.
 */
@Service
public class PricingService {

    private final PriceListCrudService priceListCrudService;
    private final PricingOrchestrationService pricingOrchestrationService;

    public PricingService(
            PriceListCrudService priceListCrudService,
            PricingOrchestrationService pricingOrchestrationService) {
        this.priceListCrudService = priceListCrudService;
        this.pricingOrchestrationService = pricingOrchestrationService;
    }

    @Transactional
    public PricingDto.PriceListResponse createPriceList(PricingDto.CreatePriceListRequest request) {
        return priceListCrudService.createPriceList(request);
    }

    @Transactional(readOnly = true)
    public PricingDto.PriceListResponse getPriceList(Long id) {
        return priceListCrudService.getPriceList(id);
    }

    @Transactional(readOnly = true)
    public PageResponse<PricingDto.PriceListResponse> listPriceLists(int page, int size) {
        return priceListCrudService.listPriceLists(page, size);
    }

    @Transactional
    public PricingDto.PriceListResponse updatePriceList(
            Long id,
            PricingDto.UpdatePriceListRequest request) {
        return priceListCrudService.updatePriceList(id, request);
    }

    @Transactional
    public PricingDto.PriceItemResponse addItem(
            Long priceListId,
            PricingDto.AddPriceItemRequest request) {
        return priceListCrudService.addItem(priceListId, request);
    }

    @Transactional
    public PricingDto.PriceItemResponse updateItem(
            Long priceListId,
            Long itemId,
            PricingDto.UpdatePriceItemRequest request) {
        return priceListCrudService.updateItem(priceListId, itemId, request);
    }

    /**
     * Single-line price preview for POS barcode scans. Reuses the full calculate
     * pipeline (price list precedence, customer-group price list/discount, active
     * promotions) without a coupon, so the preview matches cart pricing.
     */
    @Transactional
    public PricingDto.ResolveResponse resolve(PricingDto.ResolveRequest request) {
        return pricingOrchestrationService.resolve(request);
    }

    @Transactional
    public PricingDto.CalculateResponse calculate(PricingDto.CalculateRequest request) {
        return pricingOrchestrationService.calculate(request);
    }
}
