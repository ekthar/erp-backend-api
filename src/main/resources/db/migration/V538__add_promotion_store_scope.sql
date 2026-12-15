-- Item 38: store-level promotions.
-- A NULL store_id keeps the previous behavior (organization-wide promotion); a non-null
-- store_id scopes the promotion to that store. The pricing engine applies org-wide
-- promotions alongside the requesting store's own promotions.
ALTER TABLE promotions ADD COLUMN IF NOT EXISTS store_id BIGINT;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'fk_promotions_store'
    ) THEN
        ALTER TABLE promotions
            ADD CONSTRAINT fk_promotions_store
            FOREIGN KEY (store_id) REFERENCES stores(id) ON DELETE RESTRICT;
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_promotions_org_store_active
    ON promotions(organization_id, store_id, is_active);
