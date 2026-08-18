-- 1. Insert permissions for REGISTERS module
INSERT INTO permissions (code, module, description)
VALUES
    ('registers:create', 'REGISTERS', 'Create new terminal register for store'),
    ('registers:read',   'REGISTERS', 'View register configuration and lists'),
    ('registers:update', 'REGISTERS', 'Update register terminal configurations'),
    ('registers:delete', 'REGISTERS', 'Remove register terminal configuration')
    ON CONFLICT (code) DO NOTHING;

-- 2. Assign register permissions to 'SUPERADMIN' role
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
         CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.module = 'REGISTERS'
    ON CONFLICT (role_id, permission_id) DO NOTHING;