package com.ruledbooks.erp.pricing.domain.repository;

import com.ruledbooks.erp.pricing.domain.model.PromotionModels.Promotion;

import java.util.List;
import java.time.OffsetDateTime;
import java.util.Optional;

public interface PromotionRepository {
    boolean codeExists(Long organizationId, String code, Long excludingId);
    Promotion create(Promotion promotion);
    Optional<Promotion> findById(Long organizationId, Long id);
    List<Promotion> findAll(Long organizationId, int limit, int offset);
    long count(Long organizationId);
    List<Promotion> findActive(Long organizationId, OffsetDateTime at);
    Optional<Promotion> update(Promotion promotion, Long expectedVersion);
}
