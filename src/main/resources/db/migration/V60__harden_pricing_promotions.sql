ALTER TABLE price_lists
    ADD COLUMN tax_inclusive BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

-- `store_id` remains nullable because Epic 5 supports organization-wide price lists.

ALTER TABLE price_list_items
    ADD COLUMN product_variant_id BIGINT,
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE promotions
    ADD COLUMN stacking_mode VARCHAR(20) NOT NULL DEFAULT 'CONFIGURABLE',
    ADD COLUMN usage_limit BIGINT,
    ADD COLUMN redemption_count BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE price_lists
    ADD CONSTRAINT ck_price_lists_version_nonnegative CHECK (version >= 0),
    ADD CONSTRAINT ck_price_lists_valid_range CHECK (valid_to IS NULL OR valid_from IS NULL OR valid_to > valid_from),
    ADD CONSTRAINT ck_price_lists_currency_base CHECK (currency = upper(currency));

ALTER TABLE price_list_items
    ADD CONSTRAINT fk_price_list_items_variant FOREIGN KEY (product_variant_id) REFERENCES product_variants(id) ON DELETE CASCADE,
    ADD CONSTRAINT ck_price_list_items_price_nonnegative CHECK (price >= 0),
    ADD CONSTRAINT ck_price_list_items_min_qty_positive CHECK (min_qty > 0),
    ADD CONSTRAINT ck_price_list_items_max_qty_valid CHECK (max_qty IS NULL OR max_qty >= min_qty),
    ADD CONSTRAINT ck_price_list_items_version_nonnegative CHECK (version >= 0);

ALTER TABLE promotions
    ADD CONSTRAINT ck_promotions_priority_nonnegative CHECK (priority >= 0),
    ADD CONSTRAINT ck_promotions_valid_range CHECK (valid_to > valid_from),
    ADD CONSTRAINT ck_promotions_usage_limit_positive CHECK (usage_limit IS NULL OR usage_limit > 0),
    ADD CONSTRAINT ck_promotions_redemption_count_nonnegative CHECK (redemption_count >= 0),
    ADD CONSTRAINT ck_promotions_version_nonnegative CHECK (version >= 0),
    ADD CONSTRAINT ck_promotions_stacking_mode CHECK (stacking_mode IN ('BEST_ONLY', 'STACK', 'CONFIGURABLE'));

CREATE UNIQUE INDEX uk_price_list_items_scope
    ON price_list_items(price_list_id, product_id, product_variant_id, product_unit_id, COALESCE(product_batch_id, 0), min_qty);
CREATE INDEX idx_price_list_items_variant ON price_list_items(product_variant_id);
CREATE INDEX idx_promotions_active_validity ON promotions(organization_id, is_active, valid_from, valid_to, priority);
