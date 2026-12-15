# N-ONE ERP Backend API

This repository contains a multi-tenant ERP backend for retail and point-of-sale workflows. It exposes versioned REST APIs for catalog, warehouse, inventory, sales, customers, loyalty, coupons, pricing, GST/tax documents, purchasing, authentication, and payment records. The implementation is a Spring Boot application using Java 25, PostgreSQL, jOOQ, Flyway, Redis support, JWT security, and S3-compatible product-image storage.

The Java package namespace is `com.none.erp`. The Maven coordinates are `com.none:erp-backend:0.0.1-SNAPSHOT`.

## Scope and implementation status

The repository contains the backend implementation for Epics 3 through 10. The core workflows are present, but “implemented” does not mean that every production integration or enterprise test category is complete. In particular, Epic 6 payment/refund integration is a boundary owned by the payment workstream, and production NIC/GSP e-invoice connectivity requires a real provider contract, credentials, certificates, and sandbox verification.

The source code is the authority for behavior. The detailed walkthroughs in [`docs/epics/`](docs/epics/) describe the current implementation and explicitly identify behavior that could not be verified or remains incomplete.

## Technology and architecture

The application uses a modular monolith structure. Each business module generally contains application DTOs and services, domain models and repository ports, jOOQ persistence adapters, and REST controllers. PostgreSQL is the source of truth for business data. Flyway applies the SQL migrations in `src/main/resources/db/migration`.

| Concern | Repository implementation |
|---|---|
| Application entry point | `src/main/java/com/none/erp/ErpBackendApplication.java` |
| REST API | Spring MVC controllers under `*/presentation/rest` |
| Business orchestration | Services under `*/application/service` |
| Persistence ports | Interfaces under `*/domain/repository` |
| PostgreSQL access | jOOQ repositories under `*/infrastructure/persistence/jooq` |
| Database migrations | `src/main/resources/db/migration` |
| Authentication | JWT filter and token service under `shared/infrastructure/security` |
| Authorization | Spring method security with permission authorities |
| Tenant context | `CurrentUserContext` and organization-scoped repository predicates |
| Audit trail | `shared/infrastructure/audit/AuditLogWriter` |
| Object storage | S3 adapter under `image/infrastructure/storage/s3` |
| API description | SpringDoc/OpenAPI configuration |
| Test infrastructure | JUnit, Mockito, Spring test support, and PostgreSQL Testcontainers |

## Repository layout

```text
src/main/java/com/none/erp/
├── auth/          Authentication, JWT, refresh tokens
├── product/       Products and catalog identity
├── variant/       Product variants
├── barcode/       Product barcode management
├── batch/         Batch, manufacture, and expiry data
├── image/         Product-image validation and S3 storage
├── category/      Hierarchical product categories
├── brand/         Product brands
├── unit/          Units of measure
├── warehouse/     Warehouses
├── location/      Warehouse locations
├── inventory/     Stock balances and movements
├── adjustment/    Stock adjustments
├── transfer/      Inter-warehouse transfers
├── register/      POS registers and sessions
├── sale/          Sales, completion, returns, and payment boundary
├── customer/      Customers, groups, and addresses
├── loyalty/       Loyalty accounts and point transactions
├── coupon/        Coupon validation and redemption
├── pricing/       Price lists and promotions
├── tax/           GST calculation, tax documents, and e-invoice lifecycle
├── purchasing/    Purchase orders, receipts, invoices, and returns
├── payment/       Payment records, transactions, and refunds
└── shared/        Security, audit, errors, configuration, and utilities
```

Tests are under `src/test/java/com/none/erp` and follow the module/application-service structure. The test suite includes focused unit tests and an application-context test that starts PostgreSQL through Testcontainers and applies Flyway migrations.

## Requirements

The verified build configuration specifies Java 25. Docker is required for the Testcontainers integration test and for the optional local PostgreSQL/Redis Compose services. Maven can be used directly, but the repository includes the Maven wrapper (`mvnw` and `mvnw.cmd`).

## Configuration

The default `application.properties` reads database credentials and the JWT signing key from environment variables. The runtime properties are:

| Property | Environment variable | Default or requirement |
|---|---|---|
| `spring.datasource.url` | `DATABASE_URL` | Defaults to the local `my_erp_app` JDBC URL. |
| `spring.datasource.username` | `DATABASE_USERNAME` | No default; provide a value at runtime. |
| `spring.datasource.password` | `DATABASE_PASSWORD` | No default; provide a value at runtime. |
| `jwt.secret` | `JWT_SECRET` | Required and must satisfy the token service’s minimum key-length validation. |
| `storage.s3.endpoint` | `S3_ENDPOINT` | Optional; empty by default. |
| `storage.s3.region` | `S3_REGION` | Defaults to `us-east-1`. |
| `storage.s3.bucket` | `S3_BUCKET` | Optional in the default profile; image operations require a usable bucket. |
| `storage.s3.public-base-url` | `S3_PUBLIC_BASE_URL` | Optional. |
| `storage.s3.path-style-access` | `S3_PATH_STYLE_ACCESS` | Defaults to `false`. |
| `storage.s3.max-image-size-bytes` | `S3_MAX_IMAGE_SIZE_BYTES` | Defaults to `10000000`. |

The repository also contains `application-dev.properties` for local development and `docker-compose.yml` for PostgreSQL and Redis. Treat the development credentials and JWT value in that profile as local-development configuration only; they must not be reused for deployed environments.

## Running local infrastructure

The repository’s Compose file defines PostgreSQL 16 and Redis 7 with health checks. Start them with:

```bash
docker compose up -d
```

The service can then be started with the development profile using the Maven wrapper. On Windows use `mvnw.cmd` instead of `./mvnw`.

```bash
export JWT_SECRET="replace-with-a-secret-at-least-32-characters-long"
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

The API uses port 8080 by default. SpringDoc exposes `/swagger-ui.html` and `/v3/api-docs` when the application is running. The exact security and route behavior is documented in the Epic walkthroughs and controllers; do not infer authorization from the README alone.

## Build and test commands

The following commands are supported by the repository’s Maven wrapper:

```bash
# Compile and run the complete test suite
./mvnw clean test -Dstorage.s3.bucket=test-bucket

# Validate the Maven model without running tests
./mvnw validate

# Run one focused test class
./mvnw test -Dtest="PurchasingServiceTest"
```

The integration test needs Docker because it starts PostgreSQL with Testcontainers. The verified full-suite result on the local integration branch is 112 tests passing with zero failures, errors, or skips. That result does not replace provider contract testing, load testing, penetration testing, or complete endpoint-matrix testing.

## Epic map

| Epic | Main implementation packages | Primary responsibility |
|---|---|---|
| 3 | `product`, `variant`, `barcode`, `batch`, `image`, `category`, `brand`, `unit` | Product identity, classification, units, media, and catalog administration. |
| 4 | `warehouse`, `location`, `inventory`, `adjustment`, `transfer` | Warehouse structure and auditable stock movement. |
| 5 | `register`, `sale` | POS sales, reservation, completion, returns, voiding, and price authority. |
| 6 | `payment` plus `sale/SalePaymentPort` | Payment records, transactions, refunds, and the payment boundary used by sales. |
| 7 | `customer`, `loyalty`, `coupon` | Customer records, groups, loyalty points, coupons, and redemptions. |
| 8 | `pricing`, with coupon and catalog classification dependencies | Price lists, customer-group prices, quantity tiers, promotions, and calculation preview. |
| 9 | `tax` | GST calculation, tax snapshots, tax documents, invoice numbering, and provider-neutral e-invoice lifecycle. |
| 10 | `purchasing` | Purchase orders, approval, receipts, invoices, landed cost, returns, inventory, and payable posting. |

The detailed documentation is indexed in [`docs/epics/README.md`](docs/epics/README.md). Each Epic document distinguishes current code from intended or unavailable behavior.

## Cross-Epic data flow

```mermaid
flowchart LR
    Catalog[Epic 3 catalog] --> Inventory[Epic 4 inventory]
    Inventory --> Sales[Epic 5 sales]
    Register[Register and session] --> Sales
    Sales --> Payment[Epic 6 payment boundary]
    Customer[Epic 7 customer and loyalty] --> Sales
    Coupon[Epic 7 coupons] --> Pricing[Epic 8 pricing preview]
    Pricing --> Sales
    Sales --> Tax[Epic 9 tax document]
    Catalog --> Purchasing[Epic 10 purchasing]
    Purchasing --> Inventory
    Purchasing --> Tax
```

This diagram represents repository-level relationships, not an assertion that every possible business workflow is fully integrated. For example, the current sale contract validates authoritative backend prices but does not yet persist a complete PricingService quote snapshot.

## Security and data-integrity principles visible in the code

Requests are authenticated through JWT middleware except for explicitly public authentication, health, and API-documentation routes. Controllers use permission authorities such as `products:read` or `purchasing:approve`, and services resolve organization context through `CurrentUserContext`. Repositories include organization predicates for tenant-scoped access.

Financial and inventory workflows use Spring transactions, PostgreSQL constraints, optimistic version checks, and auditable movement/event records where implemented. Monetary values use `BigDecimal`; the tax and pricing paths use two-decimal half-up rounding where specified by their services. Posted or completed history is generally corrected through lifecycle operations rather than destructive overwrites.

## Known boundaries

The repository does not contain a production NIC/GSP implementation. `EInvoiceProvider` is a provider-neutral seam and `FakeEInvoiceProvider` supports deterministic tests. Real authentication, encryption, signed QR validation, provider status polling, cancellation, and sandbox contract tests require provider documentation and credentials.

Epic 6 payment/refund integration is intentionally not changed by the integration hardening work. The sale module exposes a payment port so the payment implementation can be connected without making the sales module depend directly on payment persistence.

## Further documentation

Start with [`docs/epics/README.md`](docs/epics/README.md), then open the Epic document that matches the feature being changed. The Epic files contain file maps, route inventories, execution flows, database notes, test coverage, edge cases, security considerations, and explicit unresolved items.

## Excel product import and purchasing export

The product Excel workflow is preview-first and non-destructive. Upload an `.xlsx` workbook to `POST /api/v1/products/import/preview`; the service validates headers, required fields, length limits, strict boolean values, duplicate SKUs, duplicate barcodes, existing SKU/barcode conflicts, possible duplicate names, and optional category/subcategory references. Category codes are preferred; name-only resolution is accepted only when unique, and a subcategory must be an active child of the selected category. The response groups duplicate rows and identifies which rows are importable, warning-only, or rejected without modifying product data.

After review, use `GET /api/v1/products/import/{id}/rows` for filtered/sorted preview rows and `PATCH /api/v1/products/import/{id}/rows/category` to assign an existing category/subcategory to selected pending rows. Bulk assignment is protected by an optimistic `expectedPreviewVersion` and changes only the preview until commit. Commit with `POST /api/v1/products/import/{id}/commit?confirm=true&commitToken=<token>`. Preview commit tokens expire after 30 minutes, are stored only as SHA-256 hashes, and prevent unauthorised or stale replay. Existing products are never updated or deleted. Each approved row is created in its own transaction, so a conflicting row is skipped without failing the rest of the batch. Each imported product receives an automatic barcode; a supplied manual barcode is retained only when it is unique. Barcode and product creation occur through the existing transactional product workflow. Duplicate product names are warnings, while duplicate or already-used barcodes are blocking conflicts. An uploaded workbook is recorded as an auditable import batch with durable row, issue, and outcome records (`outcome_status`, `outcome_code`, `created_product_id`) for post-import reconciliation; validation results can be downloaded from `GET /api/v1/products/import/{id}/errors`. It is not converted into an inventory product batch.

Download the official template from `GET /api/v1/products/import/template`. Normal product create/update requests also expose optional `categoryId` and `brandId`; the service validates that references belong to the current organization and are active. Product exports are available from `GET /api/v1/products/export`. Tenant-scoped purchase-order exports are available from `GET /api/v1/purchasing/purchase-orders/export`, while `GET /api/v1/purchasing/export` produces a multi-sheet workbook for purchase orders, goods receipts, purchase invoices, and purchase returns. Both purchasing endpoints accept optional `storeId`, `supplierId`, and `status` filters. New Excel-related permissions and import metadata use forward Flyway migrations beginning at `V500`, with category-aware preview assignments in `V503`.

## Transactional email and future SMS

The branch `feat/ses-transactional-notifications` adds a provider-neutral communications boundary. Amazon SES is the email adapter, while SMS remains an interface and durable-outbox capability until an SMS provider is selected.

Password-reset requests use `POST /api/v1/auth/forgot-password` and always return the same message whether or not the email exists, reducing account-enumeration risk. A successful request creates a cryptographically random token, stores only its SHA-256 hash, invalidates older active reset tokens for the user, and queues an email. The token is single-use, expires according to `PASSWORD_RESET_TOKEN_MINUTES`, and a successful password reset revokes all refresh sessions. Password reset completion uses `POST /api/v1/auth/reset-password`.

Admin-created users receive an asynchronous account-created email after the user row is saved. The email never contains a password.

Public self-registration uses progressive onboarding at `POST /api/v1/onboarding/register`. The request asks for only four fields — company name, administrator name, work email, and password — and creates a real, immediately usable workspace: a generated organization code, standard chart of accounts, system roles, a first store, and the first Organization Admin using the customer's email and password, so the customer can sign in right away through `POST /api/v1/auth/login`. Legal name, phone, address, and GST details are deliberately not collected at signup; `organizations.onboarding_completed_at` (migration `V568__organization_onboarding_state.sql`) stays `NULL` and the workspace shows a setup reminder until the signed-in Organization Admin activates the business profile with `POST /api/v1/onboarding/complete-profile` (requires `organizations:update`). Activation reuses the existing address, store-profile, and GST-registration flows, derives the state code from a supplied GSTIN, and is idempotent — retrying keeps the first completion timestamp and reuses an existing registration for the same store and GSTIN. The internal super-admin organization-creation flow (`POST /api/v1/organizations`) is unchanged: it collects the full business profile up front and marks onboarding complete immediately. Mandatory email verification is not enabled.

Communication messages are persisted in `communication_outbox` by Flyway migration `V506__create_communication_outbox.sql`. A scheduled worker claims due messages with PostgreSQL row locks, sends email through SES, records the provider message ID, retries transient failures, and marks permanent failures without logging message bodies or credentials. Delivery is disabled by default until SES configuration is supplied.

| Property | Environment variable | Default or requirement |
|---|---|---|
| `communications.email.enabled` | `COMMUNICATIONS_EMAIL_ENABLED` | `false`; set to `true` only after SES setup. |
| `communications.email.region` | `AWS_SES_REGION` | `us-east-1`; use the SES region where the sending identity is verified. |
| `communications.email.from` | `AWS_SES_FROM` | Required when SES is enabled, for example `no-reply@example.com`. |
| `communications.email.reply-to` | `AWS_SES_REPLY_TO` | Optional monitored support address. |
| `communications.email.frontend-base-url` | `APP_FRONTEND_BASE_URL` | `http://localhost:3000`; used to build sign-in and password-reset links. |
| `communications.email.worker-enabled` | `COMMUNICATIONS_EMAIL_WORKER_ENABLED` | `true`; disable during maintenance if required. |
| `communications.email.max-attempts` | `COMMUNICATIONS_EMAIL_MAX_ATTEMPTS` | `5`. |
| `communications.email.retry-delay-seconds` | `COMMUNICATIONS_EMAIL_RETRY_DELAY_SECONDS` | `60`. |
| `communications.email.retention-hours` | `COMMUNICATIONS_EMAIL_RETENTION_HOURS` | `24`; terminal outbox rows (including message bodies such as password-reset links) are purged after this window. Set `0` to disable purging. |
| `communications.sms.enabled` | `COMMUNICATIONS_SMS_ENABLED` | `false`; no SMS is sent unless a concrete adapter is configured. |
| `communications.sms.country` | `COMMUNICATIONS_SMS_COUNTRY` | `IN`; only Indian numbers are accepted on this branch. |
| `communications.sms.provider` | `COMMUNICATIONS_SMS_PROVIDER` | `none`; vendor-neutral default. |
| `communications.sms.max-requests-per-hour` | `COMMUNICATIONS_SMS_MAX_REQUESTS_PER_HOUR` | `5` per normalized recipient. |
| `communications.sms.worker-enabled` | `COMMUNICATIONS_SMS_WORKER_ENABLED` | `true`; the worker still requires an enabled provider adapter. |
| `communications.sms.worker-fixed-delay-ms` | `COMMUNICATIONS_SMS_WORKER_FIXED_DELAY_MS` | `5000`. |
| `communications.sms.max-attempts` | `COMMUNICATIONS_SMS_MAX_ATTEMPTS` | `5`. |
| `communications.sms.retry-delay-seconds` | `COMMUNICATIONS_SMS_RETRY_DELAY_SECONDS` | `60`. |

Password-reset requests are silently throttled to 5 email attempts per account per hour; the endpoint response is identical whether throttled, unknown, or sent. The delivery worker claims only EMAIL-channel messages, logs its active/disabled state at startup, and leaves other channels untouched until their own provider worker exists.

The separate SMS branch `feat/sms-provider-integration` adds provider-neutral security notifications for India only. When a concrete SMS adapter is later configured, the backend can queue a short password-reset security alert and a new-login security alert using normalized `+91` numbers. It does not send passwords or raw password-reset tokens by SMS. SMS remains inactive when `COMMUNICATIONS_SMS_ENABLED=false`, when the provider is `none`, or when no `TransactionalSmsPort` implementation is present. Non-Indian numbers and invalid phone values are ignored, and SMS requests are rate-limited per recipient.

The repository includes [`.env.example`](.env.example) as a disabled-by-default local configuration template. Copy it to `.env`, replace local placeholders, and load it into the process environment; the real `.env` file is ignored by Git. AWS credentials are resolved through the AWS SDK default credential provider chain. Do not commit access keys, SMTP credentials, reset tokens, or provider secrets. Before production sending, verify the domain, configure DKIM/SPF/DMARC, request SES production access, and configure bounce/complaint monitoring.

## Epic 2 data scope and Razorpay payments

The branch `feat/epic-02-06-razorpay` reconciles the data-scope implementation with the communications work. `CurrentUserContext` carries organization, role, and active-store context; `DataScopeEvaluator` supports organization, department/store, created-by, assigned-to, created-or-assigned, and superadmin scopes. Repository reads and writes remain organization-scoped, and compatibility overloads retain existing service/test callers while active-store claims are included in JWTs.

Epic 6 now includes a provider-neutral Razorpay boundary backed by the official `com.razorpay:razorpay-java:1.4.10` SDK. Order creation uses the server-authoritative sale total and INR minor units; the client must receive the provider order ID before checkout. Checkout signatures are verified server-side using the order/payment binding, and Razorpay webhooks are verified against the raw request body with HMAC-SHA256. Webhook event IDs are deduplicated and event ordering is not assumed.

| Endpoint | Authorization | Purpose |
|---|---|---|
| `POST /api/v1/payment-gateways/razorpay/orders` | `payments:create` | Create a tenant-scoped order from an unpaid sale using an idempotency key. |
| `POST /api/v1/payment-gateways/razorpay/verify` | `payments:create` | Verify checkout response and persist the provider payment binding. |
| `POST /api/v1/payment-gateways/razorpay/webhook` | HMAC signature | Deduplicate and reconcile signed `order.paid`, `payment.captured`, and `payment.failed` events. |
| `POST /api/v1/payment-gateways/razorpay/refunds/{refundId}/process` | `refunds:authorize` | Send an approved, tenant-owned Razorpay refund and record the provider transaction. |

Razorpay is disabled by default. Configure `RAZORPAY_ENABLED`, `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET`, and `RAZORPAY_WEBHOOK_SECRET` only through deployment secrets or a local ignored `.env` file. The current integration supports INR only and does not capture or refund a payment unless its local sale/payment/order linkage and authorization rules pass. New gateway order and webhook audit records use forward migration `V507__create_payment_gateway_orders_and_webhook_events.sql`.

The branch adds unit coverage for data-scope conditions, tenant-scoped payment reads/writes, refund balance and pending-request rules, Razorpay order idempotency, invalid checkout signatures, duplicate webhooks, approved-refund processing, and checkout/webhook HMAC verification. Use `./mvnw -q -Dtest=DataScopeEvaluatorTest,PaymentServiceTest,RefundValidationPolicyTest,RazorpayPaymentServiceTest,RazorpayRefundServiceTest,RazorpayGatewayAdapterTest test` for the focused suite. The official integration references are the [Razorpay Java server integration guide](https://razorpay.com/docs/payments/server-integration/java/integration-steps/), [webhook validation guide](https://razorpay.com/docs/webhooks/validate-test/), and [official Java SDK repository](https://github.com/razorpay/razorpay-java).

## Epic 9: ClearTax GSP e-invoice integration

Epic 9 now includes a disabled-by-default ClearTax government-compatible GSP adapter for posted tax documents. The adapter generates IRNs and cancels IRNs through the configured ClearTax workspace, persists provider acknowledgement and response data, protects tenant identity with the document’s captured GST registration, and fails closed when mandatory invoice identity, address, HSN/SAC, unit, or reconciled totals are unavailable.

Configure the provider only through deployment secrets and environment variables. Start with the ClearTax sandbox and enable real calls only after the provider has supplied a workspace token, approved test GSTINs, current endpoint routing, and onboarding confirmation:

```bash
CLEARTAX_EINVOICE_ENABLED=false
CLEARTAX_EINVOICE_BASE_URL=https://api-sandbox.clear.in
CLEARTAX_EINVOICE_AUTH_TOKEN=replace-with-cleartax-workspace-token
CLEARTAX_EINVOICE_CONNECT_TIMEOUT_SECONDS=10
CLEARTAX_EINVOICE_REQUEST_TIMEOUT_SECONDS=30
CLEARTAX_EINVOICE_BRANCH=
```

The full Docker-backed test suite passes locally. No live ClearTax transaction has been executed; real sandbox contract tests remain a deployment prerequisite.
