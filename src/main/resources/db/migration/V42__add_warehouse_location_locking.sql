-- Add explicit optimistic-locking and lifecycle columns for warehouse master data.
ALTER TABLE warehouses
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE warehouse_locations
    ADD COLUMN is_active BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE warehouse_locations
    ADD CONSTRAINT chk_warehouse_locations_version_non_negative
        CHECK (version >= 0);

ALTER TABLE warehouses
    ADD CONSTRAINT chk_warehouses_version_non_negative
        CHECK (version >= 0);
