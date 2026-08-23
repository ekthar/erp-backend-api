INSERT INTO permissions (code, module, description)
VALUES
    ('variants:access', 'VARIANTS', 'List product variants'),
    ('variants:create', 'VARIANTS', 'Create product variants'),
    ('variants:read', 'VARIANTS', 'Read product variant details'),
    ('variants:update', 'VARIANTS', 'Update product variants')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.code IN (
      'variants:access',
      'variants:create',
      'variants:read',
      'variants:update'
  )
ON CONFLICT (role_id, permission_id) DO NOTHING;
