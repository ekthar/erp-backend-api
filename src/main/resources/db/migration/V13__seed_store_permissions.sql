-- 1. Insert permissions for the STORES module into permissions table
INSERT INTO permissions (code, module, description)
VALUES ('stores:remove', 'STORES', 'Remove existing store')
    ON CONFLICT (code) DO NOTHING;

-- 2. Assign store permissions to the 'SUPERADMIN' role in role_permissions join table
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
         CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.module = 'STORES'
    ON CONFLICT (role_id, permission_id) DO NOTHING;