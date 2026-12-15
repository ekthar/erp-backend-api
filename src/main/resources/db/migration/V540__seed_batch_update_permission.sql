-- Item 57: seed the missing Product Batch update permission and grant it to SuperAdmin.
INSERT INTO permissions (code, module, description)
VALUES
    ('batches:update', 'BATCHES', 'Update product batches')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id, data_scope_id)
SELECT r.id, p.id, 2
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.code IN (
      'batches:update'
  )
ON CONFLICT (role_id, permission_id) DO NOTHING;
