# Epic 3 — Product Catalog

## 1. Epic overview

Epic 3 manages the identity and descriptive information used by the rest of the ERP. A product is the sellable catalog identity. Variants, barcodes, units, batches, categories, brands, and images add information needed by inventory, pricing, purchasing, and POS workflows.

The implementation is not one large `Product` class. It is a set of related modules with the same application/domain/infrastructure/presentation shape. Each module accepts a request DTO, resolves the current organization, validates references and state, calls a repository port, and maps the result to a response DTO. The jOOQ adapter performs tenant-scoped PostgreSQL access.

The core catalog implementation is present and its focused service tests pass. The repository still has some older compact controller and repository formatting, and full controller/authorization-matrix and repository integration coverage is not present.

## 2. Beginner explanation

A catalog record answers “what is this item?” Product identity contains fields such as SKU, name, product type, and tracking flags. A variant represents a selectable version of a product. A barcode provides a scan value. A unit describes how the item is measured. A batch carries manufacture, expiry, cost, and MRP data when batch tracking is needed. Categories and brands support classification, and product images use an S3-compatible object store.

The API request first reaches a controller. The controller is the HTTP adapter: it knows routes and response status codes but should not contain the business rules. The service is the application layer. It checks the organization context, verifies referenced records, normalizes values, and uses a repository. The repository interface is a persistence contract. The jOOQ implementation turns that contract into SQL and includes organization predicates so one organization cannot read another organization’s catalog.

## 3. Architecture and data flow

```mermaid
flowchart LR
    Client[Catalog client]
    Security[JWT and permission checks]
    Controller[Product or catalog controller]
    Service[Catalog application service]
    Port[Repository port]
    Jooq[jOOQ repository]
    Postgres[(PostgreSQL)]
    Audit[AuditLogWriter]
    ObjectStore[(S3-compatible image store)]

    Client --> Security --> Controller --> Service
    Service --> Port --> Jooq --> Postgres
    Service --> Audit
    Service --> ObjectStore
```

For an ordinary product create operation, the flow is: JSON request → `ProductController.create` → Jakarta validation → `ProductService.createProduct` → organization and uniqueness checks → `ProductRepository.create` → `JooqProductRepository.create` → PostgreSQL insert → audit snapshot → `ProductResponse`.

For a product image upload, the flow is: multipart request → `ProductImageController` → `ProductImageService` → product ownership check → byte reading and content-signature validation → S3 object write → database image record → response. Deleting an image updates the database and uses the storage adapter to remove the object according to the service/repository workflow.

## 4. Repository structure

The following files belong directly to the catalog implementation. Each module follows the same broad responsibility split.

### Product identity

| Layer | File | Responsibility |
|---|---|---|
| DTO | `../../src/main/java/com/none/erp/product/application/dto/ProductDto.java` | Validated create/update/status and response records. |
| Service | `.../product/application/service/ProductService.java` | Organization-scoped product lifecycle, barcode coordination, audit mapping, pagination, and version checks. |
| Model | `.../product/domain/model/Product.java` | Mutable domain representation of a product and its persisted timestamps/version. |
| Port | `.../product/domain/repository/ProductRepository.java` | Product persistence contract. |
| Adapter | `.../product/infrastructure/persistence/jooq/JooqProductRepository.java` | PostgreSQL queries, unique-constraint translation, mapping, and filtering. |
| HTTP | `.../product/presentation/rest/ProductController.java` | Product routes and permission annotations. |
| Errors | `.../product/presentation/rest/ProductExceptionHandler.java` | Product-specific error-to-response mapping. |

### Product extensions

| Feature | Main files |
|---|---|
| Variants | `variant/application/dto/VariantDto.java`, `VariantService.java`, `Variant.java`, `VariantRepository.java`, `JooqVariantRepository.java`, `VariantController.java`, `VariantExceptionHandler.java` |
| Barcodes | `barcode/application/dto/BarcodeDto.java`, `BarcodeService.java`, `Barcode.java`, `BarcodeRepository.java`, `JooqBarcodeRepository.java`, `BarcodeController.java`, `BarcodeExceptionHandler.java` |
| Batches | `batch/application/dto/BatchDto.java`, `BatchService.java`, `Batch.java`, `BatchRepository.java`, `JooqBatchRepository.java`, `BatchController.java`, `BatchExceptionHandler.java` |
| Images | `image/application/dto/ProductImageDto.java`, `ProductImageService.java`, `ProductImage.java`, `ProductImageRepository.java`, `JooqProductImageRepository.java`, `S3ImageStorage.java`, `S3StorageConfig.java`, `S3StorageProperties.java`, `ProductImageController.java`, `ProductImageExceptionHandler.java` |
| Categories | `category/application/dto/CategoryDto.java`, `CategoryService.java`, `Category.java`, `CategoryRepository.java`, `JooqCategoryRepository.java`, `CategoryController.java`, `CategoryExceptionHandler.java` |
| Brands | `brand/application/dto/BrandDto.java`, `BrandService.java`, `Brand.java`, `BrandRepository.java`, `JooqBrandRepository.java`, `BrandController.java`, `BrandExceptionHandler.java` |
| Units | `unit/application/dto/UnitDto.java`, `UnitService.java`, `Unit.java`, `UnitRepository.java`, `JooqUnitRepository.java`, `UnitController.java`, `UnitExceptionHandler.java` |

## 5. API entry points

The controllers expose the following route families. The exact permission authority is on the controller method; clients must authenticate with a JWT containing the required authority.

| Controller | Routes in the source |
|---|---|
| `ProductController` | `POST /api/v1/products`, `GET /api/v1/products/{id}`, `GET /api/v1/products`, `PUT /api/v1/products/{id}`, `POST /api/v1/products/{id}/activate`, `POST /api/v1/products/{id}/deactivate` |
| `VariantController` | `POST /api/v1/variants`, `GET /api/v1/variants/{id}`, `GET /api/v1/variants`, `PUT /api/v1/variants/{id}` |
| `BarcodeController` | `GET /api/v1/barcodes/lookup`, `GET /api/v1/barcodes/products/{productId}`, `PUT /api/v1/barcodes/products/{productId}/manual` |
| `BatchController` | `POST /api/v1/batches`, `GET /api/v1/batches/{id}`, `PUT /api/v1/batches/{id}`, `GET /api/v1/batches` |
| `ProductImageController` | `POST /api/v1/products/{productId}/images`, `GET /api/v1/products/{productId}/images`, `PUT /api/v1/products/{productId}/images/{imageId}`, `DELETE /api/v1/products/{productId}/images/{imageId}` |
| `CategoryController` | `POST /api/v1/categories`, `GET /api/v1/categories/{id}`, `GET /api/v1/categories`, `PUT /api/v1/categories/{id}` |
| `BrandController` | `POST /api/v1/brands`, `GET /api/v1/brands/{id}`, `GET /api/v1/brands`, `PUT /api/v1/brands/{id}` |
| `UnitController` | `POST /api/v1/units`, `GET /api/v1/units/{id}`, `GET /api/v1/units`, `PUT /api/v1/units/{id}` |

Most collection routes accept pagination and optional search/filter parameters. Request records carry Bean Validation annotations such as `@NotBlank`, `@NotNull`, `@Size`, and `@PositiveOrZero`. The controller receives a validation failure before the service is called, while service-level checks protect rules that annotations cannot express.

## 6. File-by-file and class-by-class behavior

### Product module

`ProductDto` defines the API contract and prevents invalid basic values from reaching the service. `Product` holds the organization ID, SKU, name, description, product type, tracking flags, active state, version, and timestamps. `ProductService.createProduct` resolves the required organization, normalizes text, checks the product type and related values, persists the product, coordinates automatic barcode behavior through `BarcodeService` where configured, writes an audit snapshot, and returns a response. `getProductById` and the list path preserve tenant scoping. `updateProduct` uses the expected version so a stale client cannot silently overwrite a newer record. `changeStatus` applies the same optimistic version discipline to activation and deactivation.

`ProductRepository` deliberately exposes organization-scoped lookups, counts, uniqueness checks, create, and versioned update. `JooqProductRepository` builds conditions for organization, search, and active status, maps SQL records to `Product`, and translates a database uniqueness violation into a domain exception where possible. The database remains the final concurrency authority.

### Variant module

`VariantService` requires a product owned by the current organization, normalizes the variant code/name, serializes attributes through Jackson, checks code uniqueness within the product, and maps the repository result. `Variant` exposes product ID, variant code, name, attributes, active state, version, and timestamps. `JooqVariantRepository` uses JSON/JSONB conversion for the attributes column and checks that the referenced product belongs to the organization. A variant code is scoped to its product rather than being globally unique across all products.

### Barcode module

`BarcodeService.ensureAutoBarcode` creates or obtains an automatic barcode for a product when the workflow requires one. `lookup` resolves a barcode for scanning, and `getProductBarcodes` returns all tenant-scoped barcodes for a product. Manual assignment is delegated through the controller and service with normalization and uniqueness checks. `JooqBarcodeRepository` supports product ownership, product lookup, barcode lookup, automatic-number allocation, and domain mapping. The schema migrations include uniqueness hardening for barcode type/product combinations.

### Batch module

`BatchService` validates the product reference, required batch number, dates, cost, and MRP. Manufacture and expiry dates are checked by `validateDates`; invalid chronology is rejected. `JooqBatchRepository` persists and queries organization-scoped batch records. `GET /api/v1/batches` accepts an optional `productId` filter and paginates the matching organization-scoped batches; when `productId` is supplied it must belong to the organization. Batch version and date constraints are also reinforced in the database through the Epic 3 migrations.

### Image module

`ProductImageService` separates object storage from image metadata persistence. `readUpload` reads the multipart content. `validateUpload` checks size and content signatures rather than trusting only the client MIME type; `startsWith` recognizes supported binary signatures. `S3StorageProperties` binds `storage.s3.*` configuration. `S3StorageConfig` builds an AWS SDK `S3Client` using the configured region, endpoint, path-style option, and default credentials provider. `S3ImageStorage` requires a bucket for object operations, creates object URIs, uploads through `PutObjectRequest`, and deletes through `DeleteObjectRequest`.

The image workflow has two stores that must remain consistent: the object store and PostgreSQL metadata. The code provides the repository and storage calls, but a production deployment should still define an operational cleanup strategy for a failure after one side succeeds and before the other side commits. That behavior is not proven by the current unit tests.

### Category module

`CategoryService` validates names and codes, supports optional parents, and calls `validateParent` to prevent a missing parent, self-parenting, or a cycle. `Category` includes organization ID, parent ID, code, name, active state, version, and timestamps. `JooqCategoryRepository` provides tenant-scoped lookup/list/count and versioned update. The category exception handler maps not-found errors to 404 and duplicate, version, parent, self-parent, and cycle failures to conflict responses.

### Brand and unit modules

`BrandService` and `UnitService` provide organization-scoped create, read, list, and update operations with normalized names/codes, pagination checks, audit snapshots, and optimistic versions. Their repositories perform tenant predicates, uniqueness checks, mapping, and versioned writes. These modules are intentionally simple reference data modules, but they are consumed by pricing and catalog search, so their organization boundaries matter.

## 7. Libraries actually used

| Library | Actual role in Epic 3 |
|---|---|
| Spring MVC | Binds JSON and multipart requests and dispatches them to controllers. |
| Spring Security | Enforces JWT authentication and controller method authorities. |
| Jakarta Validation | Checks DTO annotations before service execution. |
| Spring transactions | Makes catalog writes and audit operations atomic at the service boundary where annotated. |
| jOOQ | Builds SQL conditions, inserts, updates, joins, and record mappings for PostgreSQL. |
| Jackson | Serializes audit snapshots and variant attributes. |
| PostgreSQL/Flyway | Stores catalog records, constraints, indexes, versions, and permissions. |
| AWS SDK S3 | Uploads and deletes product image objects. |

The Maven dependency declarations are in `pom.xml`. No separate ORM entity model is used for these modules in the public API; jOOQ records are converted into domain models.

## 8. Database and migrations

Catalog migrations begin with the base schema and continue through feature-specific hardening. The relevant migration groups are:

| Migrations | Purpose |
|---|---|
| `V28`–`V29` | Category/brand permissions and search indexes. |
| `V30`–`V31` | Variant hardening and permissions. |
| `V32`–`V33` | Barcode hardening and permissions. |
| `V34`–`V35` | Batch/expiry hardening and permissions. |
| `V36`–`V37` | Product-image hardening and permissions. |
| `V38`–`V41` | Barcode uniqueness, variant uniqueness scope, batch locking/date checks, and primary-image uniqueness. |
| `V73`–`V79` | Forward-only integration migrations for product, unit, category, and brand hardening/search/permissions after branch version collisions. |

The exact schema columns and constraints are in those SQL files. The service validates business context; PostgreSQL constraints protect uniqueness and referential integrity during races. Every repository method that handles tenant-owned data should include organization criteria; that property should be covered by future repository integration tests for every query.

## 9. Errors, security, and edge cases

The main failure classes are missing organization context, invalid DTO values, missing product or related reference, duplicate code/SKU/barcode, stale expected version, invalid category hierarchy, invalid batch dates, unsupported or oversized image content, missing S3 bucket, and database failure. Module exception handlers convert known domain failures to structured `ApiErrorResponse`; unexpected failures are handled by the shared exception layer.

Authentication is performed by the shared JWT filter. Authorization uses method authorities in controllers. Tenant isolation is enforced by service context resolution and organization-scoped repository methods. The service should not trust an organization ID supplied by a client request when the authenticated context is available.

Important edge cases include an empty search, page sizes outside the allowed range, a duplicate record submitted concurrently, a variant belonging to another organization, an image whose extension says PNG but whose bytes do not have a supported signature, a batch whose expiry precedes manufacture, and a stale update version. The code handles many of these; complete concurrent database proof is not included in the current test suite.

## 10. Tests

The focused tests present in the repository include:

- `ProductServiceTest` for product creation, lookup, update/status validation, and version behavior.
- `VariantServiceTest` for variant reference and mapping behavior.
- `BarcodeServiceTest` for automatic/manual barcode and lookup behavior.
- `BatchServiceTest` for batch validation and lifecycle behavior.
- `ProductImageServiceTest` for upload validation, object storage seam, and metadata behavior.
- `CategoryServiceTest` for hierarchy and validation rules.
- `BrandServiceTest` and `UnitServiceTest` for reference-data lifecycle behavior.
- `ErpBackendApplicationTests` for application startup and fresh Flyway/Testcontainers initialization.

These are mainly unit tests plus the application-context integration test. The current repository does not prove every controller route through MockMvc, every permission combination, every tenant-scoped repository query against PostgreSQL, or full object-store failure compensation.

## 11. How to modify Epic 3

Add or change API fields in the relevant `application/dto` record, then update the service mapping and validation. Add business rules to the application service rather than the controller. Add persistence fields and constraints through a new Flyway migration; do not edit an already-applied migration. Add repository methods to the domain interface first, then implement them in the jOOQ adapter. When changing a versioned update, add a stale-version test. When changing images, test both byte validation and the object-storage seam. When changing catalog references used by pricing or purchasing, review the downstream organization and foreign-key predicates as well.

## 12. Beginner summary

If you remember only five things:

1. Product catalog data is split into focused modules rather than one giant object.
2. Services perform organization checks and business validation; controllers mainly expose HTTP routes.
3. jOOQ repositories are tenant-scoped adapters over PostgreSQL.
4. Versions, unique constraints, and migrations protect catalog integrity.
5. Pricing, inventory, sales, and purchasing depend on these identifiers, so changes must preserve stable product/unit relationships.

## 13. Technical summary

Epic 3 is a modular, organization-scoped catalog bounded by Spring services, repository ports, jOOQ adapters, PostgreSQL migrations, and S3 image storage. It has strong core lifecycle coverage and database hardening. The main remaining engineering work is uniform refactoring of legacy compact files and broader API, authorization, tenant-query, concurrency, and storage-failure integration tests.

## References

[1]: ../../src/main/java/com/none/erp/product/application/service/ProductService.java
[2]: ../../src/main/java/com/none/erp/product/infrastructure/persistence/jooq/JooqProductRepository.java
[3]: ../../src/main/java/com/none/erp/image/application/service/ProductImageService.java
[4]: ../../src/main/java/com/none/erp/image/infrastructure/storage/s3/S3ImageStorage.java
[5]: ../../src/main/resources/db/migration/V73__harden_products_for_epic_03.sql
[6]: ../../src/test/java/com/none/erp/product/application/service/ProductServiceTest.java
