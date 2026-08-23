ALTER TABLE product_barcodes
    ADD CONSTRAINT uk_product_barcodes_product_type
        UNIQUE (product_id, barcode_type);
