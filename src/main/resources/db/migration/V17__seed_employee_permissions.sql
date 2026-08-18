-- 1. Insert permissions for EMPLOYEES module
INSERT INTO permissions (code, module, description)
VALUES
    ('employees:create', 'EMPLOYEES', 'Create new organization employee'),
    ('employees:read',   'EMPLOYEES', 'View organization employees and details'),
    ('employees:update', 'EMPLOYEES', 'Update employee information'),
    ('employees:delete', 'EMPLOYEES', 'Remove employee record')
    ON CONFLICT (code) DO NOTHING;

-- 2. Assign employee permissions to 'SUPERADMIN' role
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
         CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.module = 'EMPLOYEES'
    ON CONFLICT (role_id, permission_id) DO NOTHING;