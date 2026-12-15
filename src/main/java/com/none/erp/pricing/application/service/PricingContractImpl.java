package com.none.erp.pricing.application.service;

import com.none.erp.pricing.contract.PricingContract;
import com.none.erp.pricing.domain.exception.PricingExceptions;
import com.none.erp.pricing.domain.model.PricingModels.PriceItem;
import com.none.erp.pricing.domain.repository.PricingRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;

/**
 * Default implementation of the cross-module pricing contract. Uses the same
 * price-list resolution rules as PricingService.calculate: store price lists
 * take precedence over organization-wide lists, the customer-group price list
 * is considered, the most specific item (variant over product, higher min
 * quantity) wins, and the customer-group discount is applied on top.
 */
@Service
public class PricingContractImpl implements PricingContract {

    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");

    private final PricingRepository repository;

    public PricingContractImpl(PricingRepository repository) {
        this.repository = repository;
    }

    @Override
    public ResolvedPrice resolveUnitPrice(ResolvePriceRequest request) {
        if (request.quantity() == null || request.quantity().signum() <= 0) {
            throw new PricingExceptions.Conflict("Quantity must be positive for price resolution");
        }
        OffsetDateTime at = request.at() == null ? OffsetDateTime.now() : request.at();

        Long groupPriceListId = request.customerGroupId() == null
                ? null
                : repository.findCustomerGroupPriceList(request.organizationId(), request.customerGroupId())
                        .orElse(null);
        BigDecimal groupDiscount = request.customerGroupId() == null
                ? null
                : repository.findCustomerGroupDiscount(request.organizationId(), request.customerGroupId())
                        .orElse(null);

        PriceItem item = repository.findApplicableItem(
                        request.organizationId(),
                        request.storeId(),
                        request.productId(),
                        request.productVariantId(),
                        request.productUnitId(),
                        null,
                        request.quantity(),
                        at,
                        groupPriceListId)
                .orElseThrow(() -> new PricingExceptions.Conflict(
                        "No applicable price for product " + request.productId()
                                + " in store " + request.storeId()));

        BigDecimal effectiveUnitPrice = groupDiscount == null
                ? item.price()
                : item.price().subtract(
                        item.price().multiply(groupDiscount).divide(ONE_HUNDRED, 2, RoundingMode.HALF_UP))
                        .setScale(2, RoundingMode.HALF_UP);

        return new ResolvedPrice(
                item.priceListId(),
                item.productId(),
                item.productVariantId(),
                item.productUnitId(),
                item.price(),
                groupDiscount,
                effectiveUnitPrice,
                OffsetDateTime.now());
    }
}
