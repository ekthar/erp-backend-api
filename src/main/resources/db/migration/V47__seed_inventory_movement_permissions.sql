INSERT INTO permissions (code, module, description)
VALUES
    ('inventory-movements:access', 'INVENTORY_MOVEMENTS', 'List inventory movements'),
    ('inventory-movements:create', 'INVENTORY_MOVEMENTS', 'Post inventory movements'),
    ('inventory-movements:read', 'INVENTORY_MOVEMENTS', 'Read inventory movement details')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.module = 'INVENTORY_MOVEMENTS'
ON CONFLICT (role_id, permission_id) DO NOTHING;
