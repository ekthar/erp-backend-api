-- V546: add an optional country name column to party_addresses.
--
-- PR review #79: party_addresses carries country_code (ISO-2, NOT NULL, default 'IN')
-- but no free-form country name. This adds the optional country column alongside the
-- existing country_code without touching its behavior or any existing data.

ALTER TABLE party_addresses
    ADD COLUMN IF NOT EXISTS country VARCHAR(100);
