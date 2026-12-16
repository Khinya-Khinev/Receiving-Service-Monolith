# What Changed in the API (`api-rework`) — Frontend Guide

Hey! Here is a simple breakdown of everything that changed in the backend API, how to use the new endpoints, and what stayed the same.

> **Good news:** All the old endpoints are **still in the project under `/2/`**. Nothing on `v2` was deleted. You don't have to rewrite everything at once — you can switch screens to `v3` one by one.

---

## 1. Where the Version Goes in URLs

Every domain route under `/api/receiving-service/` now has **`/2/`** or **`/3/`** right after the resource name:

- `/api/receiving-service/asns/2/...` or `/api/receiving-service/asns/3/...`
- `/api/receiving-service/goods-receipts/2/...` or `/api/receiving-service/goods-receipts/3/...`
- `/api/receiving-service/receiving-sessions/2/...` or `/api/receiving-service/receiving-sessions/3/...`

**No version in URL:**
- `POST /api/auth/login`
- `POST /api/users/managers`
- `POST /api/users/workers`

### Quick Map: Which Endpoints Have `v2` vs `v3`

| Endpoint | `v2` (still works) | `v3` (rework target) |
| --- | --- | --- |
| `POST /asns/{v}` | `/2` | — |
| `GET /asns/{v}/search` | `/2/search` (`Page`) | `/3/search` (`CursorPageResponse`) |
| `GET /asns/{v}/{asn_id}` | `/2/{asn_id}` | — |
| `GET /asns/{v}/{asn_id}/summary` | — | `/3/{asn_id}/summary` |
| `GET /asns/{v}/{asn_id}/handling-units` | `/2/.../handling-units` (all at once) | `/3/.../handling-units` (`CursorPageResponse`) |
| `GET /asns/{v}/{asn_id}/handling-units/{unit_id}/contents` | — | `/3/.../contents` |
| `POST /goods-receipts/{v}` | `/2` | — |
| `POST /goods-receipts/{v}/{receipt-id}/closure` | `/2/{receipt-id}/closure` | — |
| `GET /goods-receipts/{v}` | `/2` (`Page`) | `/3` (`CursorPageResponse`) |
| `GET /goods-receipts/{v}/{receipt-id}/received-units` | `/2/.../received-units` (all at once, **MANAGER only**) | `/3/.../received-units` (`CursorPageResponse`, **MANAGER or WORKER**) |
| `GET /goods-receipts/{v}/{receipt-id}/received-units/{unit_id}/contents` | — | `/3/.../contents` |
| `POST /receiving-sessions/{v}/{receiptId}/joins` | `/2/{receiptId}/joins` | — |
| `POST /receiving-sessions/{v}/scans/{lpn}` | `/2/scans/{lpn}` (blind) | `/3/scans/{lpn}` (checks ASN) |
| `POST /receiving-sessions/{v}/scans/contents/{sku}` | `/2/scans/contents/{sku}` (blind) | `/3/scans/contents/{sku}` (checks ASN) |
| `POST /receiving-sessions/{v}/navigation/back` | `/2/navigation/back` | — |
| `POST /receiving-sessions/{v}/completion` | `/2/completion` | — |
| `GET /receiving-sessions/{v}/validations/lpn/{lpn}` | `/2/validations/lpn/{lpn}` | — |
| `GET /receiving-sessions/{v}/validations/sku/{sku}` | `/2/validations/sku/{sku}` | — |
| `GET /receiving-sessions/{v}/worker-sessions` | `/2/worker-sessions` | — |
| `GET /receiving-sessions/{v}/daily-statistics` | `/2/daily-statistics` | — |

---

## 2. Scan Endpoints: `v2` vs `v3`

- **`v2` (blind scan — old behavior, still works):**
  - `POST /api/receiving-service/receiving-sessions/2/scans/{lpn}`
  - `POST /api/receiving-service/receiving-sessions/2/scans/contents/{sku}` (body: `{ "quantity": 5 }`)
  - Saves whatever the worker scans without checking if that LPN/SKU is in the ASN.

- **`v3` (ASN-validated scan — new):**
  - `POST /api/receiving-service/receiving-sessions/3/scans/{lpn}`
  - `POST /api/receiving-service/receiving-sessions/3/scans/contents/{sku}` (body: `{ "quantity": 5 }`)
  - Before saving, checks if the LPN / SKU exists in the ASN:
    - If missing, returns **`409 Conflict`** with `"code": "asn.lpn-not-in-asn"` or `"code": "asn.sku-not-in-asn"`.
  - Use **`v2`** when doing blind receiving, and **`v3`** when you want strict ASN matching.

- **Removed:** `v3` `/scans/{lpn}/force` and `/scans/contents/{sku}/force` were removed.

---

## 3. Pagination Instead of Fetching Everything at Once

Previously, opening an ASN or Goods Receipt fetched **every unit and every SKU content in one huge JSON** (`GET .../handling-units` and `GET .../received-units`). Both `v2` endpoints still work, but **`v3` splits them into paginated units + on-demand contents**:

### A. ASN Handling Units (`MANAGER`)

- **Old (`v2`):** `GET /api/receiving-service/asns/2/{asn_id}/handling-units`
  - Returns everything at once: `{ units: [...], contents: [...] }`.
- **New (`v3`):**
  1. **Get a cursor page of units:**
     `GET /api/receiving-service/asns/3/{asn_id}/handling-units?size=10&sort=lpn,asc` *(pass `&cursor=<nextCursor>` for subsequent pages)*
     - Optional filters:
       - `type`: `DEFAULT` | `PALLET` | `BOX`
       - `parent_lpn`: prefix filter (case-insensitive, max 50 chars — e.g. `PLT-001` matches `PLT-001%`, **not** middle-of-string substring)
     - Allowed `sort` fields: `id`, `lpn`, `type`
     - Returns `CursorPageResponse`:
       ```json
       {
         "content": [
           { "id": "uuid", "type": "PALLET", "lpn": "PLT-001", "parentLpn": null }
         ],
         "nextCursor": "opaque-base64-cursor-or-null",
         "hasNext": true,
         "size": 10
       }
       ```
  2. **Get contents only when user opens/expands a unit:**
     `GET /api/receiving-service/asns/3/{asn_id}/handling-units/{unit_id}/contents`
     - Returns `[{ "sku": "SKU-1", "quantity": 10 }]`.

### B. Received Units on a Goods Receipt (`MANAGER` or `WORKER`)

- **Old (`v2`):** `GET /api/receiving-service/goods-receipts/2/{receipt-id}/received-units`
  - Returns everything at once: `{ units: [...], contents: [...] }`.
  - **Important changes on this `v2` endpoint:**
    1. Now **`MANAGER` only** (workers will get `403 Forbidden` on `v2` — use `v3` for workers!).
    2. **`ReceivedUnitDto` changed:** `type` was removed and `id` was added!
       - Before: `{ "type": "...", "lpn": "...", "parentLpn": "..." }`
       - Now: `{ "id": "uuid", "lpn": "...", "parentLpn": "..." }`
- **New (`v3`):** *(works for both `MANAGER` and `WORKER`)*
  1. **Get a cursor page of received units:**
     `GET /api/receiving-service/goods-receipts/3/{receipt-id}/received-units?size=10&sort=lpn,asc` *(pass `&cursor=<nextCursor>` for subsequent pages)*
     - Optional filter: `parent_lpn` (case-insensitive **prefix** match, max 50 chars)
     - Allowed `sort` fields: `id`, `lpn`
     - Returns `CursorPageResponse` of `{ "id": "uuid", "lpn": "...", "parentLpn": "..." }`.
  2. **Get contents for one received unit:**
     `GET /api/receiving-service/goods-receipts/3/{receipt-id}/received-units/{unit_id}/contents`
     - Returns `[{ "sku": "SKU-1", "quantity": 10 }]`.

### C. `v3` Cursor Pagination Overview (Still on `/3/`, No `v4`)

Keyset/cursor pagination stays under **`/3/`** while **`v2`** offset/unpaginated endpoints remain unchanged:

- **Cursor-paginated `v3` endpoints:**
  - `GET /api/receiving-service/asns/3/search` *(offset `/2/search` stays `Page`)*
  - `GET /api/receiving-service/goods-receipts/3` *(offset `/2` stays `Page`)*
  - `GET /api/receiving-service/asns/3/{asn_id}/handling-units` *(unpaginated `/2` stays `AsnDetailsResponse`)*
  - `GET /api/receiving-service/goods-receipts/3/{receipt-id}/received-units` *(unpaginated `/2` stays `GoodsReceiptDetailsResponse`)*
- **Query params:** `cursor` (omit on page 1; pass `nextCursor` afterwards), `size` (default `10`, min `1`, max `100`), `sort` (`arrivalTimeline.actual` is excluded on `/asns/3/search` because it can be `null`), plus existing filters.
- **Error rule:** passing a blank/malformed `cursor` or changing `sort` / filters (`status`, `vendor`, `parent_lpn`, etc.) while keeping an old `cursor` returns **`400 Bad Request`** (`"code": "validation.invalid_cursor"`).

---

## 4. New ASN Summary Endpoint (`v2` vs `v3`)

Use this on the ASN detail header so you can show progress totals without loading all handling units:

- **Old (`v2`):** `GET /api/receiving-service/asns/2/{asn_id}`
  ```json
  {
    "id": "uuid",
    "asnNumber": "ASN-001",
    "vendorName": "Acme",
    "status": "ARRIVED",
    "expectedArrivalDate": "2026-12-15T10:00:00Z",
    "actualArrivalDate": "2026-12-15T10:05:00Z"
  }
  ```

- **New (`v3`):** `GET /api/receiving-service/asns/3/{asn_id}/summary`
  ```json
  {
    "id": "uuid",
    "asnNumber": "ASN-001",
    "vendorName": "Acme",
    "status": "ARRIVED",
    "expectedArrivalDate": "2026-12-15T10:00:00Z",
    "actualArrivalDate": null,
    "totalHandlingUnits": 50,
    "receivedHandlingUnits": 12,
    "totalQty": 1200,
    "receivedQty": 340
  }
  ```
  - Adds **`totalHandlingUnits`**, **`receivedHandlingUnits`**, **`totalQty`**, and **`receivedQty`** (`actualArrivalDate` can be `null` before arrival).

---

## 5. Other Important Stuff You Might Miss

1. **Empty `POST` Retries (`X-Idempotency-Key`) Are Fixed**
   - Every **`POST`** (including `/api/auth/login`) still requires a unique `X-Idempotency-Key` header (60s TTL).
   - Previously, retrying a `POST` that returns no body (`200` on `/scans/contents/{sku}` or `/{receipt-id}/closure`, `204` on `/completion`) broke with `409`.
   - Now retries with the same key replay the original `200`/`204` cleanly, and failed requests (`4xx`/`5xx`) release the key immediately so you can fix & retry.

2. **Pre-Scan Validation Endpoints Return Empty `200`**
   - `GET /api/receiving-service/receiving-sessions/2/validations/lpn/{lpn}`
   - `GET /api/receiving-service/receiving-sessions/2/validations/sku/{sku}`
   - Don't call `res.json()` on `200` — the body is empty (`200 OK` = exists in ASN, `409 Conflict` = not in ASN).

3. **Strict `sort` Field Whitelist**
   - Sending an unsupported `sort` property on paginated endpoints returns **`400 Bad Request`** (`validation.invalid_sort_field`):
     - `/asns/2/search`: `id`, `arrivalTimeline.expected`, `arrivalTimeline.actual`, `status`, `vendorName`, `receivingMode`
     - `/asns/3/search`: `id`, `arrivalTimeline.expected`, `status`, `vendorName`, `receivingMode`
     - `/asns/3/{asn_id}/handling-units`: `id`, `lpn`, `type`
     - `/goods-receipts/2` & `/goods-receipts/3`: `id`, `status`, `warehouseId`, `gateNumber`, `receivingMode`
     - `/goods-receipts/3/{receipt-id}/received-units`: `id`, `lpn`

4. **Warehouse Isolation Enforced (`409 Conflict`)**
   - `GET /asns/2/search` and `GET /goods-receipts/2` automatically scope results to the signed-in user's warehouse.
   - Creating an ASN for a different warehouse, or accessing/modifying another warehouse's ASN or Goods Receipt (including `v2` & `v3` unit/content/summary routes), returns **`409 Conflict`** with `"code": "asn.warehouse-mismatch"` or `"code": "receiving.warehouse-mismatch"`.

5. **Cookies & Headers Reminder**
   - Send `credentials: "include"` on all requests (`APP_SESSION` cookie).
   - Send `X-XSRF-TOKEN` (from `XSRF-TOKEN` cookie) on mutating requests (except `/api/auth/login`).
   - Send `X-Idempotency-Key: <uuid>` on every `POST`.
