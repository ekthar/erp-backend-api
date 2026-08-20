package com.ruledbooks.erp.image.domain.repository;

import com.ruledbooks.erp.image.domain.model.ProductImage;

import java.util.List;
import java.util.Optional;

public interface ProductImageRepository {

    boolean productExists(Long productId, Long organizationId);

    Optional<ProductImage> findById(Long id, Long organizationId);

    List<ProductImage> findByProductId(Long productId, Long organizationId);

    ProductImage create(ProductImage image, Long organizationId);

    Optional<ProductImage> updateMetadata(
            ProductImage image,
            Long organizationId,
            Long expectedVersion
    );

    boolean delete(Long id, Long organizationId, Long expectedVersion);

    void demotePrimary(Long productId, Long organizationId);
}
