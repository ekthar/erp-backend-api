INSERT INTO permissions (code, module, description)
VALUES
    ('organizations:create', 'ORGANIZATIONS', 'Create new organization user account'),
    ('organizations:view',   'ORGANIZATIONS', 'View organization user profiles and details'),
    ('organizations:access', 'ORGANIZATIONS', 'List organizations'),
    ('organizations:update', 'ORGANIZATIONS', 'Update organization information')
    ON CONFLICT (code) DO NOTHING;

-- 2. Assign user permissions to 'SUPERADMIN' role
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
         CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.module = 'ORGANIZATIONS'
    ON CONFLICT (role_id, permission_id) DO NOTHING;