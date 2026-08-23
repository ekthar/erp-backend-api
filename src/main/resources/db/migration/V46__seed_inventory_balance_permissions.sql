INSERT INTO permissions (code, module, description)
VALUES
    ('inventory-balances:access', 'INVENTORY_BALANCES', 'List inventory balances'),
    ('inventory-balances:read', 'INVENTORY_BALANCES', 'Read inventory balance details')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.module = 'INVENTORY_BALANCES'
ON CONFLICT (role_id, permission_id) DO NOTHING;
