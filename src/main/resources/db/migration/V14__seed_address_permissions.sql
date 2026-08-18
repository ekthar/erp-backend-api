-- 1. Insert permissions for ADDRESSES module
INSERT INTO permissions (code, module, description)
VALUES
    ('addresses:create', 'ADDRESSES', 'Create new address record'),
    ('addresses:read',   'ADDRESSES', 'View address details and lists'),
    ('addresses:update', 'ADDRESSES', 'Update existing address information'),
    ('addresses:delete', 'ADDRESSES', 'Delete address record')
    ON CONFLICT (code) DO NOTHING;

-- 2. Assign address permissions to 'SUPERADMIN' role
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
         CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.module = 'ADDRESSES'
    ON CONFLICT (role_id, permission_id) DO NOTHING;