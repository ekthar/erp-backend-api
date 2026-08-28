-- Refresh-token hardening: rotation lineage and reuse detection.
--
-- Before this migration the token_hash column stored the raw refresh token in cleartext and the
-- same token was returned unchanged on every refresh (no rotation, no reuse detection). From here
-- the application stores only the SHA-256 hash of the token, issues a new token on every refresh,
-- and links each token to its predecessor through a family so that presenting an already-rotated
-- token can revoke the whole lineage.

ALTER TABLE user_refresh_tokens
    ADD COLUMN token_family UUID,
    ADD COLUMN replaced_by_id BIGINT REFERENCES user_refresh_tokens(id) ON DELETE SET NULL,
    ADD COLUMN rotated_at TIMESTAMP WITH TIME ZONE;

-- Existing rows predate rotation: give each its own family so the new lineage logic has a value to
-- work with. Legacy tokens stored the raw value in token_hash; they are revoked here because they
-- can no longer be matched once the application compares SHA-256 hashes, and a cleartext token must
-- not remain usable after the fix ships.
UPDATE user_refresh_tokens
SET token_family = gen_random_uuid(),
    revoked = TRUE
WHERE token_family IS NULL;

ALTER TABLE user_refresh_tokens
    ALTER COLUMN token_family SET NOT NULL;

CREATE INDEX idx_refresh_tokens_family ON user_refresh_tokens(token_family);
