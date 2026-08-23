INSERT INTO permissions (code, module, description)
VALUES
    ('batches:access', 'BATCHES', 'List product batches'),
    ('batches:create', 'BATCHES', 'Create product batches'),
    ('batches:read', 'BATCHES', 'Read product batch details')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.code IN (
      'batches:access',
      'batches:create',
      'batches:read'
  )
ON CONFLICT (role_id, permission_id) DO NOTHING;
