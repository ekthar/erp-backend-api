-- Progressive onboarding: a tenant can be created with only a company name and the
-- first administrator. The remaining business details (legal name, phone, address,
-- GST registration) are collected after sign-in. `onboarding_completed_at` records
-- when that activation step finished so the UI can show the setup checklist and a
-- future billing/limit job can treat incomplete tenants differently.
ALTER TABLE organizations
    ADD COLUMN IF NOT EXISTS onboarding_completed_at TIMESTAMPTZ;

COMMENT ON COLUMN organizations.onboarding_completed_at IS
    'When the post-signup business-profile activation was completed; NULL for a workspace that is still in progressive onboarding.';

-- Organizations that predate progressive onboarding were created through the full
-- internal onboarding flow (or an earlier full public form), so they are complete.
UPDATE organizations
SET onboarding_completed_at = COALESCE(created_at, NOW())
WHERE onboarding_completed_at IS NULL;

CREATE INDEX IF NOT EXISTS idx_organizations_onboarding_completed_at
    ON organizations (onboarding_completed_at);
