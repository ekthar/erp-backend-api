package com.none.erp.pricing.domain.repository;

import com.none.erp.pricing.domain.model.PricingModels.PriceItem;
import com.none.erp.pricing.domain.model.PricingModels.PriceList;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface PricingRepository {
    boolean priceListCodeExists(Long organizationId, String code, Long excludingId);
    boolean storeBelongsToOrganization(Long organizationId, Long storeId);
    PriceList createPriceList(PriceList priceList);
    Optional<PriceList> findPriceList(Long organizationId, Long id);
    List<PriceList> findPriceLists(Long organizationId, int limit, int offset);
    long countPriceLists(Long organizationId);
    Optional<PriceList> updatePriceList(PriceList priceList, Long expectedVersion);
    boolean itemScopeExists(Long organizationId, Long priceListId, Long productId, Long productVariantId, Long productUnitId, Long productBatchId, BigDecimal minQty, Long excludingId);
    PriceItem createItem(Long organizationId, PriceItem item);
    Optional<PriceItem> updateItem(Long organizationId, PriceItem item, Long expectedVersion);
    Optional<Long> findCustomerGroupPriceList(Long organizationId, Long customerGroupId);
    Optional<BigDecimal> findCustomerGroupDiscount(Long organizationId, Long customerGroupId);
    Optional<PriceItem> findApplicableItem(Long organizationId, Long storeId, Long productId, Long productVariantId, Long productUnitId, Long productBatchId, BigDecimal quantity, OffsetDateTime at, Long customerGroupPriceListId);
    Optional<PriceList> findByStoreAndId(Long organizationId, Long storeId, Long id);
    Optional<ProductClassification> findProductClassification(Long organizationId, Long productId);
    boolean productVariantBelongsToProduct(Long organizationId, Long productId, Long variantId);
    boolean productBatchBelongsToProduct(Long organizationId, Long productId, Long batchId);
    record ProductClassification(Long categoryId, Long brandId) {}
}
