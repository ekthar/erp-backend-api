INSERT INTO permissions (code, module, description)
VALUES
    ('product-images:create', 'PRODUCT_IMAGES', 'Upload product images'),
    ('product-images:read', 'PRODUCT_IMAGES', 'Read product images'),
    ('product-images:update', 'PRODUCT_IMAGES', 'Update product image metadata'),
    ('product-images:delete', 'PRODUCT_IMAGES', 'Delete product images')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.code IN (
      'product-images:create',
      'product-images:read',
      'product-images:update',
      'product-images:delete'
  )
ON CONFLICT (role_id, permission_id) DO NOTHING;
