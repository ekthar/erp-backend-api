ALTER TABLE purchase_return_lines
    ADD COLUMN product_unit_id BIGINT;

ALTER TABLE purchase_return_lines
    ADD CONSTRAINT fk_purchase_return_lines_product_unit
        FOREIGN KEY (product_unit_id) REFERENCES product_units(id) ON DELETE RESTRICT;

CREATE INDEX idx_purchase_return_lines_product_unit
    ON purchase_return_lines(product_unit_id);
