-- V563: permission set for the Bank Reconciliation module API.
-- SUPERADMIN and ORGADMIN both receive the codes (V555 pattern), ORGADMIN with
-- data scope 2 (organization-wide) mirroring V87.

INSERT INTO permissions (code, module, description)
VALUES
    ('bankrecon:read', 'BANKRECON', 'View bank statements, statement lines, matching status and reconciliation summaries'),
    ('bankrecon:manage', 'BANKRECON', 'Import bank statements, match/unmatch/ignore lines, post unmatched charge/interest lines and close statements')
ON CONFLICT (code) DO NOTHING;

-- 1. Assign to SUPERADMIN
INSERT INTO role_permissions (role_id, permission_id, data_scope_id)
SELECT r.id, p.id, 2
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.code IN (
      'bankrecon:read',
      'bankrecon:manage'
  )
ON CONFLICT (role_id, permission_id) DO NOTHING;

-- 2. Assign to ORGADMIN (data scope 2, mirroring V87/V555)
INSERT INTO role_permissions (role_id, permission_id, data_scope_id)
SELECT r.id, p.id, 2
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'ORGADMIN'
  AND p.code IN (
      'bankrecon:read',
      'bankrecon:manage'
  )
ON CONFLICT (role_id, permission_id) DO NOTHING;
