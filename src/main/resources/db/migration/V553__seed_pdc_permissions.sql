-- V553: permission set for the PDC (post-dated cheque) module API.

INSERT INTO permissions (code, module, description)
VALUES
    ('pdc:read', 'PDC', 'View post-dated cheques, day limits, reminders data and the PDC report'),
    ('pdc:manage', 'PDC', 'Create, edit and resubmit post-dated cheques and manage per-day limits'),
    ('pdc:clear', 'PDC', 'Clear, bounce or mark post-dated cheques as not cleared')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id, data_scope_id)
SELECT r.id, p.id, 2
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.code IN (
      'pdc:read',
      'pdc:manage',
      'pdc:clear'
  )
ON CONFLICT (role_id, permission_id) DO NOTHING;
