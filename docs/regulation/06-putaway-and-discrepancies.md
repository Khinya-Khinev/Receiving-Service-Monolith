---
title: Put-Away and Discrepancy Reporting Rules
audience: all
module: downstream-events
doc_type: regulation
version: 2.0
language: en
---

# Put-Away and Discrepancy Reporting Rules

Two important follow-up processes happen **automatically in the background** after receiving milestones: **Put-Away** and the **Discrepancy Report**.

## Put-Away Handoff

### When Put-Away Starts

Put-Away is triggered **for each worker individually**, immediately after that **worker completes their session** — **not** when the entire Goods Receipt closes.

- If Worker A finishes at 10:15 and Worker B continues unloading until 11:00, Worker A's scanned pallets move on to Put-Away at 10:15 while the Goods Receipt is still `OPEN`.
- Put-Away includes only the containers and goods **scanned by that worker during that session**. Other workers' scans are sent separately when each of them finishes.

### What Is Sent to Put-Away

- Every top-level handling unit scanned by that worker, together with its **full nested tree of child containers** (boxes, inner cartons, etc. to any depth).
- All SKU and quantity entries recorded directly inside each container.
- The session identifier and completion time.
- **Empty scanned containers are included:** If a worker scanned a container barcode without recording any SKUs inside it, that empty container is still included in the Put-Away handoff.
- **Empty sessions:** If a worker completes a session without scanning anything, the completion still sends an empty Put-Away handoff.

### Reliability

Put-Away delivery runs reliably in the background: completing your session finishes immediately, and if a temporary interruption happens during handoff, the system automatically retries in the background until delivered.

## Discrepancy Report

### When the Discrepancy Report Is Created

The Discrepancy Report is generated **once per Goods Receipt**, automatically after the **manager closes the Goods Receipt**.

- It does **not** run when an individual worker completes their session.
- Because all workers must finish before a receipt can close, the report always reflects the **combined total** received across every worker.

### How Discrepancies Are Calculated

The report compares **total expected quantity per SKU** across the entire ASN against **total actual received quantity per SKU** across the entire Goods Receipt (combining all containers and all workers).

> **Key Rule:** Discrepancies are calculated by **SKU totals across the whole receipt**, **not** box-by-box. If `SKU-1` × `10` was expected in `BOX-A` and a worker scanned `4` into `BOX-A` and `6` into `BOX-B`, the total is `10` and **no discrepancy is reported** for `SKU-1`.

### Discrepancy Types

| Comparison Result | Type | Meaning |
| :--- | :--- | :--- |
| Expected > `0`, Actual = `0` | **`SHORTAGE`** | Item was expected on the ASN but not received at all. |
| Expected > Actual (both > `0`) | **`SHORTAGE`** | Fewer units arrived than expected on the ASN. |
| Actual > Expected (both > `0`) | **`SURPLUS`** | More units arrived than expected on the ASN. |
| Expected = `0`, Actual > `0` | **`SUBSTITUTION`** | Unexpected SKU was received that did not appear anywhere on the ASN. |
| Expected = Actual | *(Not listed)* | Exact match — excluded from the report. |

### Example

| SKU | Expected Total (ASN) | Received Total (All Workers) | Discrepancy Outcome |
| :--- | :--- | :--- | :--- |
| `SKU-100` | `50` | `50` | Exact match — omitted |
| `SKU-200` | `20` | `15` | `SHORTAGE` (expected 20, actual 15) |
| `SKU-300` | `10` | `14` | `SURPLUS` (expected 10, actual 14) |
| `SKU-400` | `30` | `0` | `SHORTAGE` (expected 30, actual 0) |
| `SKU-999` | `0` | `5` | `SUBSTITUTION` (expected 0, actual 5) |

### When Nothing Differs

If every SKU matches its expected total and no unexpected SKUs were recorded, **no Discrepancy Report is generated**.

### Closing a Receipt With Partial or Zero Scans

If a manager closes a Goods Receipt after only part of the shipment was scanned — or when nothing was scanned at all — every missing expected SKU is automatically recorded as a `SHORTAGE`.
