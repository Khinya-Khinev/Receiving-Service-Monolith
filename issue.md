# Known Issues & Improvement Plan (`asn-api-rework`)

This document tracks architectural, performance, correctness, and API items identified during the `asn-api-rework` review, along with their current status and follow-up plans.

---

## Resolved / Updated Now

1. **Liquibase Changeset Author Consistency (`001-asn.yaml` & module changelogs)**
   - **Status**: Resolved (all Liquibase changesets under `src/main/resources/db/changelog/` now consistently use `author: khinya-khinev`).
   - **Note**: Safe for fresh/non-production databases where schemas can be dropped and recreated. For future production environments, never change `id`/`author` on already-applied changesets—append new changesets instead.

2. **Missing `@PreAuthorize` on `v2` `GoodsReceiptController.getReceiptDetails`**
   - **Status**: Fixed. Added `@PreAuthorize("hasAuthority('MANAGER')")` on `GET /api/receiving-service/goods-receipts/v2/{receipt-id}/received-units` (`GoodsReceiptController.getReceiptDetails`).
   - **Follow-up**: Decide later whether detail endpoints (`/asns/{asn_id}`, `/goods-receipts/{receipt-id}/...`) should also enforce `user.warehouseId()` resource ownership.

3. **3 Sequential Queries on `/{unit_id}/contents` Endpoints**
   - **Status**: Fixed in `AsnQueryService.getHandlingUnitContents` and `GoodsReceiptQueryService.getReceivedUnitContents`. Both now execute `findUnitContents` first (1 DB round-trip when contents exist) and only run parent/unit existence checks when the returned list is empty (to distinguish empty units from `404` missing ASN/receipt/unit).

4. **Force-Scan Endpoints (`v3 /scans/{lpn}/force`, `v3 /scans/contents/{sku}/force`)**
   - **Status**: Temporarily commented out in `ReceivingProcessController`, `ReceivingProcessCommandService`, and their unit/slice tests.
   - **Current Plan**: See Deferred Item #5 below before re-enabling.

---

## Accepted Config Note (No Action Required Now)

- **Dev Database Seeder Reset (`application-dev.yaml`)**: `app.seed.reset: true` triggers a `TRUNCATE` + ~1.1M-row COPY seed on every `dev` boot (`DatabaseSeeder`). Toggle `app.seed.reset: false` (or `app.seed.enabled: false`) once initial seeding is done.

---

## Deferred Issues & Plans

### 1. Empty (`Void`) `POST` Idempotency Conflict (`IdempotencyInterceptor` + `IdempotencyService`)
- **Problem**: `IdempotencyInterceptor.preHandle` stores `"LOCKED"` in Redis (TTL 1 minute), while `afterCompletion` only stores a cached response when `!responseBody.isEmpty()`. Any `POST` endpoint returning `ResponseEntity<Void>` (`v2`/`v3 POST /scans/contents/{sku}`, `/completion`, `/{receipt-id}/closure`) leaves `"LOCKED"` in Redis, causing idempotent client retries within 60 seconds to fail with `409 Conflict` (`IdempotencyKeyConflictException`) instead of replaying `200`/`204`. Additionally, cached replays currently hardcode `200 OK` rather than preserving original status codes (`201`/`204`).
- **Current Plan**: Cache a structured status + body payload (or explicit empty-response marker with HTTP status) in Redis on successful completion regardless of empty body, replay the original status code, and release/delete the Redis lock on unhandled exceptions so failed requests don't lock the key for 60s.

### 2. Non-Deterministic Pagination & Missing Tie-Breakers
- **Problem**: `HandlingUnitSearchQueryRepository.searchUnits`, `AsnSearchQueryRepository.searchSummaries`, `GoodsReceiptQueryRepository.findUnitDetailsPageByReceiptId*`, and `GoodsReceiptController.getGoodsReceipts` (`@PageableDefault` specifies `direction = DESC` with no `sort` field) omit `ORDER BY` when unsorted and lack a unique tie-breaker (`id`) when sorted on non-unique fields (e.g., `type`, `status`). PostgreSQL `OFFSET/FETCH` can return duplicate/skipped rows across pages.
- **Current Plan**: Apply deterministic default sort + append `id` as a final tie-breaker in repository/Criteria queries; consider keyset (cursor) pagination if deep paging over large ASNs becomes hot.

### 3. Leading-Wildcard `LIKE '%...%'` on `parent_lpn` Filters
- **Problem**: `HandlingUnitSpecification.hasParentLpn` and `GoodsReceiptQueryRepository.findUnitDetailsPageByReceiptIdAndParentLpn` use `%parentLpn%`, which disables standard B-tree index lookups on `lpn` and leaves `LIKE` metacharacters (`%`, `_`, `\`) unescaped.
- **Current Plan**: Evaluate whether UI/clients need substring search (add PostgreSQL `pg_trgm` GIN index on `handling_units.lpn` and `received_handling_units.lpn`) or can switch to prefix `LIKE 'foo%'` / exact match; escape `LIKE` metacharacters before binding. Also evaluate removing redundant `LEFT JOIN` in `GoodsReceiptQueryRepository.findUnitDetailsPageByReceiptId` auto-generated `countQuery`.

### 4. Query Optimization for `v3 /{asn_id}/summary`, SKU Validation & `GoodsReceiptQueryRepository`
- **Problems**:
  - `GET /v3/{asn_id}/summary` computes expected totals via two correlated scalar subqueries (`AsnQueryRepository.findExpectedSummaryById`) and received totals via two separate cross-table aggregate queries (`GoodsReceiptQueryService.findReceivedTotalsByAsnId`).
  - `GoodsReceiptQueryRepository.findProjectedAll` extends `JpaRepository` and loads full `GoodsReceiptJpa` entities before `.map(...)` instead of direct Criteria projection (CQRS).
  - `ContentRepositoryJpa.existsBySkuAndAsn_Id` has no index covering `contents(sku)` / `(container_unit_id, sku)` (`001-asn.yaml` only indexes `container_unit_id`).
- **Current Plan**: Combine received count + sum into one query or maintain incremental counters / materialized summary; convert `GoodsReceiptQueryRepository.findProjectedAll` to Criteria projection; add index support on `contents` if SKU validation volume requires it.

### 5. Scanning Validation & Force-Scan Semantics (`receivingprocess`)
- **Problems**:
  - Disabled `forceScanHandlingUnit` / `forceScanContent` had identical behavior to `v2 scan*` with no override flag/audit trail, and `forceScanHandlingUnit` still fails on duplicate LPN within a receipt (`uq_receipt_lpn`).
  - `scanAndValidateContent` only validates `existsBySkuAndAsn_Id` (SKU anywhere in the ASN, not scoped to `currentUnitId` or expected quantities).
- **Current Plan**: Define domain rules for force-scans (audit events/flags, whether duplicate LPNs are merged/re-navigated or blocked) and decide whether SKU validation should verify container LPN membership and/or quantity limits before restoring `/force`.

### 6. Consistent API Versioning & Endpoint Contracts
- **Problem**: Unversioned endpoints (`/search`, `POST` commands, `/worker-sessions`, `/daily-statistics`) sit under class-level `/{version}` without method `version` attributes (accepting any version string while breaking callers omitting the segment). Also `v2 /validations/lpn/{lpn}` and `/validations/sku/{sku}` declare response DTO types while returning empty `200 OK` bodies.
- **Current Plan**: Assign explicit `version` mappings across all `/api/receiving-service/**` endpoints consistently (note: API contract version does not need to track Maven `pom.xml` version `2.0.2`), revisit `ApiVersionConfig` vs property configuration if Spring Boot adds path-predicate YAML support, and verify Springdoc OpenAPI output for versioned routes.

### 7. HTTP Integration Test Coverage
- **Problem**: `AsnQueryIT` covers `advancedshippingnotice` `v2`/`v3` over HTTP + PostgreSQL, whereas `goods-receipts` `v3` and `receiving-sessions` `v3` only have `@WebMvcTest` slice tests with mocked services (`FullReceivingProcessIT` invokes service beans directly). Also `DatabaseSeederIT` is currently excluded in dev verification runs (`-Dit.test=*IT,!DatabaseSeederIT`).
- **Current Plan**: Add HTTP integration coverage for `GoodsReceiptController` and `ReceivingProcessController` `v3` flows (plus `@WithMockUser` / role denial checks with method security active) once API versioning stabilizes.




### 8. `DatabaseExceptionTranslator` & `ErrorCode` Module Ownership
- **Problems**:
  - `common.DatabaseExceptionTranslator` centralizes constraint-to-`ErrorCode` mappings across modules (`uq_users_email` → `UserErrorCode`, `uq_asn_*` / `uq_handling_units_lpn` / `uq_worker_active_session` / `uq_receipt_lpn` → `DatabaseErrorCode`, `uk_unit_sku` → `ReceivingErrorCode`), preventing `UserErrorCode`, `ReceivingErrorCode`, and domain-specific entries in `DatabaseErrorCode` from moving into their owning modules without creating Spring Modulith cycles (`common <-> user`, `common <-> receivingprocess`).
  - Only `UserService` and `SecurityServiceAdapter` call `DatabaseExceptionTranslator.translate(e)`, while `AsnCommandService` and `ReceivingProcessCommandService` never invoke it—their commit/flush `DataIntegrityViolationException`s go straight to `JpaExceptionHandler.handleDataIntegrityViolation(...)` and return a generic `409` with `code = null`. Meanwhile, `uq_credentials_email` (`001-credentials.yaml`) is unmapped in `CONSTRAINT_MAPPING`, and `uk_unit_sku` is mapped even though `received_contents` (`001-receiving-process.yaml`) defines no `uk_unit_sku` constraint.
  - `AdvancedShippingNoticeJpa.ensureValidForReceiving` throws `ReceivingErrorCode.WAREHOUSE_MISMATCH`, coupling `advancedshippingnotice` to `receivingprocess` semantics (moving `ReceivingErrorCode` to `receivingprocess` would introduce an `advancedshippingnotice <-> receivingprocess` cycle).
  - Currently, all five enums sit temporarily in `common.errorcode` (exposed via `@NamedInterface` in `common/errorcode/package-info.java` and allowed in `receivingprocess/package-info.java` via `"common :: errorcode"` while `common` is closed: `AsnErrorCode`, `DatabaseErrorCode`, `ReceivingErrorCode`, `UserErrorCode`, `ValidationErrorCode`), and several constants remain unused (`AsnErrorCode.PARENT_LPN_MISSING`; `ReceivingErrorCode`: `WORKER_SESSION_ALREADY_COMPLETED`, `WRONG_QUANTITY`, `LPN_ALREADY_SCANNED`, `PREVIOUS_UNIT_NOT_FOUND`, `PUT_AWAY_UNITS_NOT_FOUND`, `ASN_CONCURRENT_MODIFICATION`).
    All domain-specific ErrorCode enums (AsnErrorCode, ReceivingErrorCode, UserErrorCode, and DatabaseErrorCode) currently live in common.errorcode instead of their owning modules. Moving them directly is blocked because DatabaseExceptionTranslator in common hardcodes a central constraint-to-error mapping referencing multiple modules' error codes (which would introduce Spring Modulith cycles), even though only UserService and SecurityServiceAdapter call it while other modules' constraint violations fall through untranslated to JpaExceptionHandler. In addition, AdvancedShippingNoticeJpa throws ReceivingErrorCode.WAREHOUSE_MISMATCH, creating a cross-module coupling from advancedshippingnotice to receivingprocess error codes. Refactoring requires inverting DatabaseExceptionTranslator so each module registers its own constraint mappings, splitting WAREHOUSE_MISMATCH into AsnErrorCode, and moving domain error enums into their respective modules while keeping only shared validation and generic fallback codes in common.