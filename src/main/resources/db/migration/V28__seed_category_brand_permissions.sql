INSERT INTO permissions (code, module, description)
VALUES
    ('categories:access', 'CATEGORIES', 'List product categories'),
    ('categories:create', 'CATEGORIES', 'Create product categories'),
    ('categories:read', 'CATEGORIES', 'Read product category details'),
    ('categories:update', 'CATEGORIES', 'Update product categories'),
    ('brands:access', 'BRANDS', 'List product brands'),
    ('brands:create', 'BRANDS', 'Create product brands'),
    ('brands:read', 'BRANDS', 'Read product brand details'),
    ('brands:update', 'BRANDS', 'Update product brands')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.code IN ('categories:access', 'categories:create', 'categories:read', 'categories:update',
                 'brands:access', 'brands:create', 'brands:read', 'brands:update')
ON CONFLICT (role_id, permission_id) DO NOTHING;
