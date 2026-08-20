CREATE SEQUENCE IF NOT EXISTS product_auto_barcode_seq
    START WITH 100000000000
    INCREMENT BY 1
    MINVALUE 100000000000;

ALTER TABLE product_barcodes
    ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE product_barcodes
    ADD CONSTRAINT chk_product_barcodes_not_blank
        CHECK (length(btrim(barcode)) > 0);

CREATE INDEX IF NOT EXISTS idx_product_barcodes_product_type
    ON product_barcodes (product_id, barcode_type);

CREATE INDEX IF NOT EXISTS idx_product_barcodes_lookup
    ON product_barcodes (barcode);
