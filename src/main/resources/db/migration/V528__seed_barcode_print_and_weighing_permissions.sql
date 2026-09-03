INSERT INTO permissions (code, module, description)
VALUES
    ('barcodes:print', 'BARCODES', 'Print product barcode labels'),
    ('weighing:import', 'WEIGHING', 'Import weighing machine scale data'),
    ('weighing:read', 'WEIGHING', 'View imported weighing records')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id, data_scope_id)
SELECT r.id, p.id,2
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.code IN (
      'barcodes:print',
      'weighing:import',
      'weighing:read'
  )
ON CONFLICT (role_id, permission_id) DO NOTHING;
