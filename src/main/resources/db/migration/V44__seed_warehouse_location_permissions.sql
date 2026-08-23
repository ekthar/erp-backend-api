INSERT INTO permissions (code, module, description)
VALUES
    ('warehouse-locations:access', 'WAREHOUSE_LOCATIONS', 'List warehouse locations'),
    ('warehouse-locations:create', 'WAREHOUSE_LOCATIONS', 'Create warehouse locations'),
    ('warehouse-locations:read', 'WAREHOUSE_LOCATIONS', 'Read warehouse location details'),
    ('warehouse-locations:update', 'WAREHOUSE_LOCATIONS', 'Update warehouse locations'),
    ('warehouse-locations:activate', 'WAREHOUSE_LOCATIONS', 'Activate warehouse locations'),
    ('warehouse-locations:deactivate', 'WAREHOUSE_LOCATIONS', 'Deactivate warehouse locations')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.module = 'WAREHOUSE_LOCATIONS'
ON CONFLICT (role_id, permission_id) DO NOTHING;
