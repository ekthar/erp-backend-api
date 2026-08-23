ALTER TABLE promotion_rules
    ADD COLUMN brand_id BIGINT;

ALTER TABLE promotion_rules
    ADD CONSTRAINT fk_promotion_rules_brand
        FOREIGN KEY (brand_id) REFERENCES brands(id) ON DELETE CASCADE;

CREATE INDEX idx_promotion_rules_brand_id ON promotion_rules(brand_id);
