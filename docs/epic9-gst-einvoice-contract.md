# Epic 9 — GST & E-Invoicing Contract

Epic 9 provides tenant-scoped GST registrations, tax categories, effective-dated tax rates, deterministic GST calculation, tax-document lifecycle operations, historical tax-line snapshots, financial-year invoice numbering, and manual e-invoice submission lifecycle endpoints. The schema is tenant-scoped and the GST/e-invoice foreign keys protect organization and document references.

The calculator distinguishes CGST/SGST when the registration state matches the place-of-supply state and IGST when the states differ. It supports cess, extracts tax backward from tax-inclusive amounts, and rounds each line component to two decimal places using half-up rounding. Tax documents persist HSN/SAC, category, rate, taxable-base, and component snapshots so later rate changes do not rewrite historical documents.

The implemented configuration routes are `POST/GET /api/v1/tax/registrations`, `POST/GET /api/v1/tax/categories`, and `POST/GET /api/v1/tax/rates`. Registrations and categories use optimistic version checks for deactivation, and rates reject overlapping effective periods for the same category and component. All configuration queries enforce the current organization context.

The document routes are `POST /api/v1/tax/documents`, `PUT /api/v1/tax/documents/{id}/revision`, `POST /api/v1/tax/documents/{id}/post`, and `POST /api/v1/tax/documents/{id}/cancel`. Only generated documents may be revised; posted history is not overwritten. Document creation requires an organization-owned active GST registration and persists the calculated tax lines atomically with the header.

The e-invoice routes are `POST /api/v1/tax/e-invoices/submit`, `POST /api/v1/tax/e-invoices/retry`, `POST /api/v1/tax/e-invoices/{taxDocumentId}/cancel`, and `GET /api/v1/tax/e-invoices/{taxDocumentId}`. Submission records use idempotency keys, attempt counts, retryable failure state, and persisted provider response fields. The provider-neutral `EInvoiceProvider` contract and test-profile fake support deterministic lifecycle tests.

A production provider is not enabled by default. Real IRN submission still requires the selected provider’s sandbox credentials, taxpayer configuration, request-encryption/session-key contract, and an end-to-end sandbox test. The backend fails closed when no provider is configured rather than treating the fake provider as a live government integration. Customer GSTIN/B2B-specific validation and richer invoice-context validation should be added when the business invoice source supplies those fields.
