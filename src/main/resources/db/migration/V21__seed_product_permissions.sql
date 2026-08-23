INSERT INTO permissions (code, module, description)
VALUES
    ('products:access', 'PRODUCTS', 'List products'),
    ('products:create', 'PRODUCTS', 'Create products'),
    ('products:read', 'PRODUCTS', 'Read product details'),
    ('products:update', 'PRODUCTS', 'Update products'),
    ('products:activate', 'PRODUCTS', 'Activate products'),
    ('products:deactivate', 'PRODUCTS', 'Deactivate products')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.code IN (
      'products:access',
      'products:create',
      'products:read',
      'products:update',
      'products:activate',
      'products:deactivate'
  )
ON CONFLICT (role_id, permission_id) DO NOTHING;
