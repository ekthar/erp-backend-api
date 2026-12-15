-- Core System Permissions Sync
INSERT INTO permissions (code, module, description) VALUES
('auth:me',         'AUTH',      'Private current authenticated user profile get endpoint')
ON CONFLICT (code) DO UPDATE
SET description = EXCLUDED.description,
module = EXCLUDED.module;

-- Auto-Grant all newly synced system permissions to SUPERADMIN (Role ID = 1)
INSERT INTO role_permissions (role_id, permission_id, data_scope_id)
SELECT 1, p.id,2 FROM permissions p
    ON CONFLICT (role_id, permission_id) DO NOTHING;