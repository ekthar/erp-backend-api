# Epic 3–10 Implementation Guide

This directory is a source-based guide to the ERP backend. It is written for a developer who can read basic Java but is not yet familiar with this repository. The documentation describes the code that exists in the current checkout; it does not turn planned behavior into a claim of completion.

## Reading order

The epics are easiest to understand in dependency order:

1. [Epic 3 — Product Catalog](epic-03.md)
2. [Epic 4 — Warehouses and Inventory](epic-04.md)
3. [Epic 5 — POS Sales](epic-05.md)
4. [Epic 6 — Payments and Refunds](epic-06.md)
5. [Epic 7 — Customers, Loyalty, and Coupons](epic-07.md)
6. [Epic 8 — Pricing and Promotions](epic-08.md)
7. [Epic 9 — GST and E-Invoicing](epic-09.md)
8. [Epic 10 — Purchasing](epic-10.md)

## Overall architecture

```mermaid
flowchart TD
    Client[Flutter or other API client]
    Security[JWT filter and method authorization]
    Controller[REST controller]
    Service[Application service]
    Port[Domain repository or external-service port]
    Adapter[jOOQ or storage adapter]
    Database[(PostgreSQL)]
    External[S3 or provider-neutral e-invoice adapter]

    Client --> Security --> Controller --> Service --> Port
    Port --> Adapter
    Adapter --> Database
    Service --> External
```

A controller receives HTTP input and delegates to an application service. A service contains orchestration and business validation. A repository interface is a domain-side port; its jOOQ implementation performs PostgreSQL reads and writes. DTOs define API-shaped input and output, while domain models represent persisted or business data. Spring transactions are placed on write services and repository operations where atomicity matters.

## Cross-Epic dependency map

```mermaid
flowchart LR
    E3[Epic 3: catalog] --> E4[Epic 4: inventory]
    E3 --> E8[Epic 8: pricing]
    E3 --> E10[Epic 10: purchasing]
    E4 --> E5[Epic 5: sales]
    E4 --> E10
    E5 --> E6[Epic 6: payments boundary]
    E5 --> E9[Epic 9: tax documents]
    E7[Epic 7: customers, loyalty, coupons] --> E5
    E7 --> E8
    E8 --> E5
    E10 --> E4
    E10 --> E9
```

These arrows mean that source-level types, repository queries, or workflow calls cross the boundary. They do not mean that every desired business feature is fully integrated. The most notable incomplete cross-boundary behavior is the lack of a durable pricing quote/snapshot in the current sale contract and the absence of a real NIC/GSP adapter.

## Shared infrastructure

`shared/infrastructure/security` provides JWT parsing, request authentication, organization context, and the permission cache. `shared/infrastructure/audit/AuditLogWriter` records important business actions. `shared/application/dto/ApiErrorResponse` and `shared/infrastructure/exception/GlobalExceptionHandler` provide common error responses. `shared/infrastructure/config` contains Jackson and OpenAPI setup. PostgreSQL migrations are shared by all modules and are applied in Flyway version order.

## Common execution pattern

1. The client sends JSON or multipart data to a versioned route.
2. Spring MVC binds the request to a DTO and applies Jakarta Bean Validation where annotations exist.
3. Spring Security checks the JWT and the controller’s `@PreAuthorize` expression.
4. The service resolves the organization from `CurrentUserContext` and rejects missing context.
5. The service validates related records and business state.
6. A repository port is called. Its adapter adds organization predicates and performs jOOQ SQL.
7. Write workflows run in a transaction; failures roll back work within that transaction.
8. The service maps the domain result to a response DTO and the controller returns the HTTP response.
9. Audit events, stock movements, outbox records, or tax events are written where the feature requires them.

## Test map

The repository contains focused service tests for catalog, inventory, sales, customers, loyalty, coupons, pricing, tax, purchasing, and security. `ErpBackendApplicationTests` loads the application with Testcontainers support; the PostgreSQL container validates that the Flyway migration chain can initialize a fresh database. There are not yet controller tests for every route, a complete authorization matrix, full repository tenant-isolation coverage, load tests, or production-provider contract tests.

## Source-of-truth policy

When this guide and the code disagree, the code wins. File paths and class names were collected from the current `../../src/main/java/com/none/erp` tree. Where an expected feature is not exposed by the current DTO, service, repository, or provider interface, the relevant Epic document says so explicitly.

## Glossary

| Term | Meaning in this repository |
|---|---|
| API | An HTTP interface exposed by a controller. |
| Controller | Spring MVC class that maps HTTP requests to service calls. |
| DTO | Data-transfer object used at an API boundary. Most are Java records nested in `*Dto` classes. |
| Service | Application-layer class that coordinates validation, repositories, transactions, and mapping. |
| Repository port | Domain interface that describes persistence operations without exposing jOOQ details. |
| jOOQ | SQL-building library used by the infrastructure repositories to query PostgreSQL. |
| Tenant | An organization/company boundary. Organization IDs must scope tenant-owned reads and writes. |
| Optimistic locking | Updating a row only when its expected version still matches. |
| Idempotency | Repeating the same operation key does not create a second business effect. |
| Tax snapshot | Tax values stored with a document so later configuration changes do not rewrite history. |
| Outbox | A database record/event written transactionally for later processing by another component. |
| IRN | Invoice Reference Number issued by an e-invoice provider; the current provider-neutral code does not obtain a production IRN. |

## Verification baseline

At the time this guide was generated, the branch passed `mvnw.cmd clean test -Dstorage.s3.bucket=test-bucket` with 112 tests, zero failures, zero errors, and zero skips. It also passed `mvnw.cmd validate`. Those checks validate the current automated suite; they do not certify every business rule or external integration.
