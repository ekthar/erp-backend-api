-- Establish a server-side product -> tax_category linkage so sale tax can be computed
-- authoritatively on the server (per-line GST/cess rates are derived from tax_rates as-of
-- the sale business date) instead of trusting client-supplied taxableAmount/taxAmount.
ALTER TABLE products ADD COLUMN IF NOT EXISTS tax_category_id BIGINT;

ALTER TABLE products
    ADD CONSTRAINT fk_products_tax_category
    FOREIGN KEY (tax_category_id) REFERENCES tax_categories(id) ON DELETE RESTRICT;

CREATE INDEX IF NOT EXISTS idx_products_tax_category_id ON products(tax_category_id);

-- Permission guarding server-side recalculation of a DRAFT sale.
INSERT INTO permissions (code, module, description)
VALUES
    ('sales:recalculate', 'SALES', 'Recalculate and persist authoritative totals/taxes for a draft sale')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id, data_scope_id)
SELECT r.id, p.id, 2
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.code = 'sales:recalculate'
ON CONFLICT (role_id, permission_id) DO NOTHING;
