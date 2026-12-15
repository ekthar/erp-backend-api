package com.none.erp.sale.domain.repository;

/**
 * Persistence port for sale pricing snapshots. A snapshot captures the quoted pricing of a sale
 * as JSON at capture time; re-capturing for the same sale upserts over the previous snapshot.
 */
public interface SalePricingSnapshotRepository {

    /**
     * Inserts the pricing snapshot for a sale, or updates the stored quote when the sale already
     * has a snapshot (unique on {@code sale_id}).
     */
    void upsertSnapshot(Long organizationId, Long saleId, String pricingEngineVersion, String quoteJson);
}
