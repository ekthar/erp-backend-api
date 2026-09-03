package com.none.erp.barcode.domain.repository;

import com.none.erp.barcode.domain.model.Barcode;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface BarcodeRepository {

    boolean productExists(Long productId, Long organizationId);

    Optional<ProductSummary> findProductSummary(Long productId, Long organizationId);

    record ProductSummary(String sku, String name) {
    }

    /**
     * Shelf pricing for label printing: the highest batch MRP and the lowest currently active
     * price-list price ("our price"). Either leg may be absent when no batches or no active
     * prices exist; callers fall back accordingly.
     */
    Optional<PricingSummary> findPricingSummary(Long productId, Long organizationId);

    record PricingSummary(BigDecimal mrp, BigDecimal ourPrice) {
    }

    Optional<String> findOrganizationName(Long organizationId);

    Optional<BarcodeLabelConfig> findLabelConfig(Long organizationId);

    record BarcodeLabelConfig(String labelSize, boolean showOrganizationName,
                              boolean showMrp, boolean showPrice) {
    }

    void saveLabelConfig(Long organizationId, String labelSize, boolean showOrganizationName,
                         boolean showMrp, boolean showPrice);

    Optional<Barcode> findByIdAndOrganizationId(Long id, Long organizationId);

    List<Barcode> findByProductId(Long productId, Long organizationId);

    List<Barcode> findAllByOrganizationId(Long organizationId);

    Optional<Barcode> findByProductIdAndKind(
            Long productId,
            Long organizationId,
            String kind
    );

    Optional<Barcode> findByValueAndOrganizationId(
            String barcode,
            Long organizationId
    );

    boolean existsByValue(String barcode);

    List<String> findExistingValues(Collection<String> candidateBarcodes);

    String nextAutoBarcode();

    Barcode create(
            Long productId,
            String barcode,
            String kind,
            String barcodeType,
            boolean primary,
            OffsetDateTime createdAt
    );

    Optional<Barcode> updateManual(
            Long productId,
            Long organizationId,
            String barcode,
            Long expectedVersion,
            OffsetDateTime updatedAt
    );

    boolean deleteManual(
            Long productId,
            Long organizationId,
            Long expectedVersion
    );
}
