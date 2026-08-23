CREATE UNIQUE INDEX IF NOT EXISTS uk_product_images_single_primary
    ON product_images (product_id)
    WHERE is_primary;
