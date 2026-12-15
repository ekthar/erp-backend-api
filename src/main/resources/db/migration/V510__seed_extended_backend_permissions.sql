INSERT INTO permissions (code, module, description) VALUES
    ('accounting:read', 'ACCOUNTING', 'Read accounting reports and ledger data'),
    ('accounting:manage', 'ACCOUNTING', 'Manage chart of accounts'),
    ('accounting:post', 'ACCOUNTING', 'Post journal entries'),
    ('reports:read', 'REPORTING', 'Read operational and financial reports'),
    ('sync:read', 'SYNC', 'Read synchronization status and conflicts'),
    ('sync:write', 'SYNC', 'Upload synchronization transactions'),
    ('sync:manage', 'SYNC', 'Register devices and resolve synchronization conflicts'),
    ('service-jobs:manage', 'SERVICE_JOB', 'Manage service jobs'),
    ('restaurant:manage', 'RESTAURANT', 'Manage restaurant tables and orders'),
    ('employees:attendance', 'EMPLOYEE', 'Record daily employee attendance'),
    ('employees:payroll', 'EMPLOYEE', 'Create and approve salary runs')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id, data_scope_id)
SELECT r.id, p.id, 2 FROM roles r CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.code IN ('accounting:read','accounting:manage','accounting:post','reports:read','sync:read','sync:write','sync:manage','service-jobs:manage','restaurant:manage','employees:attendance','employees:payroll')
ON CONFLICT (role_id, permission_id) DO NOTHING;
