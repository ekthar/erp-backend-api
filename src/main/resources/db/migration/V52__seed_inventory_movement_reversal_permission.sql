INSERT INTO permissions (code, module, description)
VALUES (
    'inventory-movements:reverse',
    'INVENTORY_MOVEMENTS',
    'Reverse an inventory movement by posting a compensating movement'
)
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.code = 'inventory-movements:reverse'
ON CONFLICT (role_id, permission_id) DO NOTHING;

