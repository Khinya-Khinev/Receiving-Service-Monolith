---
title: Business Invariants and Data Constraints
audience: all
module: invariants
doc_type: regulation
version: 2.0
language: en
---

# Business Invariants and Data Constraints

This document summarizes the key business rules, uniqueness scopes, container hierarchy invariants, and safety guarantees enforced across the receiving workflow.

## Receiving Mode Independence

- A Goods Receipt's receiving mode is **not required to match** the receiving mode stored on its ASN.
- The manager selects the receiving mode when opening the Goods Receipt.
- The Goods Receipt's receiving mode is the single source of truth: it is returned when the receipt opens and inherited by every worker session that joins that receipt.
- Currently, **ASN Matching** is the only active receiving mode.

## Handling Unit Hierarchy and Nesting Depth

### Arbitrary Nesting Is Allowed

Both expected ASNs and worker receiving scans **support arbitrary nesting depth** (for example: pallet → master box → inner carton → case). There is no 2-layer limit restricting receiving to only pallet → box.

- Both the expected ASN container path and the worker's active container path support up to **255 characters** (for example, `/PLT-01/BOX-02/INNER-03`).
- Put-Away preserves the **full nested tree** scanned by the worker at any depth.
- Discrepancy reporting sums SKU quantities across **all** containers at **every** nesting depth.

### Container Browsing Shows Immediate Parent

While deep nesting is preserved throughout receiving and Put-Away, the unit list views display each container alongside its **immediate parent LPN** (one level up). To inspect lower levels, filter by parent LPN (case-insensitive prefix match, up to 50 characters).

### Container Types (`PALLET`, `BOX`, `DEFAULT`)

- When registering an ASN, a unit type label is required, but newly registered ASN units are currently stored under the default type regardless of the label entered.
- Scanned received units do not store a container type label at all — only their LPN barcode and immediate parent LPN.
- **Operational guideline:** Use clear LPN naming prefixes (such as `PLT-` for pallets and `BOX-` for boxes) and parent-child nesting rather than relying on stored container types.

## ASN Structural Rules

Every ASN must satisfy all of the following rules when registered:

| Rule | Requirement |
| :--- | :--- |
| Non-empty shipment | Must contain at least one handling unit and at least one SKU content line. |
| Future arrival date | Expected arrival date must be strictly in the future. |
| Top-level container required | At least one handling unit must have no parent container. |
| Valid parent references | Every parent LPN referenced by a child container or SKU line must exist in the same ASN. |
| No empty leaf containers | Every container with no child containers must contain at least one SKU line. Parent containers holding child containers may have no direct SKUs. |
| No loops | Container nesting cannot form cycles (for example, Box A inside Box B and Box B inside Box A). |
| Positive quantities | Every expected SKU quantity must be a whole number of at least `1`. |
| Matching warehouse | The ASN must belong to the same warehouse as the manager registering it. |

## Uniqueness Scope Rules

Uniqueness rules differ between expected ASN records and actual received scans:

| Identifier | Uniqueness Scope | If Duplicated |
| :--- | :--- | :--- |
| ASN number | **Global** (across all warehouses and past shipments) | Rejected |
| External reference number | **Global** (across all warehouses and past shipments) | Rejected |
| Expected ASN LPN barcode | **Global** (across all ASNs and warehouses) | Rejected |
| Received LPN barcode | **Per Goods Receipt** (cannot appear twice in one receipt, even across different workers) | Rejected |
| Same SKU inside same container | **Not restricted** (may be scanned multiple times into one container) | Allowed; quantities are summed |
| User email | **Global** | Rejected |
| Active worker session (`IN_PROCESS`) | **Per worker** (at most one active session at a time) | Rejected until current session is completed |

## Barcode, Quantity, and ASN Check Rules

- **Barcode length:** Scanned LPN and SKU barcodes must be non-blank and at most **50 characters**.
- **Minimum quantity:** Every scanned quantity must be a whole number of at least `1`. Zero and negative values are refused.
- **No loose SKUs without a container:** A worker must be inside a scanned handling unit before recording any SKU quantity.
- **What ASN checking verifies:** Scanning automatically declines any LPN or SKU that does **not** exist on the linked ASN. It does **not** reject quantity overages/shortages or expected items placed inside a different expected container; receipt-wide quantity mismatches are surfaced in the Discrepancy Report on closure.

## Parallel Work and Network Safety

- **Team safety:** Multiple workers can join and scan the same open receipt simultaneously without corrupting each other's sessions. Closing a receipt locks it momentarily so no new worker can sneak in at the exact moment closure checks for active workers.
- **Safe retries on spotty Wi-Fi:** If a handheld scanner retries the exact same action within **60 seconds** after a temporary connection drop, the system recognizes the duplicate attempt and avoids creating duplicate containers or double-counting SKU quantities. If an action failed due to an error, you can fix the issue and try again immediately.
- **Paged lists:** Lists show **1 to 100** items per page (10 by default). Changing filters or sort order restarts browsing from the first page.
