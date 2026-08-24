INSERT INTO role_permissions (role_id, permission_id, data_scope_id)
SELECT r.id, p.id, 1
FROM roles r
         CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
    ON CONFLICT (role_id, permission_id) DO NOTHING;



INSERT INTO role_permissions (role_id, permission_id,data_scope_id)
SELECT r.id, p.id,2
FROM roles r
         CROSS JOIN permissions p
WHERE r.code = 'ORGADMIN'
  AND p.code IN ('registers:create', 'registers:read', 'registers:update', 'registers:delete')
    ON CONFLICT (role_id, permission_id) DO NOTHING;