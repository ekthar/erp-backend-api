-- Core System Permissions Sync
INSERT INTO permissions (code, module, description) VALUES
    ('auth:login',         'AUTH',      'Public/Internal login endpoint'),
    ('auth:refresh',       'AUTH',      'Exchange refresh token for access token'),
    ('auth:logout',        'AUTH',      'Revoke active refresh token'),
    ('auth:force-logout',  'AUTH',      'Revoke all sessions for a specific user'),
    ('users:read',         'USERS',     'View system user profiles'),
    ('users:write',        'USERS',     'Create and update system users'),
    ('inventory:read',     'INVENTORY', 'View stock inventory'),
    ('inventory:write',    'INVENTORY', 'Modify inventory levels and items')
    ON CONFLICT (code) DO UPDATE
    SET description = EXCLUDED.description,
    module = EXCLUDED.module;

-- Auto-Grant all newly synced system permissions to SUPERADMIN (Role ID = 1)
INSERT INTO role_permissions (role_id, permission_id)
SELECT 1, p.id FROM permissions p
    ON CONFLICT (role_id, permission_id) DO NOTHING;