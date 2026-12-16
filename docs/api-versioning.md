# API Versioning

## Overview

The `receiving-service` exposes versioned REST APIs under `/api/receiving-service/`. Versioning is resolved from the URL path segment at index 3 (e.g., `/api/receiving-service/asns/2/search` → version `"2"`).

Unversioned system routes (`/api/auth/**`, `/api/users/**`) are excluded from version resolution and remain as-is.

---

## Version History

### v2 (Base Version)

v2 is the initial version of the domain APIs under `/api/receiving-service/`. It covers:

- **ASN management** (`/api/receiving-service/asns/2`)
  - `POST /` — Create a new ASN
  - `GET /search` — Search ASNs with filters (date range, status, vendor)
  - `GET /{asn_id}` — Get ASN details
  - `GET /{asn_id}/handling-units` — Get handling units for an ASN

- **Goods Receipts** (`/api/receiving-service/goods-receipts/2`)
  - `POST /` — Start receiving (open a goods receipt)
  - `POST /{receipt-id}/closure` — Close a goods receipt
  - `GET /` — List goods receipts (paginated, warehouse-scoped)
  - `GET /{receipt-id}/received-units` — Get received units for a receipt

- **Receiving Sessions** (`/api/receiving-service/receiving-sessions/2`)
  - `POST /{receiptId}/joins` — Join a receiving session
  - `POST /scans/{lpn}` — Scan a handling unit
  - `POST /scans/contents/{sku}` — Receive content quantity
  - `POST /navigation/back` — Navigate back to previous unit
  - `POST /completion` — Complete worker session
  - `GET /worker-sessions` — Get current session info
  - `GET /daily-statistics` — Get worker daily statistics
  - `GET /validations/lpn/{lpn}` — Validate LPN in ASN
  - `GET /validations/sku/{sku}` — Validate SKU in ASN

---

### v3 (Enhanced Version)

v3 introduces paginated, detailed sub-resource endpoints and enhanced validation flows. It was added alongside v2 with no breaking changes to existing v2 endpoints.

- **ASN management** (`/api/receiving-service/asns/3`)
  - `GET /search` — Keyset/cursor-paginated ASN search (`CursorPageResponse`)
  - `GET /{asn_id}/summary` — Lightweight summary projection (expected units & items)
  - `GET /{asn_id}/handling-units` — Keyset/cursor-paginated handling units (`CursorPageResponse`) with type/parent LPN filters
  - `GET /{asn_id}/handling-units/{unit_id}/contents` — Contents of a specific handling unit

- **Goods Receipts** (`/api/receiving-service/goods-receipts/3`)
  - `GET /` — Keyset/cursor-paginated goods receipts (`CursorPageResponse`, warehouse-scoped)
  - `GET /{receipt-id}/received-units` — Keyset/cursor-paginated received units (`CursorPageResponse`) with parent LPN filter
  - `GET /{receipt-id}/received-units/{unit_id}/contents` — Contents of a specific received unit

- **Receiving Sessions** (`/api/receiving-service/receiving-sessions/3`)
  - `POST /scans/{lpn}` — Scan and validate handling unit (with ASN validation)
  - `POST /scans/contents/{sku}` — Scan and validate content (with ASN validation)

---

## Version Resolution

Version is extracted from path segment index 3 (0-based) via `PathApiVersionResolver`, configured in `VersioningConfiguration.java`. Only paths under `/api/receiving-service/` are subject to version resolution

- `spring.mvc.apiversion.default: "2"` — default version when no version is resolved