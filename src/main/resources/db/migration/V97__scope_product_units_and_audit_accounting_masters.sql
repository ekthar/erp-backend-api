-- Product variants are also organization-scoped. Existing rows inherit the product tenant.
ALTER TABLE product_variants ADD COLUMN IF NOT EXISTS organization_id BIGINT;
UPDATE product_variants pv
SET organization_id = p.organization_id
FROM products p
WHERE p.id = pv.product_id
  AND pv.organization_id IS NULL;
ALTER TABLE product_variants ALTER COLUMN organization_id SET NOT NULL;
ALTER TABLE product_variants
    ADD CONSTRAINT fk_product_variants_organization
    FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT;
CREATE INDEX IF NOT EXISTS idx_product_variants_organization_id
    ON product_variants (organization_id);
CREATE INDEX IF NOT EXISTS idx_product_variants_org_product
    ON product_variants (organization_id, product_id);

-- Product units are tenant-owned through their product catalog. Backfill existing rows
-- before enforcing the non-null organization invariant.
ALTER TABLE product_units ADD COLUMN IF NOT EXISTS organization_id BIGINT;
UPDATE product_units pu
SET organization_id = p.organization_id
FROM products p
WHERE p.id = pu.product_id
  AND pu.organization_id IS NULL;
ALTER TABLE product_units ALTER COLUMN organization_id SET NOT NULL;
ALTER TABLE product_units
    ADD CONSTRAINT fk_product_units_organization
    FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT;
CREATE INDEX IF NOT EXISTS idx_product_units_organization_id
    ON product_units (organization_id);
CREATE INDEX IF NOT EXISTS idx_product_units_org_product
    ON product_units (organization_id, product_id);

-- Accounting catalog masters use the same nullable audit-user convention as the
-- product/catalog masters. Existing rows are attributed to the seeded system user.
ALTER TABLE account_groups ADD COLUMN IF NOT EXISTS created_by BIGINT;
ALTER TABLE account_groups ADD COLUMN IF NOT EXISTS updated_by BIGINT;
UPDATE account_groups SET created_by = 1 WHERE created_by IS NULL;
ALTER TABLE account_groups ADD CONSTRAINT fk_account_groups_created_by FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE SET NULL;
ALTER TABLE account_groups ADD CONSTRAINT fk_account_groups_updated_by FOREIGN KEY (updated_by) REFERENCES users(id) ON DELETE SET NULL;

ALTER TABLE accounts ADD COLUMN IF NOT EXISTS created_by BIGINT;
ALTER TABLE accounts ADD COLUMN IF NOT EXISTS updated_by BIGINT;
UPDATE accounts SET created_by = 1 WHERE created_by IS NULL;
ALTER TABLE accounts ADD CONSTRAINT fk_accounts_created_by FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE SET NULL;
ALTER TABLE accounts ADD CONSTRAINT fk_accounts_updated_by FOREIGN KEY (updated_by) REFERENCES users(id) ON DELETE SET NULL;

ALTER TABLE cost_centers ADD COLUMN IF NOT EXISTS created_by BIGINT;
ALTER TABLE cost_centers ADD COLUMN IF NOT EXISTS updated_by BIGINT;
UPDATE cost_centers SET created_by = 1 WHERE created_by IS NULL;
ALTER TABLE cost_centers ADD CONSTRAINT fk_cost_centers_created_by FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE SET NULL;
ALTER TABLE cost_centers ADD CONSTRAINT fk_cost_centers_updated_by FOREIGN KEY (updated_by) REFERENCES users(id) ON DELETE SET NULL;
