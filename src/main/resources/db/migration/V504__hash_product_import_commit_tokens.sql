-- Commit tokens are now stored as SHA-256 hashes; raw tokens are only ever
-- returned once in the preview response.

ALTER TABLE product_import_batches
    ALTER COLUMN commit_token TYPE VARCHAR(64);

UPDATE product_import_batches
SET commit_token = encode(sha256(commit_token::text::bytea), 'hex')
WHERE char_length(commit_token) = 36;

-- Previews written before token hardening still carry the raw commitToken
-- inside the serialized preview JSON. Redact it at rest. Malformed rows are
-- skipped rather than failing this forward-only migration.
DO $$
DECLARE
    batch RECORD;
BEGIN
    FOR batch IN
        SELECT id, preview_json FROM product_import_batches
        WHERE preview_json LIKE '%"commitToken"%'
    LOOP
        BEGIN
            UPDATE product_import_batches
            SET preview_json = (batch.preview_json::jsonb - 'commitToken')::text
            WHERE id = batch.id;
        EXCEPTION WHEN OTHERS THEN
            NULL;
        END;
    END LOOP;
END $$;
