INSERT INTO permissions (code, module, description)
VALUES
    ('units:access', 'UNITS', 'List units'),
    ('units:create', 'UNITS', 'Create units'),
    ('units:read', 'UNITS', 'Read unit details'),
    ('units:update', 'UNITS', 'Update units')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.code IN ('units:access', 'units:create', 'units:read', 'units:update')
ON CONFLICT (role_id, permission_id) DO NOTHING;
