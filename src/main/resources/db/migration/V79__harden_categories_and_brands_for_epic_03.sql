ALTER TABLE product_categories
    ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE brands
    ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE product_categories
    ADD CONSTRAINT chk_product_categories_code_not_blank CHECK (length(btrim(code)) > 0);
ALTER TABLE product_categories
    ADD CONSTRAINT chk_product_categories_name_not_blank CHECK (length(btrim(name)) > 0);
ALTER TABLE brands
    ADD CONSTRAINT chk_brands_name_not_blank CHECK (length(btrim(name)) > 0);

CREATE INDEX IF NOT EXISTS idx_product_categories_org_name ON product_categories (organization_id, lower(name));
CREATE INDEX IF NOT EXISTS idx_product_categories_org_parent ON product_categories (organization_id, parent_id);
CREATE INDEX IF NOT EXISTS idx_brands_org_name ON brands (organization_id, lower(name));
