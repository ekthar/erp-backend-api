ALTER TABLE stock_adjustments
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE stock_transfers
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE stock_adjustments
    ADD CONSTRAINT chk_stock_adjustments_version_non_negative
        CHECK (version >= 0);

ALTER TABLE stock_transfers
    ADD CONSTRAINT chk_stock_transfers_version_non_negative
        CHECK (version >= 0);
