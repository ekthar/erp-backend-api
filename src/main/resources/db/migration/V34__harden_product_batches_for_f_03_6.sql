ALTER TABLE product_batches
    ADD CONSTRAINT chk_product_batches_no_not_blank
        CHECK (length(btrim(batch_no)) > 0);

ALTER TABLE product_batches
    ADD CONSTRAINT chk_product_batches_cost_nonnegative
        CHECK (cost_price >= 0);

ALTER TABLE product_batches
    ADD CONSTRAINT chk_product_batches_mrp_nonnegative
        CHECK (mrp >= 0);

CREATE INDEX IF NOT EXISTS idx_product_batches_product_expiry
    ON product_batches (product_id, expiry_date);
