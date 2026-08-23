ALTER TABLE purchase_invoice_lines
    ADD CONSTRAINT fk_purchase_invoice_lines_goods_receipt_line
        FOREIGN KEY (goods_receipt_line_id) REFERENCES goods_receipt_lines(id) ON DELETE RESTRICT;

ALTER TABLE purchase_return_lines
    ADD COLUMN tax_amount DECIMAL(18,2) NOT NULL DEFAULT 0.00,
    ADD COLUMN cgst_amount DECIMAL(18,2) NOT NULL DEFAULT 0.00,
    ADD COLUMN sgst_amount DECIMAL(18,2) NOT NULL DEFAULT 0.00,
    ADD COLUMN igst_amount DECIMAL(18,2) NOT NULL DEFAULT 0.00,
    ADD COLUMN cess_amount DECIMAL(18,2) NOT NULL DEFAULT 0.00;

ALTER TABLE purchase_return_lines
    ADD CONSTRAINT ck_purchase_return_tax_components_nonnegative CHECK (
        tax_amount >= 0 AND cgst_amount >= 0 AND sgst_amount >= 0 AND igst_amount >= 0 AND cess_amount >= 0
    );

CREATE INDEX idx_purchase_invoice_lines_goods_receipt_line
    ON purchase_invoice_lines(goods_receipt_line_id);
