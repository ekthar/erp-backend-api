INSERT INTO permissions (code, module, description)
VALUES
    ('warehouses:access', 'WAREHOUSES', 'List organization warehouses'),
    ('warehouses:create', 'WAREHOUSES', 'Create warehouses'),
    ('warehouses:read', 'WAREHOUSES', 'Read warehouse details'),
    ('warehouses:update', 'WAREHOUSES', 'Update warehouses'),
    ('warehouses:activate', 'WAREHOUSES', 'Activate warehouses'),
    ('warehouses:deactivate', 'WAREHOUSES', 'Deactivate warehouses')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.module = 'WAREHOUSES'
ON CONFLICT (role_id, permission_id) DO NOTHING;
