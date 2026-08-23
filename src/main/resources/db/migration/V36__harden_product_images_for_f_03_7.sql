ALTER TABLE product_images
    ADD COLUMN IF NOT EXISTS object_key VARCHAR(500),
    ADD COLUMN IF NOT EXISTS content_type VARCHAR(100),
    ADD COLUMN IF NOT EXISTS file_size_bytes BIGINT,
    ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE product_images
    ADD CONSTRAINT chk_product_images_file_size_nonnegative
        CHECK (file_size_bytes IS NULL OR file_size_bytes >= 0);

CREATE INDEX IF NOT EXISTS idx_product_images_product_order
    ON product_images (product_id, display_order);
