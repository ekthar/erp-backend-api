# Epic 9 — GST & E-Invoicing Contract

Epic 9 adds a deterministic GST calculator and forward schema for multiple organization/store registrations, effective tax configuration, tax-document lines, invoice-number sequences, and provider submissions. Registration and place-of-supply states are explicit inputs; missing context is rejected. HSN/SAC is mandatory for taxable lines and B2B customer GSTIN is a document-level requirement.

The calculator distinguishes CGST/SGST for matching registration and place-of-supply states from IGST for different states. It supports cess, extracts tax backward from tax-inclusive amounts, and rounds each line component to two decimal places using half-up rounding. Tax document lines preserve the rates, HSN/SAC, category, taxable base, and calculated components as historical snapshots.

Invoice numbering is configurable at register/store and financial-year scope, with sequence reset each financial year. Posted-document correction is revision-based rather than destructive. E-invoice persistence includes idempotency, provider status, IRN, acknowledgement, signed QR, sanitized response, attempt count, and manual retry/cancellation seams. No live provider credentials or external submission is included.

The calculator endpoint is `POST /api/v1/tax/calculate` and requires `tax:calculate`. Additional seeded permissions cover configuration, tax document access/posting, and explicit e-invoice submission/retry/cancellation.
