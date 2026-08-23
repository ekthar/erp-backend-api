-- F-03.1 Product Catalog hardening.
-- Applied as a forward migration during integration because V20 is already
-- reserved by the payment-method permission seed on main.
-- SKU uniqueness remains global because V1__init_schema.sql defines uk_products_sku
-- as a global constraint. Change only after the product owner confirms tenant scope.

ALTER TABLE products
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE products
    ADD CONSTRAINT ck_products_version_nonnegative CHECK (version >= 0);

ALTER TABLE products
    ADD CONSTRAINT ck_products_sku_not_blank CHECK (btrim(sku) <> '');

ALTER TABLE products
    ADD CONSTRAINT ck_products_name_not_blank CHECK (btrim(name) <> '');

ALTER TABLE products
    ADD CONSTRAINT ck_products_product_type_not_blank CHECK (btrim(product_type) <> '');

CREATE INDEX idx_products_org_active_id
    ON products (organization_id, is_active, id DESC);

CREATE INDEX idx_products_org_lower_name
    ON products (organization_id, lower(name));
