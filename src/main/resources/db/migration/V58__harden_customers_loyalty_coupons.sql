ALTER TABLE customers
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE customer_groups
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE party_addresses
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE loyalty_accounts
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE coupons
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE customers
    ADD CONSTRAINT ck_customers_credit_limit_nonnegative CHECK (credit_limit >= 0),
    ADD CONSTRAINT ck_customers_credit_days_nonnegative CHECK (credit_days >= 0),
    ADD CONSTRAINT ck_customers_version_nonnegative CHECK (version >= 0);
ALTER TABLE customer_groups
    ADD CONSTRAINT ck_customer_groups_discount_range CHECK (discount_percent >= 0 AND discount_percent <= 100),
    ADD CONSTRAINT ck_customer_groups_version_nonnegative CHECK (version >= 0);
ALTER TABLE party_addresses
    ADD CONSTRAINT ck_party_addresses_version_nonnegative CHECK (version >= 0);
ALTER TABLE loyalty_accounts
    ADD CONSTRAINT ck_loyalty_accounts_points_nonnegative CHECK (points_balance >= 0),
    ADD CONSTRAINT ck_loyalty_accounts_monetary_nonnegative CHECK (monetary_balance >= 0),
    ADD CONSTRAINT ck_loyalty_accounts_version_nonnegative CHECK (version >= 0);
ALTER TABLE coupons
    ADD CONSTRAINT ck_coupons_version_nonnegative CHECK (version >= 0),
    ADD CONSTRAINT ck_coupons_valid_range CHECK (valid_to > valid_from);

CREATE UNIQUE INDEX uk_loyalty_accounts_customer ON loyalty_accounts(customer_id);
CREATE UNIQUE INDEX uk_coupon_redemptions_coupon_sale ON coupon_redemptions(coupon_id, sale_id);
CREATE INDEX idx_loyalty_transactions_account_created ON loyalty_transactions(loyalty_account_id, created_at DESC, id DESC);
CREATE INDEX idx_coupon_redemptions_coupon_redeemed ON coupon_redemptions(coupon_id, redeemed_at DESC);
