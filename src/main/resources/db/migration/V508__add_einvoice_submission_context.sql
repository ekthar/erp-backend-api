ALTER TABLE tax_documents
    ADD COLUMN registration_id BIGINT,
    ADD COLUMN customer_gstin VARCHAR(15);

ALTER TABLE tax_documents
    ADD CONSTRAINT fk_tax_documents_registration
        FOREIGN KEY (registration_id) REFERENCES gst_registrations(id) ON DELETE RESTRICT;

CREATE INDEX idx_tax_documents_registration_id ON tax_documents(registration_id);
