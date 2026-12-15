-- Item 55: pre-set organization barcode configurations.
-- Each organization presets its label size and which mandatory fields print on the label
-- (organization name, MRP, effective MRP / our price). Absent rows fall back to the
-- system defaults (barcode.label.default-size) with all mandatory fields shown.
CREATE TABLE IF NOT EXISTS organization_barcode_configs (
    organization_id BIGINT PRIMARY KEY,
    label_size VARCHAR(20) NOT NULL DEFAULT 'MEDIUM',
    show_organization_name BOOLEAN NOT NULL DEFAULT TRUE,
    show_mrp BOOLEAN NOT NULL DEFAULT TRUE,
    show_price BOOLEAN NOT NULL DEFAULT TRUE,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT ck_organization_barcode_configs_label_size
        CHECK (label_size IN ('SMALL', 'MEDIUM', 'LARGE'))
);

INSERT INTO permissions (code, module, description)
VALUES
    ('barcodes:configure', 'BARCODES', 'Configure organization barcode label settings')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id, data_scope_id)
SELECT r.id, p.id, 2
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.code IN (
      'barcodes:configure'
  )
ON CONFLICT (role_id, permission_id) DO NOTHING;
