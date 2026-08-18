-- 1. Insert permissions for USERS module
INSERT INTO permissions (code, module, description)
VALUES
    ('users:create', 'USERS', 'Create new organization user account'),
    ('users:read',   'USERS', 'View organization user profiles and details'),
    ('users:update', 'USERS', 'Update user profiles and security credentials'),
    ('users:delete', 'USERS', 'Deactivate or remove user accounts')
    ON CONFLICT (code) DO NOTHING;

-- 2. Assign user permissions to 'SUPERADMIN' role
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
         CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.module = 'USERS'
    ON CONFLICT (role_id, permission_id) DO NOTHING;