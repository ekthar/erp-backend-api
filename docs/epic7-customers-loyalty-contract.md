# Epic 7 — Customers, Loyalty, and Coupons Backend Contract

## Scope

Epic 7 adds backend-only APIs for customer records, customer groups, addresses, loyalty accounts, loyalty adjustments/history, and coupon validation/redemption tracking. The Flutter POS client is not changed by this epic.

PostgreSQL remains the source of truth. Every operation is scoped to the organization in `CurrentUserContext`, and write operations are transactional. Customer, group, address, loyalty-account, coupon, and redemption changes are audited through the existing audit-log writer.

## Customer API

Base path: `/api/v1/customers`.

| Method | Path | Permission | Purpose |
|---|---|---|---|
| POST | `/api/v1/customers` | `customers:create` | Create an active customer and optionally assign a customer group. |
| GET | `/api/v1/customers` | `customers:access` | Search/list customers with optional `search`, `active`, `page`, and `size`; page size is capped at 100. |
| GET | `/api/v1/customers/{id}` | `customers:read` | Read a tenant-owned customer and its addresses. |
| PUT | `/api/v1/customers/{id}` | `customers:update` | Update customer details, group, credit limit, credit days, and active flag using `expectedVersion`. |
| POST | `/api/v1/customers/{id}/activate` | `customers:activate` | Activate with optimistic concurrency. |
| POST | `/api/v1/customers/{id}/deactivate` | `customers:deactivate` | Deactivate with optimistic concurrency. |
| GET | `/api/v1/customers/{id}/addresses` | `customers:read` | List addresses. |
| POST | `/api/v1/customers/{id}/addresses` | `customers:update` | Add an address. A new default clears the previous default for that tenant/customer. |
| PUT | `/api/v1/customers/{id}/addresses/{addressId}` | `customers:update` | Update an address using `expectedVersion`. |
| DELETE | `/api/v1/customers/{id}/addresses/{addressId}?expectedVersion=n` | `customers:update` | Delete an address using optimistic concurrency. |

Customer codes are normalized to uppercase and are unique per organization. Credit limits and credit days cannot be negative; monetary values use two decimal places. Customer searches cover code, display name, phone, and email. Customer creation and updates do not create invoices, payments, or credit-ledger entries.

## Customer groups

| Method | Path | Permission | Purpose |
|---|---|---|---|
| POST | `/api/v1/customers/groups` | `customer-groups:create` | Create a customer group with an optional price-list reference and discount percentage. |
| GET | `/api/v1/customers/groups` | `customer-groups:access` | List groups with pagination. |
| GET | `/api/v1/customers/groups/{id}` | `customer-groups:read` | Read a tenant-owned group. |
| PUT | `/api/v1/customers/groups/{id}` | `customer-groups:update` | Update a group using `expectedVersion`. |

Group names are unique per organization. Discount percentages are constrained to the inclusive range 0–100 and are stored with four decimal places. This module stores group policy; it does not silently apply discounts to sales.

## Loyalty API

Base path: `/api/v1/customers/{customerId}/loyalty`.

| Method | Path | Permission | Purpose |
|---|---|---|---|
| POST | `/api/v1/customers/{customerId}/loyalty` | `loyalty:create` | Create the customer’s single loyalty account. |
| GET | `/api/v1/customers/{customerId}/loyalty` | `loyalty:read` | Read the tenant-owned account and balances. |
| POST | `/api/v1/customers/{customerId}/loyalty/adjustments` | `loyalty:adjust` | Apply an earn/redeem/manual signed points and monetary adjustment. |
| GET | `/api/v1/customers/{customerId}/loyalty/history` | `loyalty:read` | Read paged loyalty transaction history. |

The account number is normalized to uppercase and is unique within the organization. Points use four decimal places and monetary amounts use two. Account adjustments acquire a PostgreSQL transaction-scoped advisory lock and then use a versioned balance update. A negative adjustment cannot make either balance negative. Every accepted adjustment writes a loyalty transaction; failed or stale updates do not partially change the balance.

The application resolves the relationship through `loyalty_accounts.customer_id`. The legacy `customers.loyalty_account_id` column remains unused by this implementation because the schema has a circular foreign-key relationship; it is not populated as a side effect. This is intentional and should be revisited only as a separate schema decision.

## Coupon API

Base path: `/api/v1/coupons`.

| Method | Path | Permission | Purpose |
|---|---|---|---|
| POST | `/api/v1/coupons` | `coupons:create` | Create an active coupon with a validity window and optional promotion reference. |
| GET | `/api/v1/coupons` | `coupons:access` | List coupons, optionally filtered by status, with pagination. |
| GET | `/api/v1/coupons/{id}` | `coupons:read` | Read a tenant-owned coupon. |
| PUT | `/api/v1/coupons/{id}` | `coupons:update` | Update validity dates/status using `expectedVersion`. |
| POST | `/api/v1/coupons/validate` | `coupons:validate` | Validate a code against server time, status, and validity window. |
| POST | `/api/v1/coupons/{code}/redeem` | `coupons:redeem` | Record a redemption against a completed tenant-owned sale. |

Coupon codes are normalized to uppercase and are unique per organization. `validTo` must be after `validFrom`. The API currently accepts the status values already used by the baseline schema and service (`ACTIVE` is required for validation/redemption); no additional status lifecycle is invented here.

Redemption accepts a nonnegative amount with at most two decimal places and requires the referenced sale to be `COMPLETED`. It does not automatically change the sale total, apply a promotion, calculate tax, or change payment allocations. The existing Epic 5 sale create/complete contracts remain unchanged. The sale total, promotion semantics, and whether a redemption amount must be capped against a sale total require a product/accounting rule before adding that behavior.

Redemption creation is idempotent for the same organization, coupon, and sale. The service acquires a transaction-scoped PostgreSQL advisory lock before checking the unique redemption key `(coupon_id, sale_id)`, and the database unique index is the final integrity guard. A repeated request returns the existing redemption rather than creating another record.

## Error and concurrency conventions

Not-found conditions return HTTP 404. Business conflicts, duplicate codes/names, invalid validity windows, insufficient loyalty balances, and optimistic-version conflicts return HTTP 409 through the shared API error shape. Request validation remains enforced at the REST boundary.

Optimistic version fields are present on customers, customer groups, addresses, loyalty accounts, and coupons. The forward migrations are `V58__harden_customers_loyalty_coupons.sql` and `V59__seed_customer_loyalty_coupon_permissions.sql`; historical migrations are not modified.

## Sale compatibility seam

Epic 5 sales continue to accept `customerId` and expose the completed sale identifier and totals. Epic 7 can look up that sale tenant-safely when recording a coupon redemption. Coupon validation/redemption is deliberately separate from sale completion until product ownership defines how promotions affect line prices, tax, grand total, payment coverage, returns, and accounting entries. No automatic coupon discount is implied by this epic.
