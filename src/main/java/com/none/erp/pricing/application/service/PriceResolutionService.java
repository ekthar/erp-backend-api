package com.none.erp.pricing.application.service;

import com.none.erp.pricing.application.dto.PricingDto;
import com.none.erp.pricing.domain.exception.PricingExceptions;
import com.none.erp.pricing.domain.model.PricingModels.PriceItem;
import com.none.erp.pricing.domain.repository.PricingRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Single responsibility: resolves the applicable price for a cart (price-list lookup and
 * "our price" resolution). Owns customer-group price-list/discount lookup, per-line
 * applicable price-item resolution (tier, validity and precedence rules applied by the
 * repository), and the gross/subtotal/group-discount arithmetic built on top of those
 * prices. Knows nothing about promotions or persistence of price lists.
 */
@Service
public class PriceResolutionService {

    private final PricingRepository repository;

    public PriceResolutionService(PricingRepository repository) {
        this.repository = repository;
    }

    Long findGroupPriceList(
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

    BigDecimal findGroupDiscount(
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

    List<PriceItem> loadApplicableItems(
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

    BigDecimal calculateSubtotal(
            List<PricingDto.CalculateLine> lines,
            List<PriceItem> items) {
        BigDecimal subtotal = BigDecimal.ZERO.setScale(2, java.math.RoundingMode.HALF_UP);
        for (int index = 0; index < lines.size(); index++) {
            BigDecimal quantity = PricingMath.scaleQuantity(lines.get(index).quantity());
            subtotal = subtotal.add(PricingMath.money(items.get(index).price().multiply(quantity)));
        }
        return PricingMath.money(subtotal);
    }

    BigDecimal calculateGroupDiscount(BigDecimal gross, BigDecimal groupDiscount) {
        return PricingMath.money(
                PricingMath.percentOf(gross, groupDiscount));
    }
}
