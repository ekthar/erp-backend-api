-- =============================================================================
-- FOREIGN KEY CONSTRAINTS ( 3. Organization & POS)
-- =============================================================================

ALTER TABLE registers
    ADD CONSTRAINT fk_registers_store
        FOREIGN KEY (store_id) REFERENCES stores(id) ON DELETE RESTRICT;

ALTER TABLE registers
    ADD CONSTRAINT fk_registers_warehouse
        FOREIGN KEY (warehouse_id) REFERENCES warehouses(id) ON DELETE SET NULL;

ALTER TABLE registers
    ADD CONSTRAINT fk_registers_cash_account
        FOREIGN KEY (cash_account_id) REFERENCES accounts(id) ON DELETE SET NULL;

ALTER TABLE registers
    ADD CONSTRAINT fk_registers_price_list
        FOREIGN KEY (default_price_list_id) REFERENCES price_lists(id) ON DELETE SET NULL;

-- =============================================================================
-- FOREIGN KEY CONSTRAINTS (register_sessions)
-- =============================================================================

ALTER TABLE register_sessions
    ADD CONSTRAINT fk_register_sessions_register
        FOREIGN KEY (register_id) REFERENCES registers(id) ON DELETE RESTRICT;

ALTER TABLE register_sessions
    ADD CONSTRAINT fk_register_sessions_opened_by
        FOREIGN KEY (opened_by) REFERENCES users(id) ON DELETE RESTRICT;

ALTER TABLE register_sessions
    ADD CONSTRAINT fk_register_sessions_closed_by
        FOREIGN KEY (closed_by) REFERENCES users(id) ON DELETE SET NULL;

-- =============================================================================
-- FOREIGN KEY CONSTRAINTS (users)
-- =============================================================================

ALTER TABLE users
    ADD CONSTRAINT fk_users_organization
        FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT;

-- =============================================================================
-- FOREIGN KEY CONSTRAINTS (roles)
-- =============================================================================

ALTER TABLE roles
    ADD CONSTRAINT fk_roles_organization
        FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT;


-- =============================================================================
-- FOREIGN KEY CONSTRAINTS (user_roles)
-- =============================================================================

ALTER TABLE user_roles
    ADD CONSTRAINT fk_user_roles_user
        FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE;

ALTER TABLE user_roles
    ADD CONSTRAINT fk_user_roles_role
        FOREIGN KEY (role_id) REFERENCES roles(id) ON DELETE CASCADE;


-- =============================================================================
-- FOREIGN KEY CONSTRAINTS (employees)
-- =============================================================================

ALTER TABLE employees
    ADD CONSTRAINT fk_employees_organization
        FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT;


-- =============================================================================
-- FOREIGN KEY CONSTRAINTS (4. Product Catalog)
-- =============================================================================

ALTER TABLE products
    ADD CONSTRAINT fk_products_organization
        FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT;

ALTER TABLE products
    ADD CONSTRAINT fk_products_category
        FOREIGN KEY (category_id) REFERENCES product_categories(id) ON DELETE SET NULL;

ALTER TABLE products
    ADD CONSTRAINT fk_products_brand
        FOREIGN KEY (brand_id) REFERENCES brands(id) ON DELETE SET NULL;


-- =============================================================================
-- FOREIGN KEY CONSTRAINTS (product_variants)
-- =============================================================================

ALTER TABLE product_variants
    ADD CONSTRAINT fk_product_variants_product
        FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE CASCADE;


-- =============================================================================
-- FOREIGN KEY CONSTRAINTS (product_categories)
-- =============================================================================

ALTER TABLE product_categories
    ADD CONSTRAINT fk_product_categories_organization
        FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT;

ALTER TABLE product_categories
    ADD CONSTRAINT fk_product_categories_parent
        FOREIGN KEY (parent_id) REFERENCES product_categories(id) ON DELETE SET NULL;


-- =============================================================================
-- FOREIGN KEY CONSTRAINTS (brands, units)
-- =============================================================================

ALTER TABLE brands
    ADD CONSTRAINT fk_brands_organization
        FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT;

ALTER TABLE units
    ADD CONSTRAINT fk_units_organization
        FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT;


-- =============================================================================
-- FOREIGN KEY CONSTRAINTS (product_units, product_barcodes, product_batches, product_images)
-- =============================================================================

-- Foreign Keys for product_units
ALTER TABLE product_units
    ADD CONSTRAINT fk_product_units_product
        FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE CASCADE;

ALTER TABLE product_units
    ADD CONSTRAINT fk_product_units_unit
        FOREIGN KEY (unit_id) REFERENCES units(id) ON DELETE RESTRICT;

-- Foreign Keys for product_barcodes
ALTER TABLE product_barcodes
    ADD CONSTRAINT fk_product_barcodes_product
        FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE CASCADE;

ALTER TABLE product_barcodes
    ADD CONSTRAINT fk_product_barcodes_variant
        FOREIGN KEY (product_variant_id) REFERENCES product_variants(id) ON DELETE CASCADE;

ALTER TABLE product_barcodes
    ADD CONSTRAINT fk_product_barcodes_unit
        FOREIGN KEY (product_unit_id) REFERENCES product_units(id) ON DELETE SET NULL;

-- Foreign Keys for product_batches
ALTER TABLE product_batches
    ADD CONSTRAINT fk_product_batches_product
        FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE CASCADE;

ALTER TABLE product_batches
    ADD CONSTRAINT fk_product_batches_supplier
        FOREIGN KEY (supplier_id) REFERENCES suppliers(party_id) ON DELETE SET NULL;

-- Foreign Keys for product_images
ALTER TABLE product_images
    ADD CONSTRAINT fk_product_images_product
        FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE CASCADE;

-- ====================================================================================================================
-- FOREIGN KEY CONSTRAINTS (price_lists, price_list_items, customer_groups, promotions, promotion_rules, promotion_rewards)
-- ====================================================================================================================

-- Foreign Keys for price_lists
ALTER TABLE price_lists
    ADD CONSTRAINT fk_price_lists_organization
        FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT;

ALTER TABLE price_lists
    ADD CONSTRAINT fk_price_lists_store
        FOREIGN KEY (store_id) REFERENCES stores(id) ON DELETE CASCADE;

-- Foreign Keys for price_list_items
ALTER TABLE price_list_items
    ADD CONSTRAINT fk_price_list_items_price_list
        FOREIGN KEY (price_list_id) REFERENCES price_lists(id) ON DELETE CASCADE;

ALTER TABLE price_list_items
    ADD CONSTRAINT fk_price_list_items_product
        FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE CASCADE;

ALTER TABLE price_list_items
    ADD CONSTRAINT fk_price_list_items_unit
        FOREIGN KEY (product_unit_id) REFERENCES product_units(id) ON DELETE RESTRICT;

ALTER TABLE price_list_items
    ADD CONSTRAINT fk_price_list_items_batch
        FOREIGN KEY (product_batch_id) REFERENCES product_batches(id) ON DELETE SET NULL;

-- Foreign Keys for customer_groups
ALTER TABLE customer_groups
    ADD CONSTRAINT fk_customer_groups_organization
        FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT;

ALTER TABLE customer_groups
    ADD CONSTRAINT fk_customer_groups_price_list
        FOREIGN KEY (price_list_id) REFERENCES price_lists(id) ON DELETE SET NULL;

-- Foreign Keys for promotions
ALTER TABLE promotions
    ADD CONSTRAINT fk_promotions_organization
        FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT;

-- Foreign Keys for promotion_rules
ALTER TABLE promotion_rules
    ADD CONSTRAINT fk_promotion_rules_promotion
        FOREIGN KEY (promotion_id) REFERENCES promotions(id) ON DELETE CASCADE;

ALTER TABLE promotion_rules
    ADD CONSTRAINT fk_promotion_rules_product
        FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE CASCADE;

ALTER TABLE promotion_rules
    ADD CONSTRAINT fk_promotion_rules_category
        FOREIGN KEY (category_id) REFERENCES product_categories(id) ON DELETE CASCADE;

-- Foreign Keys for promotion_rewards
ALTER TABLE promotion_rewards
    ADD CONSTRAINT fk_promotion_rewards_promotion
        FOREIGN KEY (promotion_id) REFERENCES promotions(id) ON DELETE CASCADE;

ALTER TABLE promotion_rewards
    ADD CONSTRAINT fk_promotion_rewards_product
        FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE CASCADE;




-- ========================================================================================================================================
-- FOREIGN KEY CONSTRAINTS (parties, party_addresses, customers, suppliers, supplier_products, loyalty_accounts, loyalty_transactions,coupons, coupon_redemptions )
-- ========================================================================================================================================

-- Foreign Keys for parties
ALTER TABLE parties
    ADD CONSTRAINT fk_parties_organization
        FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT;

-- Foreign Keys for party_addresses
ALTER TABLE party_addresses
    ADD CONSTRAINT fk_party_addresses_party
        FOREIGN KEY (party_id) REFERENCES parties(id) ON DELETE CASCADE;

-- Foreign Keys for customers
ALTER TABLE customers
    ADD CONSTRAINT fk_customers_party
        FOREIGN KEY (party_id) REFERENCES parties(id) ON DELETE CASCADE;

ALTER TABLE customers
    ADD CONSTRAINT fk_customers_group
        FOREIGN KEY (customer_group_id) REFERENCES customer_groups(id) ON DELETE SET NULL;

ALTER TABLE customers
    ADD CONSTRAINT fk_customers_loyalty_account
        FOREIGN KEY (loyalty_account_id) REFERENCES loyalty_accounts(id) ON DELETE SET NULL;

-- Foreign Keys for suppliers
ALTER TABLE suppliers
    ADD CONSTRAINT fk_suppliers_party
        FOREIGN KEY (party_id) REFERENCES parties(id) ON DELETE CASCADE;

-- Foreign Keys for supplier_products
ALTER TABLE supplier_products
    ADD CONSTRAINT fk_supplier_products_supplier
        FOREIGN KEY (supplier_id) REFERENCES suppliers(party_id) ON DELETE CASCADE;

ALTER TABLE supplier_products
    ADD CONSTRAINT fk_supplier_products_product
        FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE CASCADE;

-- Foreign Keys for loyalty_accounts
ALTER TABLE loyalty_accounts
    ADD CONSTRAINT fk_loyalty_accounts_customer
        FOREIGN KEY (customer_id) REFERENCES customers(party_id) ON DELETE CASCADE;

-- Foreign Keys for loyalty_transactions
ALTER TABLE loyalty_transactions
    ADD CONSTRAINT fk_loyalty_transactions_account
        FOREIGN KEY (loyalty_account_id) REFERENCES loyalty_accounts(id) ON DELETE CASCADE;

ALTER TABLE loyalty_transactions
    ADD CONSTRAINT fk_loyalty_transactions_sale
        FOREIGN KEY (sale_id) REFERENCES sales(id) ON DELETE SET NULL;

-- Foreign Keys for coupons
ALTER TABLE coupons
    ADD CONSTRAINT fk_coupons_organization
        FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT;

ALTER TABLE coupons
    ADD CONSTRAINT fk_coupons_promotion
        FOREIGN KEY (promotion_id) REFERENCES promotions(id) ON DELETE SET NULL;

-- Foreign Keys for coupon_redemptions
ALTER TABLE coupon_redemptions
    ADD CONSTRAINT fk_coupon_redemptions_coupon
        FOREIGN KEY (coupon_id) REFERENCES coupons(id) ON DELETE RESTRICT;

ALTER TABLE coupon_redemptions
    ADD CONSTRAINT fk_coupon_redemptions_sale
        FOREIGN KEY (sale_id) REFERENCES sales(id) ON DELETE CASCADE;


-- =============================================================================
-- FOREIGN KEY CONSTRAINTS (Warehouses & Inventory)
-- =============================================================================

-- Foreign Keys for warehouses
ALTER TABLE warehouses
    ADD CONSTRAINT fk_warehouses_store
        FOREIGN KEY (store_id) REFERENCES stores(id) ON DELETE CASCADE;

-- Foreign Keys for warehouse_locations
ALTER TABLE warehouse_locations
    ADD CONSTRAINT fk_warehouse_locations_warehouse
        FOREIGN KEY (warehouse_id) REFERENCES warehouses(id) ON DELETE CASCADE;

ALTER TABLE warehouse_locations
    ADD CONSTRAINT fk_warehouse_locations_parent
        FOREIGN KEY (parent_id) REFERENCES warehouse_locations(id) ON DELETE SET NULL;

-- Foreign Keys for inventory_balances
ALTER TABLE inventory_balances
    ADD CONSTRAINT fk_inventory_balances_warehouse
        FOREIGN KEY (warehouse_id) REFERENCES warehouses(id) ON DELETE CASCADE;

ALTER TABLE inventory_balances
    ADD CONSTRAINT fk_inventory_balances_product
        FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE CASCADE;

ALTER TABLE inventory_balances
    ADD CONSTRAINT fk_inventory_balances_batch
        FOREIGN KEY (product_batch_id) REFERENCES product_batches(id) ON DELETE SET NULL;

ALTER TABLE inventory_balances
    ADD CONSTRAINT fk_inventory_balances_unit
        FOREIGN KEY (product_unit_id) REFERENCES product_units(id) ON DELETE RESTRICT;

-- Foreign Keys for inventory_movements
ALTER TABLE inventory_movements
    ADD CONSTRAINT fk_inventory_movements_organization
        FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT;

ALTER TABLE inventory_movements
    ADD CONSTRAINT fk_inventory_movements_store
        FOREIGN KEY (store_id) REFERENCES stores(id) ON DELETE RESTRICT;

ALTER TABLE inventory_movements
    ADD CONSTRAINT fk_inventory_movements_warehouse
        FOREIGN KEY (warehouse_id) REFERENCES warehouses(id) ON DELETE RESTRICT;

ALTER TABLE inventory_movements
    ADD CONSTRAINT fk_inventory_movements_product
        FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE RESTRICT;

ALTER TABLE inventory_movements
    ADD CONSTRAINT fk_inventory_movements_batch
        FOREIGN KEY (product_batch_id) REFERENCES product_batches(id) ON DELETE SET NULL;

ALTER TABLE inventory_movements
    ADD CONSTRAINT fk_inventory_movements_unit
        FOREIGN KEY (product_unit_id) REFERENCES product_units(id) ON DELETE RESTRICT;

-- Foreign Keys for stock_adjustments
ALTER TABLE stock_adjustments
    ADD CONSTRAINT fk_stock_adjustments_store
        FOREIGN KEY (store_id) REFERENCES stores(id) ON DELETE RESTRICT;

ALTER TABLE stock_adjustments
    ADD CONSTRAINT fk_stock_adjustments_warehouse
        FOREIGN KEY (warehouse_id) REFERENCES warehouses(id) ON DELETE RESTRICT;

ALTER TABLE stock_adjustments
    ADD CONSTRAINT fk_stock_adjustments_created_by
        FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE RESTRICT;

ALTER TABLE stock_adjustments
    ADD CONSTRAINT fk_stock_adjustments_approved_by
        FOREIGN KEY (approved_by) REFERENCES users(id) ON DELETE SET NULL;

-- Foreign Keys for stock_adjustment_lines
ALTER TABLE stock_adjustment_lines
    ADD CONSTRAINT fk_stock_adjustment_lines_adjustment
        FOREIGN KEY (adjustment_id) REFERENCES stock_adjustments(id) ON DELETE CASCADE;

ALTER TABLE stock_adjustment_lines
    ADD CONSTRAINT fk_stock_adjustment_lines_product
        FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE RESTRICT;

ALTER TABLE stock_adjustment_lines
    ADD CONSTRAINT fk_stock_adjustment_lines_batch
        FOREIGN KEY (product_batch_id) REFERENCES product_batches(id) ON DELETE SET NULL;

ALTER TABLE stock_adjustment_lines
    ADD CONSTRAINT fk_stock_adjustment_lines_unit
        FOREIGN KEY (product_unit_id) REFERENCES product_units(id) ON DELETE RESTRICT;

-- Foreign Keys for stock_transfers
ALTER TABLE stock_transfers
    ADD CONSTRAINT fk_stock_transfers_store
        FOREIGN KEY (store_id) REFERENCES stores(id) ON DELETE RESTRICT;

ALTER TABLE stock_transfers
    ADD CONSTRAINT fk_stock_transfers_from_wh
        FOREIGN KEY (from_warehouse_id) REFERENCES warehouses(id) ON DELETE RESTRICT;

ALTER TABLE stock_transfers
    ADD CONSTRAINT fk_stock_transfers_to_wh
        FOREIGN KEY (to_warehouse_id) REFERENCES warehouses(id) ON DELETE RESTRICT;

-- Foreign Keys for stock_transfer_lines
ALTER TABLE stock_transfer_lines
    ADD CONSTRAINT fk_stock_transfer_lines_transfer
        FOREIGN KEY (transfer_id) REFERENCES stock_transfers(id) ON DELETE CASCADE;

ALTER TABLE stock_transfer_lines
    ADD CONSTRAINT fk_stock_transfer_lines_product
        FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE RESTRICT;

ALTER TABLE stock_transfer_lines
    ADD CONSTRAINT fk_stock_transfer_lines_batch
        FOREIGN KEY (product_batch_id) REFERENCES product_batches(id) ON DELETE SET NULL;

ALTER TABLE stock_transfer_lines
    ADD CONSTRAINT fk_stock_transfer_lines_unit
        FOREIGN KEY (product_unit_id) REFERENCES product_units(id) ON DELETE RESTRICT;


-- =============================================================================
-- FOREIGN KEY CONSTRAINTS (Sales, Returns & Orders)
-- =============================================================================

-- Foreign Keys for sales
ALTER TABLE sales
    ADD CONSTRAINT fk_sales_organization
        FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT;

ALTER TABLE sales
    ADD CONSTRAINT fk_sales_store
        FOREIGN KEY (store_id) REFERENCES stores(id) ON DELETE RESTRICT;

ALTER TABLE sales
    ADD CONSTRAINT fk_sales_register
        FOREIGN KEY (register_id) REFERENCES registers(id) ON DELETE RESTRICT;

ALTER TABLE sales
    ADD CONSTRAINT fk_sales_register_session
        FOREIGN KEY (register_session_id) REFERENCES register_sessions(id) ON DELETE RESTRICT;

ALTER TABLE sales
    ADD CONSTRAINT fk_sales_customer
        FOREIGN KEY (customer_id) REFERENCES customers(party_id) ON DELETE SET NULL;

ALTER TABLE sales
    ADD CONSTRAINT fk_sales_employee
        FOREIGN KEY (employee_id) REFERENCES employees(id) ON DELETE SET NULL;

ALTER TABLE sales
    ADD CONSTRAINT fk_sales_original_sale
        FOREIGN KEY (original_sale_id) REFERENCES sales(id) ON DELETE SET NULL;

-- Foreign Keys for sale_lines
ALTER TABLE sale_lines
    ADD CONSTRAINT fk_sale_lines_sale
        FOREIGN KEY (sale_id) REFERENCES sales(id) ON DELETE CASCADE;

ALTER TABLE sale_lines
    ADD CONSTRAINT fk_sale_lines_product
        FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE RESTRICT;

ALTER TABLE sale_lines
    ADD CONSTRAINT fk_sale_lines_variant
        FOREIGN KEY (product_variant_id) REFERENCES product_variants(id) ON DELETE SET NULL;

ALTER TABLE sale_lines
    ADD CONSTRAINT fk_sale_lines_batch
        FOREIGN KEY (product_batch_id) REFERENCES product_batches(id) ON DELETE SET NULL;

ALTER TABLE sale_lines
    ADD CONSTRAINT fk_sale_lines_unit
        FOREIGN KEY (product_unit_id) REFERENCES product_units(id) ON DELETE RESTRICT;

-- Foreign Keys for sale_line_discounts
ALTER TABLE sale_line_discounts
    ADD CONSTRAINT fk_sale_line_discounts_line
        FOREIGN KEY (sale_line_id) REFERENCES sale_lines(id) ON DELETE CASCADE;

ALTER TABLE sale_line_discounts
    ADD CONSTRAINT fk_sale_line_discounts_promotion
        FOREIGN KEY (promotion_id) REFERENCES promotions(id) ON DELETE SET NULL;

-- Foreign Keys for sale_taxes
ALTER TABLE sale_taxes
    ADD CONSTRAINT fk_sale_taxes_sale
        FOREIGN KEY (sale_id) REFERENCES sales(id) ON DELETE CASCADE;

-- Foreign Keys for sale_returns
ALTER TABLE sale_returns
    ADD CONSTRAINT fk_sale_returns_sale
        FOREIGN KEY (sale_id) REFERENCES sales(id) ON DELETE RESTRICT;

-- Foreign Keys for sale_return_lines
ALTER TABLE sale_return_lines
    ADD CONSTRAINT fk_sale_return_lines_return
        FOREIGN KEY (sale_return_id) REFERENCES sale_returns(id) ON DELETE CASCADE;

ALTER TABLE sale_return_lines
    ADD CONSTRAINT fk_sale_return_lines_orig_line
        FOREIGN KEY (original_sale_line_id) REFERENCES sale_lines(id) ON DELETE RESTRICT;

ALTER TABLE sale_return_lines
    ADD CONSTRAINT fk_sale_return_lines_product
        FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE RESTRICT;

ALTER TABLE sale_return_lines
    ADD CONSTRAINT fk_sale_return_lines_batch
        FOREIGN KEY (product_batch_id) REFERENCES product_batches(id) ON DELETE SET NULL;

-- Foreign Keys for sales_orders
ALTER TABLE sales_orders
    ADD CONSTRAINT fk_sales_orders_store
        FOREIGN KEY (store_id) REFERENCES stores(id) ON DELETE RESTRICT;

ALTER TABLE sales_orders
    ADD CONSTRAINT fk_sales_orders_customer
        FOREIGN KEY (customer_id) REFERENCES customers(party_id) ON DELETE SET NULL;

-- Foreign Keys for sales_order_lines
ALTER TABLE sales_order_lines
    ADD CONSTRAINT fk_sales_order_lines_order
        FOREIGN KEY (sales_order_id) REFERENCES sales_orders(id) ON DELETE CASCADE;

ALTER TABLE sales_order_lines
    ADD CONSTRAINT fk_sales_order_lines_product
        FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE RESTRICT;

ALTER TABLE sales_order_lines
    ADD CONSTRAINT fk_sales_order_lines_unit
        FOREIGN KEY (product_unit_id) REFERENCES product_units(id) ON DELETE RESTRICT;

-- =============================================================================
-- FOREIGN KEY CONSTRAINTS (Payments & Refunds)
-- =============================================================================

-- Foreign Keys for payment_methods
ALTER TABLE payment_methods
    ADD CONSTRAINT fk_payment_methods_organization
        FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT;

ALTER TABLE payment_methods
    ADD CONSTRAINT fk_payment_methods_ledger_account
        FOREIGN KEY (ledger_account_id) REFERENCES accounts(id) ON DELETE SET NULL;

-- Foreign Keys for payments
ALTER TABLE payments
    ADD CONSTRAINT fk_payments_sale
        FOREIGN KEY (sale_id) REFERENCES sales(id) ON DELETE CASCADE;

ALTER TABLE payments
    ADD CONSTRAINT fk_payments_payment_method
        FOREIGN KEY (payment_method_id) REFERENCES payment_methods(id) ON DELETE RESTRICT;

ALTER TABLE payments
    ADD CONSTRAINT fk_payments_received_by
        FOREIGN KEY (received_by) REFERENCES users(id) ON DELETE RESTRICT;

-- Foreign Keys for payment_transactions
ALTER TABLE payment_transactions
    ADD CONSTRAINT fk_payment_transactions_payment
        FOREIGN KEY (payment_id) REFERENCES payments(id) ON DELETE CASCADE;

-- Foreign Keys for refunds
ALTER TABLE refunds
    ADD CONSTRAINT fk_refunds_sale
        FOREIGN KEY (sale_id) REFERENCES sales(id) ON DELETE RESTRICT;

ALTER TABLE refunds
    ADD CONSTRAINT fk_refunds_payment
        FOREIGN KEY (payment_id) REFERENCES payments(id) ON DELETE SET NULL;



-- =============================================================================
-- FOREIGN KEY CONSTRAINTS (10. Purchasing)
-- =============================================================================

-- Foreign Keys for purchase_orders
ALTER TABLE purchase_orders
    ADD CONSTRAINT fk_purchase_orders_store
        FOREIGN KEY (store_id) REFERENCES stores(id) ON DELETE RESTRICT;

ALTER TABLE purchase_orders
    ADD CONSTRAINT fk_purchase_orders_supplier
        FOREIGN KEY (supplier_id) REFERENCES suppliers(party_id) ON DELETE RESTRICT;

-- Foreign Keys for purchase_order_lines
ALTER TABLE purchase_order_lines
    ADD CONSTRAINT fk_po_lines_purchase_order
        FOREIGN KEY (purchase_order_id) REFERENCES purchase_orders(id) ON DELETE CASCADE;

ALTER TABLE purchase_order_lines
    ADD CONSTRAINT fk_po_lines_product
        FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE RESTRICT;

ALTER TABLE purchase_order_lines
    ADD CONSTRAINT fk_po_lines_product_unit
        FOREIGN KEY (product_unit_id) REFERENCES product_units(id) ON DELETE RESTRICT;

-- Foreign Keys for goods_receipts
ALTER TABLE goods_receipts
    ADD CONSTRAINT fk_goods_receipts_store
        FOREIGN KEY (store_id) REFERENCES stores(id) ON DELETE RESTRICT;

ALTER TABLE goods_receipts
    ADD CONSTRAINT fk_goods_receipts_warehouse
        FOREIGN KEY (warehouse_id) REFERENCES warehouses(id) ON DELETE RESTRICT;

ALTER TABLE goods_receipts
    ADD CONSTRAINT fk_goods_receipts_supplier
        FOREIGN KEY (supplier_id) REFERENCES suppliers(party_id) ON DELETE RESTRICT;

ALTER TABLE goods_receipts
    ADD CONSTRAINT fk_goods_receipts_purchase_order
        FOREIGN KEY (purchase_order_id) REFERENCES purchase_orders(id) ON DELETE SET NULL;

-- Foreign Keys for goods_receipt_lines
ALTER TABLE goods_receipt_lines
    ADD CONSTRAINT fk_gr_lines_goods_receipt
        FOREIGN KEY (goods_receipt_id) REFERENCES goods_receipts(id) ON DELETE CASCADE;

ALTER TABLE goods_receipt_lines
    ADD CONSTRAINT fk_gr_lines_product
        FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE RESTRICT;

ALTER TABLE goods_receipt_lines
    ADD CONSTRAINT fk_gr_lines_product_batch
        FOREIGN KEY (product_batch_id) REFERENCES product_batches(id) ON DELETE SET NULL;

ALTER TABLE goods_receipt_lines
    ADD CONSTRAINT fk_gr_lines_product_unit
        FOREIGN KEY (product_unit_id) REFERENCES product_units(id) ON DELETE RESTRICT;

-- Foreign Keys for purchase_invoices
ALTER TABLE purchase_invoices
    ADD CONSTRAINT fk_purchase_invoices_store
        FOREIGN KEY (store_id) REFERENCES stores(id) ON DELETE RESTRICT;

ALTER TABLE purchase_invoices
    ADD CONSTRAINT fk_purchase_invoices_supplier
        FOREIGN KEY (supplier_id) REFERENCES suppliers(party_id) ON DELETE RESTRICT;

-- Foreign Keys for purchase_invoice_lines
ALTER TABLE purchase_invoice_lines
    ADD CONSTRAINT fk_pi_lines_purchase_invoice
        FOREIGN KEY (purchase_invoice_id) REFERENCES purchase_invoices(id) ON DELETE CASCADE;

ALTER TABLE purchase_invoice_lines
    ADD CONSTRAINT fk_pi_lines_product
        FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE RESTRICT;

ALTER TABLE purchase_invoice_lines
    ADD CONSTRAINT fk_pi_lines_product_batch
        FOREIGN KEY (product_batch_id) REFERENCES product_batches(id) ON DELETE SET NULL;


-- =============================================================================
-- FOREIGN KEY CONSTRAINTS (11. Tax & GST)
-- =============================================================================

-- Foreign Keys for tax_categories
ALTER TABLE tax_categories
    ADD CONSTRAINT fk_tax_categories_organization
        FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT;

-- Foreign Keys for tax_rates
ALTER TABLE tax_rates
    ADD CONSTRAINT fk_tax_rates_category
        FOREIGN KEY (tax_category_id) REFERENCES tax_categories(id) ON DELETE CASCADE;

-- Foreign Keys for tax_documents
ALTER TABLE tax_documents
    ADD CONSTRAINT fk_tax_documents_sale
        FOREIGN KEY (sale_id) REFERENCES sales(id) ON DELETE RESTRICT;

-- Foreign Keys for tax_document_events
ALTER TABLE tax_document_events
    ADD CONSTRAINT fk_tax_doc_events_document
        FOREIGN KEY (tax_document_id) REFERENCES tax_documents(id) ON DELETE CASCADE;



-- =============================================================================
-- FOREIGN KEY CONSTRAINTS (12. Accounting)
-- =============================================================================

-- Foreign Keys for account_groups
ALTER TABLE account_groups
    ADD CONSTRAINT fk_account_groups_organization
        FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT;

ALTER TABLE account_groups
    ADD CONSTRAINT fk_account_groups_parent
        FOREIGN KEY (parent_id) REFERENCES account_groups(id) ON DELETE RESTRICT;

-- Foreign Keys for accounts
ALTER TABLE accounts
    ADD CONSTRAINT fk_accounts_organization
        FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT;

ALTER TABLE accounts
    ADD CONSTRAINT fk_accounts_account_group
        FOREIGN KEY (account_group_id) REFERENCES account_groups(id) ON DELETE RESTRICT;

-- Foreign Keys for cost_centers
ALTER TABLE cost_centers
    ADD CONSTRAINT fk_cost_centers_organization
        FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT;

ALTER TABLE cost_centers
    ADD CONSTRAINT fk_cost_centers_parent
        FOREIGN KEY (parent_id) REFERENCES cost_centers(id) ON DELETE RESTRICT;

-- Foreign Keys for journal_entries
ALTER TABLE journal_entries
    ADD CONSTRAINT fk_journal_entries_organization
        FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT;

ALTER TABLE journal_entries
    ADD CONSTRAINT fk_journal_entries_store
        FOREIGN KEY (store_id) REFERENCES stores(id) ON DELETE RESTRICT;

-- Foreign Keys for journal_entry_lines
ALTER TABLE journal_entry_lines
    ADD CONSTRAINT fk_je_lines_journal_entry
        FOREIGN KEY (journal_entry_id) REFERENCES journal_entries(id) ON DELETE CASCADE;

ALTER TABLE journal_entry_lines
    ADD CONSTRAINT fk_je_lines_account
        FOREIGN KEY (account_id) REFERENCES accounts(id) ON DELETE RESTRICT;

ALTER TABLE journal_entry_lines
    ADD CONSTRAINT fk_je_lines_party
        FOREIGN KEY (party_id) REFERENCES parties(id) ON DELETE RESTRICT;

ALTER TABLE journal_entry_lines
    ADD CONSTRAINT fk_je_lines_cost_center
        FOREIGN KEY (cost_center_id) REFERENCES cost_centers(id) ON DELETE SET NULL;

-- Foreign Keys for accounts_receivable
ALTER TABLE accounts_receivable
    ADD CONSTRAINT fk_ar_customer
        FOREIGN KEY (customer_id) REFERENCES customers(party_id) ON DELETE RESTRICT;

ALTER TABLE accounts_receivable
    ADD CONSTRAINT fk_ar_journal_entry_line
        FOREIGN KEY (journal_entry_line_id) REFERENCES journal_entry_lines(id) ON DELETE CASCADE;

-- Foreign Keys for accounts_payable
ALTER TABLE accounts_payable
    ADD CONSTRAINT fk_ap_supplier
        FOREIGN KEY (supplier_id) REFERENCES suppliers(party_id) ON DELETE RESTRICT;

ALTER TABLE accounts_payable
    ADD CONSTRAINT fk_ap_journal_entry_line
        FOREIGN KEY (journal_entry_line_id) REFERENCES journal_entry_lines(id) ON DELETE CASCADE;

-- =============================================================================
-- FOREIGN KEY CONSTRAINTS (13. Audit, Sync & Events)
-- =============================================================================

-- Foreign Keys for outbox_events
ALTER TABLE outbox_events
    ADD CONSTRAINT fk_outbox_events_organization
        FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT;

-- Foreign Keys for audit_logs
ALTER TABLE audit_logs
    ADD CONSTRAINT fk_audit_logs_organization
        FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT;

ALTER TABLE audit_logs
    ADD CONSTRAINT fk_audit_logs_user
        FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE SET NULL;

ALTER TABLE audit_logs
    ADD CONSTRAINT fk_audit_logs_store
        FOREIGN KEY (store_id) REFERENCES stores(id) ON DELETE SET NULL;

-- Foreign Keys for sync_devices
ALTER TABLE sync_devices
    ADD CONSTRAINT fk_sync_devices_store
        FOREIGN KEY (store_id) REFERENCES stores(id) ON DELETE RESTRICT;

-- Foreign Keys for sync_checkpoints
ALTER TABLE sync_checkpoints
    ADD CONSTRAINT fk_sync_checkpoints_device
        FOREIGN KEY (sync_device_id) REFERENCES sync_devices(id) ON DELETE CASCADE;

-- Foreign Keys for idempotency_keys
ALTER TABLE idempotency_keys
    ADD CONSTRAINT fk_idempotency_keys_device
        FOREIGN KEY (device_id) REFERENCES sync_devices(id) ON DELETE SET NULL;



-- =============================================================================
-- FOREIGN KEY CONSTRAINTS (14. Optional ERP Modules)
-- =============================================================================

-- Foreign Keys for service_jobs
ALTER TABLE service_jobs
    ADD CONSTRAINT fk_service_jobs_store
        FOREIGN KEY (store_id) REFERENCES stores(id) ON DELETE RESTRICT;

ALTER TABLE service_jobs
    ADD CONSTRAINT fk_service_jobs_customer
        FOREIGN KEY (customer_id) REFERENCES customers(party_id) ON DELETE RESTRICT;

-- Foreign Keys for service_job_lines
ALTER TABLE service_job_lines
    ADD CONSTRAINT fk_service_job_lines_job
        FOREIGN KEY (service_job_id) REFERENCES service_jobs(id) ON DELETE CASCADE;

ALTER TABLE service_job_lines
    ADD CONSTRAINT fk_service_job_lines_product
        FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE SET NULL;

-- Foreign Keys for restaurant_tables
ALTER TABLE restaurant_tables
    ADD CONSTRAINT fk_restaurant_tables_store
        FOREIGN KEY (store_id) REFERENCES stores(id) ON DELETE RESTRICT;

-- Foreign Keys for restaurant_orders
ALTER TABLE restaurant_orders
    ADD CONSTRAINT fk_restaurant_orders_store
        FOREIGN KEY (store_id) REFERENCES stores(id) ON DELETE RESTRICT;

ALTER TABLE restaurant_orders
    ADD CONSTRAINT fk_restaurant_orders_session
        FOREIGN KEY (register_session_id) REFERENCES register_sessions(id) ON DELETE RESTRICT;

ALTER TABLE restaurant_orders
    ADD CONSTRAINT fk_restaurant_orders_table
        FOREIGN KEY (table_id) REFERENCES restaurant_tables(id) ON DELETE SET NULL;

-- Foreign Keys for kitchen_orders
ALTER TABLE kitchen_orders
    ADD CONSTRAINT fk_kitchen_orders_restaurant_order
        FOREIGN KEY (restaurant_order_id) REFERENCES restaurant_orders(id) ON DELETE CASCADE;

-- Foreign Keys for employees_attendance
ALTER TABLE employees_attendance
    ADD CONSTRAINT fk_emp_attendance_employee
        FOREIGN KEY (employee_id) REFERENCES employees(id) ON DELETE RESTRICT;

ALTER TABLE employees_attendance
    ADD CONSTRAINT fk_emp_attendance_store
        FOREIGN KEY (store_id) REFERENCES stores(id) ON DELETE RESTRICT;

-- Foreign Keys for salary_runs
ALTER TABLE salary_runs
    ADD CONSTRAINT fk_salary_runs_organization
        FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT;