-- V556: field-level PII encryption storage + refresh-session metadata.
--
-- (a) PII ciphertext capacity. parties.phone and parties.email (the contact columns
-- shared by customers and suppliers) are now encrypted at the application layer with
-- AES-256-GCM: the stored value is base64( 12-byte IV || ciphertext || 16-byte tag ).
-- A 30/150-character plaintext column cannot hold that envelope for realistic inputs,
-- so both columns are widened to VARCHAR(500). The widest realistic ciphertext for the
-- longest allowed input (150-char email: 162 bytes plaintext -> ~178 IV+ct+tag bytes
-- -> ~240 base64 chars) fits comfortably; 500 leaves headroom for future algorithms.
-- Legacy rows keep their plaintext values and remain readable (decrypt passthrough).
ALTER TABLE parties
    ALTER COLUMN phone TYPE VARCHAR(500),
    ALTER COLUMN email TYPE VARCHAR(500);

-- (b) Refresh-session metadata for the /api/v1/sessions management endpoints.
-- device_name is the client-supplied friendly device label (optional, sent on refresh);
-- last_used_at records when the session last minted tokens. Both are additive and
-- nullable: existing rows keep NULL and the application falls back to device_info /
-- created_at for display.
ALTER TABLE user_refresh_tokens
    ADD COLUMN IF NOT EXISTS device_name VARCHAR(120),
    ADD COLUMN IF NOT EXISTS last_used_at TIMESTAMP WITH TIME ZONE;

-- Backfill so the sessions list can show meaningful "last used" values for rows that
-- predate the column.
UPDATE user_refresh_tokens
SET last_used_at = created_at
WHERE last_used_at IS NULL;
