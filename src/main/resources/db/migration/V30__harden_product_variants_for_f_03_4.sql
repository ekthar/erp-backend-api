ALTER TABLE product_variants
    ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE product_variants
    ADD CONSTRAINT chk_product_variants_code_not_blank
        CHECK (length(btrim(variant_code)) > 0);

ALTER TABLE product_variants
    ADD CONSTRAINT chk_product_variants_name_not_blank
        CHECK (length(btrim(name)) > 0);

CREATE INDEX IF NOT EXISTS idx_product_variants_product_active
    ON product_variants (product_id, is_active);
