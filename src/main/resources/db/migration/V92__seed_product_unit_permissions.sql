INSERT INTO permissions (code, module, description)
VALUES
    ('product-units:access', 'PRODUCT_UNITS', 'List product units'),
    ('product-units:create', 'PRODUCT_UNITS', 'Create product units'),
    ('product-units:read', 'PRODUCT_UNITS', 'Read product unit details'),
    ('product-units:update', 'PRODUCT_UNITS', 'Update product units')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id, data_scope_id)
SELECT r.id, p.id, 2
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.code IN (
      'product-units:access',
      'product-units:create',
      'product-units:read',
      'product-units:update'
  )
ON CONFLICT (role_id, permission_id) DO NOTHING;
