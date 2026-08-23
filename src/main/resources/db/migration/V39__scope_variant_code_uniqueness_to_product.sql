ALTER TABLE product_variants
    DROP CONSTRAINT IF EXISTS uk_product_variants_code;

ALTER TABLE product_variants
    ADD CONSTRAINT uk_product_variants_product_code
        UNIQUE (product_id, variant_code);
