INSERT INTO permissions (code, module, description) VALUES
('purchase-orders:create','PURCHASING','Create purchase orders'),
('purchase-orders:read','PURCHASING','Read purchase orders'),
('purchase-orders:update','PURCHASING','Update purchase orders'),
('goods-receipts:create','PURCHASING','Post goods receipts'),
('purchase-invoices:create','PURCHASING','Create purchase invoices'),
('purchase-invoices:post','PURCHASING','Post purchase invoices'),
('purchase-returns:create','PURCHASING','Create purchase returns') ON CONFLICT (code) DO NOTHING;
INSERT INTO role_permissions (role_id, permission_id) SELECT r.id,p.id FROM roles r CROSS JOIN permissions p WHERE r.code='SUPERADMIN' AND p.module='PURCHASING' ON CONFLICT (role_id,permission_id) DO NOTHING;
