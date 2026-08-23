-- F-03.3 Units hardening.
-- Unit codes are organization-scoped and normalized to lowercase by the service.

ALTER TABLE units
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE units
    ADD CONSTRAINT ck_units_version_nonnegative CHECK (version >= 0);

ALTER TABLE units
    ADD CONSTRAINT ck_units_code_not_blank CHECK (btrim(code) <> '');

ALTER TABLE units
    ADD CONSTRAINT ck_units_name_not_blank CHECK (btrim(name) <> '');

ALTER TABLE units
    ADD CONSTRAINT ck_units_decimal_scale_nonnegative CHECK (decimal_scale >= 0);

CREATE INDEX idx_units_org_id_desc
    ON units (organization_id, id DESC);

CREATE INDEX idx_units_org_lower_code
    ON units (organization_id, lower(code));

CREATE INDEX idx_units_org_lower_name
    ON units (organization_id, lower(name));
