# Known Issues & Improvement Plan (`asn-api-rework`)

This document tracks architectural, performance, correctness, and API items identified during the `asn-api-rework` review, along with their current status and follow-up plans.

---

## Resolved / Updated Now

1. **Liquibase Changeset Author Consistency (`001-asn.yaml` & module changelogs)**
   - **Status**: Resolved (all Liquibase changesets under `src/main/resources/db/changelog/` now consistently use `author: khinya-khinev`).
   - **Note**: Safe for fresh/non-production databases where schemas can be dropped and recreated. For future production environments, never change `id`/`author` on already-applied changesets—append new changesets instead.

2. **Missing `@PreAuthorize` & Warehouse Ownership Checks (`AdvancedShippingNoticeController` & `GoodsReceiptController`)**
   - **Status**: Resolved. Added `@PreAuthorize("hasAuthority('MANAGER')")` on `GET /api/receiving-service/goods-receipts/v2/{receipt-id}/received-units` (`GoodsReceiptController.getReceiptDetails`) and enforced `user.warehouseId()` resource ownership (`409 receiving.warehouse-mismatch` / warehouse-scoped search) across all `AdvancedShippingNoticeController` endpoints and the remaining `GoodsReceiptController` write/detail/unit/content endpoints.

3. **3 Sequential Queries on `/{unit_id}/contents` Endpoints**
   - **Status**: Fixed in `AsnQueryService.getHandlingUnitContents` and `GoodsReceiptQueryService.getReceivedUnitContents`. Both now execute `findUnitContents` first (1 DB round-trip when contents exist) and only run parent/unit existence checks when the returned list is empty (to distinguish empty units from `404` missing ASN/receipt/unit).

4. **Force-Scan Endpoints (`v3 /scans/{lpn}/force`, `v3 /scans/contents/{sku}/force`)**
   - **Status**: Removed (`ReceivingProcessController`, `ReceivingProcessCommandService`, and unit/slice tests); force-scan is not planned for now.

5. **`DatabaseExceptionTranslator` & `ErrorCode` Module Ownership**
   - **Status**: Resolved. Inverted `DatabaseExceptionTranslator` via module-owned `ConstraintErrorMapping` beans (`AsnConstraintErrorMapping`, `ReceivingConstraintErrorMapping`, `UserConstraintErrorMapping`, `SecurityConstraintErrorMapping`), wired translation into `JpaExceptionHandler`, `AsnCommandService`, and `ReceivingProcessCommandService`, unwrapped nested `ConstraintViolationException` causes, added `uq_credentials_email` (and removed non-existent `uk_unit_sku`), split `AsnErrorCode.WAREHOUSE_MISMATCH` (`asn.warehouse-mismatch`) from `ReceivingErrorCode.WAREHOUSE_MISMATCH`, and moved `AsnErrorCode`, `ReceivingErrorCode`, `UserErrorCode`, `SecurityErrorCode`, `ValidationErrorCode`, and generic `DatabaseErrorCode` to their owning modules/root `common` (removing `common.errorcode` and `"common :: errorcode"` from `receivingprocess/package-info.java`).

---

## Accepted Config Note (No Action Required Now)

- **Dev Database Seeder Reset (`application-dev.yaml`)**: `app.seed.reset: true` triggers a `TRUNCATE` + ~1.1M-row COPY seed on every `dev` boot (`DatabaseSeeder`). Toggle `app.seed.reset: false` (or `app.seed.enabled: false`) once initial seeding is done.

---

## Deferred Issues & Plans

### 1. Empty (`Void`) `POST` Idempotency Conflict (`IdempotencyInterceptor` + `IdempotencyService`)
- **Problem**: `IdempotencyInterceptor.preHandle` stores `"LOCKED"` in Redis (TTL 1 minute), while `afterCompletion` only stores a cached response when `!responseBody.isEmpty()`. Any `POST` endpoint returning `ResponseEntity<Void>` (`v2`/`v3 POST /scans/contents/{sku}`, `/completion`, `/{receipt-id}/closure`) leaves `"LOCKED"` in Redis, causing idempotent client retries within 60 seconds to fail with `409 Conflict` (`IdempotencyKeyConflictException`) instead of replaying `200`/`204`. Additionally, cached replays currently hardcode `200 OK` rather than preserving original status codes (`201`/`204`).
- **Current Plan**: Cache a structured status + body payload (or explicit empty-response marker with HTTP status) in Redis on successful completion regardless of empty body, replay the original status code, and release/delete the Redis lock on unhandled exceptions so failed requests don't lock the key for 60s.

### 2. Non-Deterministic Pagination & Missing Tie-Breakers / Cursor Pagination (`v3`)
- **Problem**: `HandlingUnitSearchQueryRepository`, `AsnSearchQueryRepository`, `GoodsReceiptSearchQueryRepository`, and `GoodsReceiptQueryRepository` initially used `OFFSET`/`FETCH` without default sorting or unique `id` tie-breakers.
- **Current Plan**:
  - Deterministic sorting (`PaginationUtils.withDeterministicSort`) is active on `v2` offset endpoints (`/asns/2/search`, `/goods-receipts/2`).
  - Keyset/cursor pagination (`CursorPageResponse`) is implemented on **`v3`** (`/asns/3/search`, `/asns/3/{asn_id}/handling-units`, `/goods-receipts/3`, `/goods-receipts/3/{receipt-id}/received-units`) backed by composite indexes in `003-asn-cursor-indexes.yaml` and `003-receiving-process-cursor-indexes.yaml`.

### 3. Leading-Wildcard `LIKE '%...%'` on `parent_lpn` Filters
- **Problem**: `HandlingUnitSpecification.hasParentLpn` and `GoodsReceiptQueryRepository.findUnitDetailsPageByReceiptIdAndParentLpn` use `%parentLpn%`, which disables standard B-tree index lookups on `lpn` and leaves `LIKE` metacharacters (`%`, `_`, `\`) unescaped.
- **Current Plan**: Evaluate whether UI/clients need substring search (add PostgreSQL `pg_trgm` GIN index on `handling_units.lpn` and `received_handling_units.lpn`) or can switch to prefix `LIKE 'foo%'` / exact match; escape `LIKE` metacharacters before binding. Also evaluate removing redundant `LEFT JOIN` in `GoodsReceiptQueryRepository.findUnitDetailsPageByReceiptId` auto-generated `countQuery`.

### 4. Query Optimization for `v3 /{asn_id}/summary`, SKU Validation & `GoodsReceiptQueryRepository`
- **Problems**:
  - `GET /v3/{asn_id}/summary` computes expected totals via two correlated scalar subqueries (`AsnQueryRepository.findExpectedSummaryById`) and received totals via two separate cross-table aggregate queries (`GoodsReceiptQueryService.findReceivedTotalsByAsnId`).
  - `GoodsReceiptQueryRepository.findProjectedAll` extends `JpaRepository` and loads full `GoodsReceiptJpa` entities before `.map(...)` instead of direct Criteria projection (CQRS).
  - `ContentRepositoryJpa.existsBySkuAndAsn_Id` has no index covering `contents(sku)` / `(container_unit_id, sku)` (`001-asn.yaml` only indexes `container_unit_id`).
- **Current Plan**: Combine received count + sum into one query or maintain incremental counters / materialized summary; convert `GoodsReceiptQueryRepository.findProjectedAll` to Criteria projection; add index support on `contents` if SKU validation volume requires it.

### 5. Scanning Validation (`receivingprocess`)
- **Problem**:
  - `scanAndValidateContent` only validates `existsBySkuAndAsn_Id` (SKU anywhere in the ASN, not scoped to `currentUnitId` or expected quantities).
- **Current Plan**: Decide later whether SKU validation should verify container LPN membership and/or quantity limits (force-scan endpoints were removed).

### 6. Consistent API Versioning & Endpoint Contracts
- **Problem**: Unversioned endpoints (`/search`, `POST` commands, `/worker-sessions`, `/daily-statistics`) sit under class-level `/{version}` without method `version` attributes (accepting any version string while breaking callers omitting the segment). Also `v2 /validations/lpn/{lpn}` and `/validations/sku/{sku}` declare response DTO types while returning empty `200 OK` bodies.
- **Current Plan**: Assign explicit `version` mappings across all `/api/receiving-service/**` endpoints consistently (note: API contract version does not need to track Maven `pom.xml` version `2.0.2`), revisit `ApiVersionConfig` vs property configuration if Spring Boot adds path-predicate YAML support, and verify Springdoc OpenAPI output for versioned routes.

### 7. HTTP Integration Test Coverage
- **Problem**: `AsnQueryIT` covers `advancedshippingnotice` `v2`/`v3` over HTTP + PostgreSQL, whereas `goods-receipts` `v3` and `receiving-sessions` `v3` only have `@WebMvcTest` slice tests with mocked services (`FullReceivingProcessIT` invokes service beans directly). Also `DatabaseSeederIT` is currently excluded in dev verification runs (`-Dit.test=*IT,!DatabaseSeederIT`).
- **Current Plan**: Add HTTP integration coverage for `GoodsReceiptController` and `ReceivingProcessController` `v3` flows (plus `@WithMockUser` / role denial checks with method security active) once API versioning stabilizes.