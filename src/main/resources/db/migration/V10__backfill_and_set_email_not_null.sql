-- V10__backfill_and_set_email_not_null.sql

-- 1. Backfill NULL email addresses with unique placeholder emails using the username or ID
UPDATE users
SET email = LOWER(CONCAT(username, '@system.internal'))
WHERE email IS NULL OR email = '';

-- 2. Enforce the NOT NULL constraint on the email column
ALTER TABLE users
    ALTER COLUMN email SET NOT NULL;