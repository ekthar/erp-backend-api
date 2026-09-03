-- Item 44: product module schema enhancements for weigh-scale (POS) products.
-- weigh_in_product flags products sold by measured weight; weigh_in_product_id optionally links
-- the weighed line to its price/weight reference product in the same organization.
-- NOTE on tax_category: it is intentionally NOT duplicated here. Tax categories are owned by
-- the Tax module and products already reference them via products.tax_category_id
-- (see V515__link_products_to_tax_category_and_seed_recalculate.sql), which the Product API
-- now also surfaces as taxCategoryId. Ownership stays with tax_categories.
ALTER TABLE products ADD COLUMN IF NOT EXISTS weigh_in_product BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE products ADD COLUMN IF NOT EXISTS weigh_in_product_id BIGINT;

CREATE INDEX IF NOT EXISTS idx_products_weigh_in_product ON products(organization_id, weigh_in_product);
