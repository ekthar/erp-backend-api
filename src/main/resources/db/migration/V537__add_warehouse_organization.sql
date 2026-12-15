-- Item 47: scope warehouses to an organization.
-- Warehouses were previously reachable only through their store; the column below makes the
-- ownership explicit and queryable. It stays nullable so pre-existing rows and writers that
-- only know the store keep working; new code should populate it from the store's organization.
ALTER TABLE warehouses ADD COLUMN IF NOT EXISTS organization_id BIGINT;

UPDATE warehouses w
SET organization_id = s.organization_id
FROM stores s
WHERE s.id = w.store_id
  AND w.organization_id IS NULL;

CREATE INDEX IF NOT EXISTS idx_warehouses_organization_id ON warehouses(organization_id);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'fk_warehouses_organization'
    ) THEN
        ALTER TABLE warehouses
            ADD CONSTRAINT fk_warehouses_organization
            FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT;
    END IF;
END $$;
