-- V547: licensing module baseline (offline software licensing, PR feedback #81 follow-up).
--
-- The V99 tables (plans, plan_features, subscriptions, subscription_history, license_keys)
-- existed without any Java consumer. This migration makes the licensing module operational:
-- a grace period on plans, a seeded FREE plan so organizations without a subscription resolve
-- to a data-backed free tier, and permissions for the license endpoints.
--
-- Additive only: no existing rows or schema are modified destructively.

ALTER TABLE plans
    ADD COLUMN IF NOT EXISTS grace_period_days INT NOT NULL DEFAULT 0;

-- Perpetual (FREE / LIFETIME) licenses carry no expiry; V99 declared expires_at NOT NULL.
ALTER TABLE license_keys
    ALTER COLUMN expires_at DROP NOT NULL;

-- Free tier: organizations without any subscription row resolve to this plan.
INSERT INTO plans (code, name, description, billing_cycle, price, currency, trial_days, is_active, is_public, version)
VALUES ('FREE', 'Free', 'Free tier — core features only', 'LIFETIME', 0.00, 'INR', 0, TRUE, TRUE, 1)
ON CONFLICT (code) DO NOTHING;

INSERT INTO permissions (code, module, description)
VALUES
    ('licenses:issue', 'LICENSES', 'Issue and reissue offline license keys'),
    ('licenses:read', 'LICENSES', 'View the organization license and plan'),
    ('licenses:validate', 'LICENSES', 'Validate a license key and record verification'),
    ('licenses:activate', 'LICENSES', 'Activate a license for the caller organization and device')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id, data_scope_id)
SELECT r.id, p.id, 2
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.code IN (
      'licenses:issue',
      'licenses:read',
      'licenses:validate',
      'licenses:activate'
  )
ON CONFLICT (role_id, permission_id) DO NOTHING;
