# Epic 9 — GST and E-Invoicing

## 1. Overview

Epic 9 calculates GST, stores tenant GST configuration, creates tax documents from completed sales, preserves tax-line history, manages invoice numbering by financial year, and tracks a provider-neutral e-invoice submission lifecycle. It distinguishes CGST/SGST when registration and place-of-supply states match and IGST when they differ. Cess and tax-inclusive inputs are handled by the tax calculation service.

The local lifecycle is implemented. A tax document requires a completed sale and an active organization/store GST registration. Only generated documents can be revised; posting and cancellation use lifecycle states. E-invoice submission is restricted to posted documents and uses an idempotency key. Real NIC/GSP submission is not implemented because the repository lacks provider credentials, certificates, exact onboarding configuration, and a selected provider’s complete contract.

## 2. Beginner explanation

A GST registration identifies the tax registration used by a store. A tax category identifies HSN/SAC and a category code. A tax rate is effective during a date range. The tax calculator receives a registration state, place-of-supply state, and lines, then returns tax components. A tax document stores the calculation as a historical snapshot so a later rate change cannot rewrite an old invoice.

An e-invoice submission is a local record of an attempt to send a posted tax document to a provider. The provider interface is deliberately small and provider-neutral. `FakeEInvoiceProvider` supports deterministic tests; it is not a government integration.

## 3. Architecture and flow

```mermaid
flowchart LR
    Client --> Security[JWT and tax authorities]
    Security --> TaxController[TaxController]
    TaxController --> Config[TaxConfigurationService]
    TaxController --> Documents[TaxDocumentService]
    TaxController --> Calculator[TaxService]
    Config --> ConfigRepos[Registration/category/rate repositories]
    Documents --> SaleDB[(sales table)]
    Documents --> TaxRepos[Tax document and submission repositories]
    Documents --> Provider[EInvoiceProvider seam]
    ConfigRepos --> DB[(PostgreSQL)]
    TaxRepos --> DB
    Provider --> External[Fake provider or future NIC/GSP adapter]
```

## 4. Files and routes

| File | Responsibility |
|---|---|
| `tax/application/dto/TaxDto.java` | Calculation, registration, category, rate, document, revision, cancellation, submission, and response records. |
| `tax/application/service/TaxService.java` | GST component calculation, inclusive-tax extraction, cess, rounding, and line mapping. |
| `tax/application/service/TaxConfigurationService.java` | Registration/category/rate create/list/deactivate lifecycle. |
| `tax/application/service/TaxDocumentService.java` | Document create/revise/post/cancel and e-invoice submit/retry/cancel/status orchestration. |
| `tax/application/service/EInvoiceProvider.java` | Provider-neutral submission contract. |
| `tax/application/service/FakeEInvoiceProvider.java` | Test-profile provider implementation. |
| `tax/domain/model/*.java` | Registration, category, rate, document, tax-line, and submission models. |
| `tax/domain/repository/*.java` | Persistence ports. |
| `tax/infrastructure/persistence/jooq/*.java` | PostgreSQL/jOOQ repository adapters. |
| `tax/presentation/rest/TaxController.java` | Tax and e-invoice HTTP routes. |
| `tax/presentation/rest/TaxExceptionHandler.java` | Tax-specific structured errors. |

Routes are `POST /api/v1/tax/calculate`; registration POST/GET and delete; category POST/GET and delete; rate POST/GET; document POST, revision PUT, post POST, cancel POST; e-invoice submit/retry/cancel/status routes as declared by `TaxController`.

## 5. Execution flows

Configuration creation resolves organization context, normalizes the request, validates GSTIN/store ownership or category/rate rules, checks duplicates/overlaps, calls the repository port, and maps the returned domain model. Deactivation uses an expected version and fails on a stale row.

Document creation queries the organization-owned sale, requires `COMPLETED`, verifies the active registration belongs to the sale store, rejects a second document for the sale, calls `TaxService.calculate`, allocates an invoice number using the organization/store/registration/financial-year sequence, inserts the document header, inserts calculated tax lines, writes a document event, and audits the operation. The tax lines are values returned by the calculator, not raw request values.

Revision loads a generated document, verifies its lifecycle state and active registration, recalculates tax, updates totals/version, replaces lines, writes an event, and audits. Posting and cancellation use optimistic state updates. E-invoice submission verifies the document is posted, checks idempotency/submission state, calls the provider seam when available, persists provider result/attempt state, and exposes local status. Retry is controlled by the stored submission state.

## 6. Tax calculation details

`TaxService` normalizes state/component values, validates non-negative amounts and rates, determines intra-state versus inter-state treatment, calculates CGST/SGST or IGST, calculates cess, and rounds component amounts to two decimals using half-up behavior. For tax-inclusive inputs it extracts the taxable base before calculating components. The response contains line results and totals used by document persistence.

The tax document repository persists HSN/SAC, tax category code, rate, taxable amount, each component rate/amount, and header totals. This is a historical snapshot rather than a live join to current rates.

## 7. Database, security, and errors

`V62__harden_gst_einvoice.sql`, `V63__seed_gst_einvoice_permissions.sql`, and `V72__seed_tax_lifecycle_permissions.sql` establish the core schema, permission seeds, document lifecycle permissions, submission state, idempotency, and related constraints. Invoice numbering is allocated in the document repository using the financial-year sequence structure.

All repository queries carry organization context. Controllers enforce authorities. Known errors include invalid GSTIN, missing active registration/category/document, duplicate category/document/submission, overlapping rates, invalid state transition, version conflict, invalid tax data, and provider not configured. `TaxExceptionHandler` maps these to not-found, conflict, bad-request, or service-unavailable responses.

The current persisted submission model contains local status, attempt count, IRN/acknowledgement and signed values supported by the adapter. It does not prove all provider-specific payload and status fields are available.

## 8. External integration boundary

`EInvoiceProvider` is the only external seam. The fake provider is suitable for deterministic service tests, not production. The real adapter must be supplied with the selected provider’s authentication, encryption/session-key, request schema, response schema, retry/idempotency, cancellation, and status contract. No algorithm or credential is invented by this repository. Until configured, the service fails closed rather than treating the fake provider as live.

## 9. Tests and gaps

`TaxServiceTest` covers GST direction, multiple lines, cess, tax-inclusive arithmetic, rounding, invalid states, and calculation mappings. The application-context test validates migrations. The service lifecycle has local unit coverage but lacks real provider contract tests, complete controller authorization tests, provider timeout/rate-limit tests, signed QR verification, status polling, and full B2B/customer-GSTIN rules.

## 10. Modification guide and summaries

Change calculation rules in `TaxService` and test every component/rounding boundary. Change configuration in `TaxConfigurationService` and its repository ports. Change document lifecycle in `TaxDocumentService`; keep posted history immutable and use versioned transitions. Change provider behavior by implementing `EInvoiceProvider` from the actual vendor contract, not by extending the fake with guessed fields. Add forward migrations for persistence changes.

Remember: GST calculation, tax snapshot, document lifecycle, and provider submission are separate stages. Technically, Epic 9 is a tenant-scoped Spring/jOOQ tax subsystem with decimal calculation, snapshot persistence, versioned document lifecycle, invoice sequences, and a provider-neutral submission state machine. Production e-invoicing remains externally blocked.

## References

[1]: ../../src/main/java/com/none/erp/tax/application/service/TaxService.java
[2]: ../../src/main/java/com/none/erp/tax/application/service/TaxDocumentService.java
[3]: ../../src/main/java/com/none/erp/tax/application/service/EInvoiceProvider.java
[4]: ../../src/main/java/com/none/erp/tax/infrastructure/persistence/jooq/JooqTaxDocumentRepository.java
[5]: ../../src/main/resources/db/migration/V62__harden_gst_einvoice.sql
[6]: ../../src/test/java/com/none/erp/tax/application/service/TaxServiceTest.java

## 11. ClearTax GSP implementation

The repository now contains a disabled-by-default ClearTax government-compatible GSP adapter. ClearTax is listed on the GST e-Invoice portal’s GSP/ERP list, and its documented government-compatible APIs expose Generate IRN at `POST /einv/v1/govt/api/Invoice/` and cancellation at `POST /einv/v1/govt/api/Cancel`. The adapter uses the workspace token supplied by ClearTax, sends the seller GSTIN as the tenant-scoped provider identity, stores acknowledgement and provider response data, and classifies transport/server failures as retryable.

A tax document captures its selected GST registration and customer GSTIN at creation time. Submission builds the provider payload only from server-owned sale, tax-document, registration, store, address, party, product, unit, and line data. Required identity, address, state-code, HSN/SAC, quantity, unit, and total-reconciliation checks fail closed rather than inventing provider values. Existing committed migrations remain immutable; `V508__add_einvoice_submission_context.sql` adds the new document context.

Configuration is environment-only and remains disabled unless explicitly enabled:

```text
CLEARTAX_EINVOICE_ENABLED=false
CLEARTAX_EINVOICE_BASE_URL=https://api-sandbox.clear.in
CLEARTAX_EINVOICE_AUTH_TOKEN=replace-with-cleartax-workspace-token
CLEARTAX_EINVOICE_CONNECT_TIMEOUT_SECONDS=10
CLEARTAX_EINVOICE_REQUEST_TIMEOUT_SECONDS=30
CLEARTAX_EINVOICE_BRANCH=
```

The adapter supports Generate IRN and provider-backed IRN cancellation. Real sandbox contract tests still require a ClearTax workspace token, approved test GSTINs, provider onboarding, and confirmation of the current workspace routing and API contract. No live provider transaction was executed by this implementation.

References: [ClearTax GSP API reference](https://docs.cleartax.in/cleartax-docs/e-invoicing-gsp-api/e-invoicing-gsp-api-reference), [ClearTax Generate IRN](https://docs.cleartax.in/cleartax-docs/e-invoicing-api/e-invoicing-api-reference/govt-compatible-apis/generate-irn), [ClearTax Cancel IRN](https://docs.cleartax.in/cleartax-docs/e-invoicing-api/e-invoicing-api-reference/govt-compatible-apis/cancel-irn), [GST e-Invoice GSP list](https://einvoice1.gst.gov.in/Others/GSPSLIST).

## 12. Retention and retry semantics

`e_invoice_submissions` rows are statutory tax records and are retained for at least 72 months; they are intentionally excluded from any scheduled purge. The provider response JSON stored in `response_json` therefore persists long-term by design. Submission uses an atomic status claim (`PENDING`/`RETRYABLE_FAILURE` -> `SUBMITTING`, with stale-claim takeover after 10 minutes) so concurrent requests cannot both reach the provider; because IRNs are deterministic hashes of invoice content, a retry after a mid-air failure resolves to the same IRN. Buyer details on the payload prefer explicit BILLING party addresses over default or shipping addresses.
