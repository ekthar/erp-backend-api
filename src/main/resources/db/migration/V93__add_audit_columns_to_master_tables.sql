-- =============================================================================
-- V87: Add created_by / updated_by audit columns to master tables
-- =============================================================================
-- Adds nullable created_by / updated_by BIGINT columns to master tables and
-- wires FKs to users(id) ON DELETE SET NULL.
--
-- Design decisions:
--  * Columns are NULLABLE by design: system/background inserts may have no
--    current user, and ON DELETE SET NULL requires nullability.
--  * Existing rows are backfilled with created_by = 1 (seeded superadmin from
--    V4); updated_by is left NULL (row was never "updated" by anyone yet).
--  * Constraint names are kept unique and well under Postgres' 63-char limit.
--  * Forward-only migration. Tables that already carry these columns
--    (registers, addresses, stock_adjustments) are intentionally excluded.
-- =============================================================================

-- -----------------------------------------------------------------------------
-- organizations
-- (Circular users -> organizations reference is fine because columns are nullable.)
-- -----------------------------------------------------------------------------
ALTER TABLE organizations ADD COLUMN IF NOT EXISTS created_by BIGINT;
ALTER TABLE organizations ADD COLUMN IF NOT EXISTS updated_by BIGINT;
UPDATE organizations SET created_by = 1 WHERE created_by IS NULL;
ALTER TABLE organizations ADD CONSTRAINT fk_organizations_created_by FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE SET NULL;
ALTER TABLE organizations ADD CONSTRAINT fk_organizations_updated_by FOREIGN KEY (updated_by) REFERENCES users(id) ON DELETE SET NULL;

-- -----------------------------------------------------------------------------
-- products
-- -----------------------------------------------------------------------------
ALTER TABLE products ADD COLUMN IF NOT EXISTS created_by BIGINT;
ALTER TABLE products ADD COLUMN IF NOT EXISTS updated_by BIGINT;
UPDATE products SET created_by = 1 WHERE created_by IS NULL;
ALTER TABLE products ADD CONSTRAINT fk_products_created_by FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE SET NULL;
ALTER TABLE products ADD CONSTRAINT fk_products_updated_by FOREIGN KEY (updated_by) REFERENCES users(id) ON DELETE SET NULL;

-- -----------------------------------------------------------------------------
-- product_variants
-- -----------------------------------------------------------------------------
ALTER TABLE product_variants ADD COLUMN IF NOT EXISTS created_by BIGINT;
ALTER TABLE product_variants ADD COLUMN IF NOT EXISTS updated_by BIGINT;
UPDATE product_variants SET created_by = 1 WHERE created_by IS NULL;
ALTER TABLE product_variants ADD CONSTRAINT fk_product_variants_created_by FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE SET NULL;
ALTER TABLE product_variants ADD CONSTRAINT fk_product_variants_updated_by FOREIGN KEY (updated_by) REFERENCES users(id) ON DELETE SET NULL;

-- -----------------------------------------------------------------------------
-- brands
-- -----------------------------------------------------------------------------
ALTER TABLE brands ADD COLUMN IF NOT EXISTS created_by BIGINT;
ALTER TABLE brands ADD COLUMN IF NOT EXISTS updated_by BIGINT;
UPDATE brands SET created_by = 1 WHERE created_by IS NULL;
ALTER TABLE brands ADD CONSTRAINT fk_brands_created_by FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE SET NULL;
ALTER TABLE brands ADD CONSTRAINT fk_brands_updated_by FOREIGN KEY (updated_by) REFERENCES users(id) ON DELETE SET NULL;

-- -----------------------------------------------------------------------------
-- units
-- -----------------------------------------------------------------------------
ALTER TABLE units ADD COLUMN IF NOT EXISTS created_by BIGINT;
ALTER TABLE units ADD COLUMN IF NOT EXISTS updated_by BIGINT;
UPDATE units SET created_by = 1 WHERE created_by IS NULL;
ALTER TABLE units ADD CONSTRAINT fk_units_created_by FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE SET NULL;
ALTER TABLE units ADD CONSTRAINT fk_units_updated_by FOREIGN KEY (updated_by) REFERENCES users(id) ON DELETE SET NULL;

-- -----------------------------------------------------------------------------
-- product_categories
-- -----------------------------------------------------------------------------
ALTER TABLE product_categories ADD COLUMN IF NOT EXISTS created_by BIGINT;
ALTER TABLE product_categories ADD COLUMN IF NOT EXISTS updated_by BIGINT;
UPDATE product_categories SET created_by = 1 WHERE created_by IS NULL;
ALTER TABLE product_categories ADD CONSTRAINT fk_product_categories_created_by FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE SET NULL;
ALTER TABLE product_categories ADD CONSTRAINT fk_product_categories_updated_by FOREIGN KEY (updated_by) REFERENCES users(id) ON DELETE SET NULL;

-- -----------------------------------------------------------------------------
-- product_units
-- -----------------------------------------------------------------------------
ALTER TABLE product_units ADD COLUMN IF NOT EXISTS created_by BIGINT;
ALTER TABLE product_units ADD COLUMN IF NOT EXISTS updated_by BIGINT;
UPDATE product_units SET created_by = 1 WHERE created_by IS NULL;
ALTER TABLE product_units ADD CONSTRAINT fk_product_units_created_by FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE SET NULL;
ALTER TABLE product_units ADD CONSTRAINT fk_product_units_updated_by FOREIGN KEY (updated_by) REFERENCES users(id) ON DELETE SET NULL;

-- -----------------------------------------------------------------------------
-- warehouses
-- -----------------------------------------------------------------------------
ALTER TABLE warehouses ADD COLUMN IF NOT EXISTS created_by BIGINT;
ALTER TABLE warehouses ADD COLUMN IF NOT EXISTS updated_by BIGINT;
UPDATE warehouses SET created_by = 1 WHERE created_by IS NULL;
ALTER TABLE warehouses ADD CONSTRAINT fk_warehouses_created_by FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE SET NULL;
ALTER TABLE warehouses ADD CONSTRAINT fk_warehouses_updated_by FOREIGN KEY (updated_by) REFERENCES users(id) ON DELETE SET NULL;

-- -----------------------------------------------------------------------------
-- warehouse_locations
-- -----------------------------------------------------------------------------
ALTER TABLE warehouse_locations ADD COLUMN IF NOT EXISTS created_by BIGINT;
ALTER TABLE warehouse_locations ADD COLUMN IF NOT EXISTS updated_by BIGINT;
UPDATE warehouse_locations SET created_by = 1 WHERE created_by IS NULL;
ALTER TABLE warehouse_locations ADD CONSTRAINT fk_wh_locations_created_by FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE SET NULL;
ALTER TABLE warehouse_locations ADD CONSTRAINT fk_wh_locations_updated_by FOREIGN KEY (updated_by) REFERENCES users(id) ON DELETE SET NULL;

-- -----------------------------------------------------------------------------
-- parties
-- -----------------------------------------------------------------------------
ALTER TABLE parties ADD COLUMN IF NOT EXISTS created_by BIGINT;
ALTER TABLE parties ADD COLUMN IF NOT EXISTS updated_by BIGINT;
UPDATE parties SET created_by = 1 WHERE created_by IS NULL;
ALTER TABLE parties ADD CONSTRAINT fk_parties_created_by FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE SET NULL;
ALTER TABLE parties ADD CONSTRAINT fk_parties_updated_by FOREIGN KEY (updated_by) REFERENCES users(id) ON DELETE SET NULL;

-- -----------------------------------------------------------------------------
-- customer_groups
-- -----------------------------------------------------------------------------
ALTER TABLE customer_groups ADD COLUMN IF NOT EXISTS created_by BIGINT;
ALTER TABLE customer_groups ADD COLUMN IF NOT EXISTS updated_by BIGINT;
UPDATE customer_groups SET created_by = 1 WHERE created_by IS NULL;
ALTER TABLE customer_groups ADD CONSTRAINT fk_customer_groups_created_by FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE SET NULL;
ALTER TABLE customer_groups ADD CONSTRAINT fk_customer_groups_updated_by FOREIGN KEY (updated_by) REFERENCES users(id) ON DELETE SET NULL;

-- -----------------------------------------------------------------------------
-- price_lists
-- -----------------------------------------------------------------------------
ALTER TABLE price_lists ADD COLUMN IF NOT EXISTS created_by BIGINT;
ALTER TABLE price_lists ADD COLUMN IF NOT EXISTS updated_by BIGINT;
UPDATE price_lists SET created_by = 1 WHERE created_by IS NULL;
ALTER TABLE price_lists ADD CONSTRAINT fk_price_lists_created_by FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE SET NULL;
ALTER TABLE price_lists ADD CONSTRAINT fk_price_lists_updated_by FOREIGN KEY (updated_by) REFERENCES users(id) ON DELETE SET NULL;

-- -----------------------------------------------------------------------------
-- payment_methods
-- -----------------------------------------------------------------------------
ALTER TABLE payment_methods ADD COLUMN IF NOT EXISTS created_by BIGINT;
ALTER TABLE payment_methods ADD COLUMN IF NOT EXISTS updated_by BIGINT;
UPDATE payment_methods SET created_by = 1 WHERE created_by IS NULL;
ALTER TABLE payment_methods ADD CONSTRAINT fk_payment_methods_created_by FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE SET NULL;
ALTER TABLE payment_methods ADD CONSTRAINT fk_payment_methods_updated_by FOREIGN KEY (updated_by) REFERENCES users(id) ON DELETE SET NULL;

-- -----------------------------------------------------------------------------
-- tax_categories
-- -----------------------------------------------------------------------------
ALTER TABLE tax_categories ADD COLUMN IF NOT EXISTS created_by BIGINT;
ALTER TABLE tax_categories ADD COLUMN IF NOT EXISTS updated_by BIGINT;
UPDATE tax_categories SET created_by = 1 WHERE created_by IS NULL;
ALTER TABLE tax_categories ADD CONSTRAINT fk_tax_categories_created_by FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE SET NULL;
ALTER TABLE tax_categories ADD CONSTRAINT fk_tax_categories_updated_by FOREIGN KEY (updated_by) REFERENCES users(id) ON DELETE SET NULL;

-- -----------------------------------------------------------------------------
-- tax_rates
-- -----------------------------------------------------------------------------
ALTER TABLE tax_rates ADD COLUMN IF NOT EXISTS created_by BIGINT;
ALTER TABLE tax_rates ADD COLUMN IF NOT EXISTS updated_by BIGINT;
UPDATE tax_rates SET created_by = 1 WHERE created_by IS NULL;
ALTER TABLE tax_rates ADD CONSTRAINT fk_tax_rates_created_by FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE SET NULL;
ALTER TABLE tax_rates ADD CONSTRAINT fk_tax_rates_updated_by FOREIGN KEY (updated_by) REFERENCES users(id) ON DELETE SET NULL;

-- -----------------------------------------------------------------------------
-- promotions
-- -----------------------------------------------------------------------------
ALTER TABLE promotions ADD COLUMN IF NOT EXISTS created_by BIGINT;
ALTER TABLE promotions ADD COLUMN IF NOT EXISTS updated_by BIGINT;
UPDATE promotions SET created_by = 1 WHERE created_by IS NULL;
ALTER TABLE promotions ADD CONSTRAINT fk_promotions_created_by FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE SET NULL;
ALTER TABLE promotions ADD CONSTRAINT fk_promotions_updated_by FOREIGN KEY (updated_by) REFERENCES users(id) ON DELETE SET NULL;

-- -----------------------------------------------------------------------------
-- coupons
-- -----------------------------------------------------------------------------
ALTER TABLE coupons ADD COLUMN IF NOT EXISTS created_by BIGINT;
ALTER TABLE coupons ADD COLUMN IF NOT EXISTS updated_by BIGINT;
UPDATE coupons SET created_by = 1 WHERE created_by IS NULL;
ALTER TABLE coupons ADD CONSTRAINT fk_coupons_created_by FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE SET NULL;
ALTER TABLE coupons ADD CONSTRAINT fk_coupons_updated_by FOREIGN KEY (updated_by) REFERENCES users(id) ON DELETE SET NULL;

-- -----------------------------------------------------------------------------
-- stores
-- -----------------------------------------------------------------------------
ALTER TABLE stores ADD COLUMN IF NOT EXISTS created_by BIGINT;
ALTER TABLE stores ADD COLUMN IF NOT EXISTS updated_by BIGINT;
UPDATE stores SET created_by = 1 WHERE created_by IS NULL;
ALTER TABLE stores ADD CONSTRAINT fk_stores_created_by FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE SET NULL;
ALTER TABLE stores ADD CONSTRAINT fk_stores_updated_by FOREIGN KEY (updated_by) REFERENCES users(id) ON DELETE SET NULL;

-- -----------------------------------------------------------------------------
-- gst_registrations
-- -----------------------------------------------------------------------------
ALTER TABLE gst_registrations ADD COLUMN IF NOT EXISTS created_by BIGINT;
ALTER TABLE gst_registrations ADD COLUMN IF NOT EXISTS updated_by BIGINT;
UPDATE gst_registrations SET created_by = 1 WHERE created_by IS NULL;
ALTER TABLE gst_registrations ADD CONSTRAINT fk_gst_registrations_created_by FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE SET NULL;
ALTER TABLE gst_registrations ADD CONSTRAINT fk_gst_registrations_updated_by FOREIGN KEY (updated_by) REFERENCES users(id) ON DELETE SET NULL;
