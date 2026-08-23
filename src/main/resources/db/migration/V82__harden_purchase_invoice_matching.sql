CREATE UNIQUE INDEX uk_purchase_invoices_org_supplier_invoice_no
    ON purchase_invoices (organization_id, supplier_id, invoice_no);

CREATE INDEX idx_purchase_invoice_lines_receipt_line
    ON purchase_invoice_lines (goods_receipt_line_id);

ALTER TABLE purchase_invoices
    ADD CONSTRAINT ck_purchase_invoices_invoice_no_not_blank
    CHECK (length(btrim(invoice_no)) > 0);
