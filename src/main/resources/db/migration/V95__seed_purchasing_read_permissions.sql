-- =============================================================================
-- V89: Purchasing document read permissions (EPIC-10 read surface)
-- =============================================================================
-- The write flows (PO create/approve/receive/invoice/return + payable posting)
-- are in place; these permissions back the read endpoints added for purchase
-- receipts, purchase invoices and supplier payable balances.
-- =============================================================================

INSERT INTO permissions (code, module, description)
VALUES
    ('goods-receipts:read', 'PURCHASING', 'Read goods receipts'),
    ('purchase-invoices:read', 'PURCHASING', 'Read purchase invoices'),
    ('purchase-returns:read', 'PURCHASING', 'Read purchase returns'),
    ('purchasing:payables', 'PURCHASING', 'Read supplier payable balances')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id, data_scope_id)
SELECT r.id, p.id, 2
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.code IN (
      'goods-receipts:read',
      'purchase-invoices:read',
      'purchase-returns:read',
      'purchasing:payables'
  )
ON CONFLICT (role_id, permission_id) DO NOTHING;