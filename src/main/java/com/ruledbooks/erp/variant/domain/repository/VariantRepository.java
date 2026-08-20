package com.ruledbooks.erp.variant.domain.repository;

import com.ruledbooks.erp.variant.domain.model.Variant;

import java.util.List;
import java.util.Optional;

public interface VariantRepository {

    Optional<Variant> findById(Long id, Long organizationId);

    List<Variant> findAllByProductId(
            Long productId,
            Long organizationId,
            int limit,
            int offset
    );

    long countByProductId(Long productId, Long organizationId);

    boolean productExists(Long productId, Long organizationId);

    boolean existsByCodeAndProductId(String variantCode, Long productId);

    Variant create(Variant variant, String attributesJson);

    Optional<Variant> update(
            Variant variant,
            Long organizationId,
            Long expectedVersion,
            String attributesJson
    );
}
