package com.none.erp.pricing.domain.repository;

import com.none.erp.pricing.domain.model.PromotionModels.Promotion;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface PromotionRepository {

    boolean codeExists(Long organizationId, String code, Long excludingId);

    Promotion create(Promotion promotion);

    Optional<Promotion> findById(Long organizationId, Long id);

    List<Promotion> findAll(Long organizationId, int limit, int offset);

    long count(Long organizationId);

    List<Promotion> findActive(Long organizationId, OffsetDateTime at);

    /**
     * Active promotions applicable to a store: org-wide promotions (store_id null) plus
     * promotions scoped to the given store.
     */
    List<Promotion> findActive(Long organizationId, Long storeId, OffsetDateTime at);

    Optional<Promotion> update(Promotion promotion, Long expectedVersion);

    /**
     * Atomically reserves one promotion redemption when the configured usage limit allows it.
     */
    boolean reserveRedemption(Long organizationId, Long promotionId);
}
