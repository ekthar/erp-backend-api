-- Item 49: supplier master-data foundations.
-- Optimistic-locking version column for the suppliers extension table (parties base rows are
-- lock-guarded through the same expectedVersion).
ALTER TABLE suppliers ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'ck_suppliers_version_nonnegative'
    ) THEN
        ALTER TABLE suppliers
            ADD CONSTRAINT ck_suppliers_version_nonnegative CHECK (version >= 0);
    END IF;
END $$;

-- Full CRUD permission set for the Suppliers module, mirroring the Customers module.
INSERT INTO permissions (code, module, description)
VALUES
    ('suppliers:access', 'SUPPLIERS', 'List suppliers'),
    ('suppliers:create', 'SUPPLIERS', 'Create suppliers'),
    ('suppliers:read', 'SUPPLIERS', 'Read supplier details'),
    ('suppliers:update', 'SUPPLIERS', 'Update supplier details'),
    ('suppliers:activate', 'SUPPLIERS', 'Activate suppliers'),
    ('suppliers:deactivate', 'SUPPLIERS', 'Deactivate suppliers')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id, data_scope_id)
SELECT r.id, p.id, 2
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.code IN (
      'suppliers:access',
      'suppliers:create',
      'suppliers:read',
      'suppliers:update',
      'suppliers:activate',
      'suppliers:deactivate'
  )
ON CONFLICT (role_id, permission_id) DO NOTHING;
