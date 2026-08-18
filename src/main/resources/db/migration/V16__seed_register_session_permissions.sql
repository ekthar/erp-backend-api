-- 1. Insert permissions for REGISTER_SESSIONS module
INSERT INTO permissions (code, module, description)
VALUES
    ('register-sessions:create', 'REGISTERS', 'Open new terminal register shift session'),
    ('register-sessions:read',   'REGISTERS', 'View register shift sessions and cash tallies'),
    ('register-sessions:update', 'REGISTERS', 'Close register shift session and reconcile cash variance')
    ON CONFLICT (code) DO NOTHING;

-- 2. Assign permissions to 'SUPERADMIN' role
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
         CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.code IN ('register-sessions:create', 'register-sessions:read', 'register-sessions:update')
    ON CONFLICT (role_id, permission_id) DO NOTHING;