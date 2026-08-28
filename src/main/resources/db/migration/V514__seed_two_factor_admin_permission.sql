INSERT INTO permissions (code, module, description) VALUES
    ('auth:2fa-admin', 'AUTH', 'Force-enable, force-disable, or reset two-factor authentication for another user')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.code IN ('auth:2fa-admin')
ON CONFLICT (role_id, permission_id) DO NOTHING;
