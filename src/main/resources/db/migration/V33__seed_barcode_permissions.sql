INSERT INTO permissions (code, module, description)
VALUES
    ('barcodes:lookup', 'BARCODES', 'Resolve a product by barcode'),
    ('barcodes:read', 'BARCODES', 'Read product barcodes'),
    ('barcodes:update', 'BARCODES', 'Add, edit, or remove manual product barcodes')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.code IN (
      'barcodes:lookup',
      'barcodes:read',
      'barcodes:update'
  )
ON CONFLICT (role_id, permission_id) DO NOTHING;
