-- =============================================================================
-- V565: Seed the GSTR toolkit permissions (read + manage) for the TAX module.
--  - tax:gstr:read    -> computed GSTR-1 / GSTR-3B exports and 2B reconciliation views
--  - tax:gstr:manage  -> GSTR-2B import and reconciliation runs
-- Mirrors the V542/V555 seeding pattern: SUPERADMIN without a data scope,
-- ORGADMIN with data_scope_id 2 (organization scope).
-- =============================================================================

-- 1. Insert the permission codes
INSERT INTO permissions (code, module, description)
VALUES
    ('tax:gstr:read',   'TAX', 'View computed GSTR-1 / GSTR-3B exports and GSTR-2B reconciliation results'),
    ('tax:gstr:manage', 'TAX', 'Import GSTR-2B portal JSON and run reconciliation against books')
ON CONFLICT (code) DO NOTHING;

-- 2. Assign both permissions to 'SUPERADMIN'
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
         CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.code IN ('tax:gstr:read', 'tax:gstr:manage')
ON CONFLICT (role_id, permission_id) DO NOTHING;

-- 3. Assign both permissions to 'ORGADMIN' (data scope 2, mirroring V87/V555)
INSERT INTO role_permissions (role_id, permission_id, data_scope_id)
SELECT r.id, p.id, 2
FROM roles r
         CROSS JOIN permissions p
WHERE r.code = 'ORGADMIN'
  AND p.code IN ('tax:gstr:read', 'tax:gstr:manage')
ON CONFLICT (role_id, permission_id) DO NOTHING;
