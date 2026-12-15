-- Item 45: permission set for the Party module CRUD API.
INSERT INTO permissions (code, module, description)
VALUES
    ('parties:access', 'PARTIES', 'List parties'),
    ('parties:create', 'PARTIES', 'Create parties'),
    ('parties:read', 'PARTIES', 'Read party details'),
    ('parties:update', 'PARTIES', 'Update party details'),
    ('parties:activate', 'PARTIES', 'Activate parties'),
    ('parties:deactivate', 'PARTIES', 'Deactivate parties')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id, data_scope_id)
SELECT r.id, p.id, 2
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.code IN (
      'parties:access',
      'parties:create',
      'parties:read',
      'parties:update',
      'parties:activate',
      'parties:deactivate'
  )
ON CONFLICT (role_id, permission_id) DO NOTHING;
