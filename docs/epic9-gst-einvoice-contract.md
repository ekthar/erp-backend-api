# Epic 9 — GST & E-Invoicing Contract

Epic 9 currently provides a deterministic GST calculator and forward schema for organization/store registrations, tax categories and rates, tax-document snapshots, financial-year invoice sequences, and e-invoice submissions. The schema is tenant-scoped and its new foreign-key constraints protect the GST and e-invoice references. The provider-neutral `EInvoiceProvider` contract and test-profile fake define an integration seam without live credentials or external submission.

The calculator distinguishes CGST/SGST for matching registration and place-of-supply states from IGST for different states. It supports cess, extracts tax backward from tax-inclusive amounts, and rounds each line component to two decimal places using half-up rounding. The calculation model can represent historical HSN/SAC, category, rate, taxable-base, and component snapshots.

The current verified implementation does not yet provide the complete requested GST configuration CRUD, tax-document create/post/revision/cancel lifecycle, tax-line persistence service, financial-year invoice sequence service, or manual e-invoice submit/retry/cancel API. The provider adapter is therefore an explicit foundation, not a claim that IRN requests, acknowledgements, signed QR data, or provider retries are operational. Customer GSTIN, B2B, HSN/SAC, and place-of-supply guards must be enforced by the eventual document workflow rather than inferred from the schema.

The available calculator endpoint is `POST /api/v1/tax/calculate` and requires `tax:calculate`. Seeded permissions and forward schema entries exist for the planned configuration, tax-document, and e-invoice operations, but route availability and lifecycle completion must be verified before client integration.
