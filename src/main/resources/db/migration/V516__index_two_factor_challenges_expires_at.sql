-- Supports the TwoFactorChallengeReaper purge, which deletes rows by expiry
-- (DELETE FROM two_factor_challenges WHERE expires_at <= :cutoff). Without this
-- index the periodic sweep would perform a sequential scan as the table grows.
CREATE INDEX IF NOT EXISTS idx_two_factor_challenges_expires_at
    ON two_factor_challenges (expires_at);
