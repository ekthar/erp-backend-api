-- Add optimistic-locking version column so the product_units module can reuse the
-- same version+1 WHERE version=expected update pattern used by variants/batches.
ALTER TABLE product_units
    ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

-- Positive conversion factor guard at the database level.
ALTER TABLE product_units
    ADD CONSTRAINT chk_product_units_conversion_factor_positive
        CHECK (conversion_factor > 0);

-- Enforce a single base unit per product at the database level.
CREATE UNIQUE INDEX IF NOT EXISTS uk_product_units_single_base
    ON product_units (product_id)
    WHERE is_base;
