-- Items 54 & 58: database-driven system configuration.
-- Tunables that previously required a code redeploy (or a config-file change + restart) now live
-- in system_configurations. SystemConfigService reads them with the config-file value as the
-- default fallback, refreshes them on a schedule, and exposes them for runtime updates.
CREATE TABLE IF NOT EXISTS system_configurations (
    config_key VARCHAR(120) PRIMARY KEY,
    config_value VARCHAR(500) NOT NULL,
    value_type VARCHAR(20) NOT NULL DEFAULT 'STRING',
    description VARCHAR(300),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT ck_system_configurations_value_type
        CHECK (value_type IN ('STRING', 'INTEGER', 'LONG', 'BOOLEAN'))
);

INSERT INTO system_configurations (config_key, config_value, value_type, description)
VALUES
    ('auth.login.max-attempts', '5', 'INTEGER', 'Maximum failed login attempts before account lockout'),
    ('auth.login.attempt-window-seconds', '900', 'LONG', 'Sliding window for counting failed login attempts'),
    ('auth.login.lock-seconds', '900', 'LONG', 'Account lockout duration after too many failed logins'),
    ('api.pagination.default-page-size', '20', 'INTEGER', 'Default list page size'),
    ('api.pagination.max-page-size', '100', 'INTEGER', 'Maximum list page size'),
    ('jwt.access-token.expiration-ms', '900000', 'LONG', 'JWT access token lifespan in milliseconds'),
    ('communications.email.max-attempts', '5', 'INTEGER', 'Email delivery worker max attempts'),
    ('communications.email.retry-delay-seconds', '60', 'LONG', 'Email delivery retry delay in seconds'),
    ('communications.email.retention-hours', '24', 'INTEGER', 'Retention of terminal email outbox rows in hours'),
    ('communications.sms.max-requests-per-hour', '5', 'INTEGER', 'SMS security notification rate limit per hour'),
    ('communications.sms.max-attempts', '5', 'INTEGER', 'SMS delivery worker max attempts'),
    ('communications.sms.retry-delay-seconds', '60', 'LONG', 'SMS delivery retry delay in seconds'),
    ('barcode.label.default-size', 'MEDIUM', 'STRING', 'Default barcode label size (SMALL, MEDIUM, LARGE)'),
    ('barcode.label.max-items', '50', 'INTEGER', 'Maximum label items per print request'),
    ('barcode.label.max-copies', '100', 'INTEGER', 'Maximum copies per label item')
ON CONFLICT (config_key) DO NOTHING;

INSERT INTO permissions (code, module, description)
VALUES
    ('system-configs:access', 'SYSTEM', 'View system configurations'),
    ('system-configs:manage', 'SYSTEM', 'Update system configurations')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id, data_scope_id)
SELECT r.id, p.id, 2
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.code IN (
      'system-configs:access',
      'system-configs:manage'
  )
ON CONFLICT (role_id, permission_id) DO NOTHING;
