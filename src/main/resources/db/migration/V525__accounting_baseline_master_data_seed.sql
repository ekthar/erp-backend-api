-- V525: seed the baseline accounting master data required for module operations
-- (PR review Comment 25). Companion documentation: docs/accounting-baseline.md.
--
-- Three layers are seeded per organization, filling gaps only — anything an organization
-- has already configured (its own groups, accounts, or posting rules) is left untouched:
--
--   1. account_groups   — the five primary classification groups (is_system = TRUE).
--   2. accounts         — the minimum chart of accounts the posting flows expect.
--   3. posting_rules    — the (source_type, rule_key) pairs the accounting event listeners
--                         resolve through PostingRuleResolver: SALE_RETURNED, PAYMENT_CAPTURED,
--                         PAYMENT_REFUNDED, and INVENTORY_ADJUSTED. Sales and purchases keep
--                         their dedicated sales_ledger_mappings / purchase_ledger_mappings
--                         configuration tables and are deliberately not seeded here.
--
-- Posting rules bind to the organization's account holding the given code. Organizations
-- running a pre-existing custom chart of accounts with colliding codes should review the
-- seeded rules in the Posting Rules screen and repoint them as needed.
--
-- Idempotent: NOT EXISTS guards on the natural keys (org+code, org+source+key) make repeated
-- or concurrent application safe; the unique constraints are the backstop. created_by is set
-- to the seeded SUPERADMIN id 1, matching the V93/V524 convention for system-provisioned rows.

INSERT INTO account_groups (organization_id, code, name, group_type, is_system, created_by)
SELECT o.id, g.code, g.name, g.group_type, TRUE, 1
FROM organizations o
CROSS JOIN (VALUES
    ('1000', 'Current Assets', 'ASSET'),
    ('2000', 'Current Liabilities', 'LIABILITY'),
    ('3000', 'Equity', 'EQUITY'),
    ('4000', 'Income', 'INCOME'),
    ('5000', 'Expenses', 'EXPENSE')
) AS g(code, name, group_type)
WHERE NOT EXISTS (
    SELECT 1 FROM account_groups ag
    WHERE ag.organization_id = o.id AND ag.code = g.code
);

INSERT INTO accounts (organization_id, account_group_id, code, name, account_type, is_control_account, created_by)
SELECT o.id, ag.id, a.code, a.name, a.account_type, a.is_control, 1
FROM organizations o
CROSS JOIN (VALUES
    ('1000', '1010', 'Cash',                   'ASSET',     FALSE),
    ('1000', '1020', 'Bank',                   'ASSET',     FALSE),
    ('1000', '1030', 'Accounts Receivable',    'ASSET',     TRUE),
    ('1000', '1040', 'Inventory',              'ASSET',     FALSE),
    ('1000', '2200', 'Input CGST',             'ASSET',     FALSE),
    ('1000', '2210', 'Input SGST',             'ASSET',     FALSE),
    ('1000', '2220', 'Input IGST',             'ASSET',     FALSE),
    ('2000', '2010', 'Accounts Payable',       'LIABILITY', TRUE),
    ('2000', '2100', 'Output CGST',            'LIABILITY', FALSE),
    ('2000', '2110', 'Output SGST',            'LIABILITY', FALSE),
    ('2000', '2120', 'Output IGST',            'LIABILITY', FALSE),
    ('4000', '4010', 'Sales Revenue',          'INCOME',    FALSE),
    ('4000', '4020', 'Sales Returns',          'INCOME',    FALSE),
    ('5000', '5010', 'Inventory Adjustment',   'EXPENSE',   FALSE)
) AS a(group_code, code, name, account_type, is_control)
JOIN account_groups ag ON ag.organization_id = o.id AND ag.code = a.group_code
WHERE NOT EXISTS (
    SELECT 1 FROM accounts ex
    WHERE ex.organization_id = o.id AND ex.code = a.code
);

INSERT INTO posting_rules (organization_id, source_type, rule_key, account_id, created_by)
SELECT o.id, r.source_type, r.rule_key, acc.id, 1
FROM organizations o
CROSS JOIN (VALUES
    ('SALE_RETURNED',        'REVENUE',              '4010'),
    ('SALE_RETURNED',        'RECEIVABLE',           '1030'),
    ('PAYMENT_CAPTURED',     'CASH',                 '1010'),
    ('PAYMENT_CAPTURED',     'RECEIVABLE',           '1030'),
    ('PAYMENT_REFUNDED',     'CASH',                 '1010'),
    ('PAYMENT_REFUNDED',     'RECEIVABLE',           '1030'),
    ('INVENTORY_ADJUSTED',   'INVENTORY',            '1040'),
    ('INVENTORY_ADJUSTED',   'INVENTORY_ADJUSTMENT', '5010')
) AS r(source_type, rule_key, account_code)
JOIN accounts acc ON acc.organization_id = o.id AND acc.code = r.account_code
WHERE NOT EXISTS (
    SELECT 1 FROM posting_rules pr
    WHERE pr.organization_id = o.id
      AND pr.source_type = r.source_type
      AND pr.rule_key = r.rule_key
);
