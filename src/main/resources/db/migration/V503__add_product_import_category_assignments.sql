-- Forward-only hardening for category-aware product import previews.
ALTER TABLE product_import_batches
    ADD COLUMN preview_version BIGINT NOT NULL DEFAULT 0
        CHECK (preview_version >= 0);

ALTER TABLE product_import_rows
    ADD COLUMN classification_category_id BIGINT,
    ADD COLUMN category_id BIGINT,
    ADD COLUMN category_code VARCHAR(40),
    ADD COLUMN category_name VARCHAR(120),
    ADD COLUMN subcategory_id BIGINT,
    ADD COLUMN subcategory_code VARCHAR(40),
    ADD COLUMN subcategory_name VARCHAR(120),
    ADD COLUMN category_status VARCHAR(40) NOT NULL DEFAULT 'MISSING'
        CHECK (category_status IN ('ASSIGNED', 'MISSING', 'AMBIGUOUS', 'INVALID_PARENT', 'INACTIVE', 'NOT_FOUND'));

CREATE INDEX idx_product_import_rows_category_status
    ON product_import_rows (import_batch_id, category_status);
