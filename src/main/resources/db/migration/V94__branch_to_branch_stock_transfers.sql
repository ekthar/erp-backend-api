-- =============================================================================
-- V88: Branch-to-branch stock transfers
-- =============================================================================
-- Allows stock transfers between warehouses of DIFFERENT stores (branches)
-- within the same organization:
--   * stock_transfers.store_id        = originating (source) branch
--   * stock_transfers.to_store_id     = destination branch (new)
-- Legacy rows were same-store transfers, so they are backfilled with
-- to_store_id = store_id. Legacy clients that omit toStoreId in the create
-- request keep the previous intra-branch behavior.
-- =============================================================================

ALTER TABLE stock_transfers ADD COLUMN IF NOT EXISTS to_store_id BIGINT;

UPDATE stock_transfers SET to_store_id = store_id WHERE to_store_id IS NULL;

ALTER TABLE stock_transfers ALTER COLUMN to_store_id SET NOT NULL;

ALTER TABLE stock_transfers
    ADD CONSTRAINT fk_stock_transfers_to_store
    FOREIGN KEY (to_store_id) REFERENCES stores(id);

CREATE INDEX IF NOT EXISTS idx_stock_transfers_to_store ON stock_transfers(to_store_id);
