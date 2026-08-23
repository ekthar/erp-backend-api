ALTER TABLE product_batches
    ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE product_batches
    ADD CONSTRAINT chk_product_batches_dates
        CHECK (expiry_date IS NULL OR manufacture_date IS NULL OR expiry_date >= manufacture_date);