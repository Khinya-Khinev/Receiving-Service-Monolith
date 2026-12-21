---
title: Manager Operational Guide
audience: manager
module: manager-guide
doc_type: regulation
version: 2.0
language: en
---

# Manager Operational Guide

This guide covers every operational task, rule, and non-obvious behavior for **Managers** (and **Admins**, who inherit all manager permissions).

## Registering an Advanced Shipping Notice (ASN)

Before a shipment can be received, an ASN must be registered in `EXPECTED` status with:

- **Shipment details:** External reference number, ASN number, vendor name, and warehouse.
- **Expected arrival date:** Must be a **future date and time**. Past or current timestamps are not accepted.
- **Handling units:** At least one container with a container type label, an LPN barcode, and an optional parent container LPN.
- **Expected contents:** At least one product line linking a container LPN, SKU, and positive whole-number quantity (at least `1`).

### Structural Rules for a Valid ASN

An ASN will be rejected unless **all five** hierarchy rules are met:

1. **Same warehouse:** The ASN warehouse must match your assigned warehouse.
2. **At least one top-level container:** At least one handling unit must have no parent container (for example, a pallet or loose box).
3. **Valid parent references:** Every parent LPN referenced by a child container or product line must exist in the same ASN.
4. **No empty outer/leaf containers:** Every handling unit that contains no child containers must have at least one SKU line inside it. Parent containers (such as a pallet holding boxes) are allowed to have no direct SKUs of their own.
5. **No circular nesting:** Containers cannot form loops (for example, Box A inside Box B and Box B inside Box A, or a container inside itself).

### Uniqueness Rules on ASN Creation

- **ASN number** must be unique across all warehouses and all past shipments.
- **External reference number** must be unique across all warehouses and all past shipments.
- **Expected LPN barcodes** must be unique across **all** ASNs in the system, not just within a single shipment. Vendors cannot reuse an LPN from an earlier ASN.

### Important Note on Container Types

Although creating an ASN asks for a unit type label, the system currently stores every newly registered ASN handling unit as the default type and does not separate pallets from boxes by stored type. Use clear LPN naming conventions (such as `PLT-...` and `BOX-...`) and parent-child nesting to tell pallets apart from boxes.

## Reviewing and Monitoring ASNs

Managers can search ASNs in their warehouse by date range, status, and vendor.

### Progress Summary vs. Unit List

- **ASN Summary:** Shows expected and actual arrival times, current status, **total expected handling units vs. received handling units**, and **total expected SKU quantity vs. received SKU quantity**.
- **Handling unit list:** Lets you browse containers page by page and filter by parent LPN. Filtering by parent LPN matches the **beginning** of the barcode (case-insensitive, up to 50 characters) — for example, searching `PLT-1` matches `PLT-1` and `PLT-10`, not a barcode with `PLT-1` in the middle.
- **Unit contents:** Opening a container shows the SKUs and quantities expected inside it.

### Date Filter and Browsing Rules

- The "from date" filter on ASN search must be in the **past**.
- If both "from date" and "to date" are used, "to date" cannot be earlier than "from date".
- When changing filters or sort order on a paged list, browsing restarts from the first page.

## Opening a Goods Receipt

When the truck arrives at the dock, the manager opens a Goods Receipt by choosing:

- **ASN number** of the arriving shipment.
- **Dock gate number** assigned for unloading.
- **Receiving mode** for the dock operation (currently ASN Matching).

### What Happens Immediately When You Open a Receipt

1. The system confirms the ASN exists, belongs to your warehouse, and is still `EXPECTED`.
2. The ASN automatically changes to `ARRIVED` and records the current time as the actual arrival time.
3. The Goods Receipt opens in `OPEN` status at the specified gate.
4. Workers assigned to your warehouse can immediately see and join the receipt.

### Receiving Mode Independence Rule

The receiving mode selected when opening a Goods Receipt is **not required to match** the mode stored on the ASN. The **Goods Receipt's receiving mode** is the single source of truth: it is returned when the receipt opens and automatically inherited by every worker session that joins that receipt.

## Monitoring Active Receiving

While a Goods Receipt is `OPEN`, managers can inspect the handling units and SKU contents scanned so far:

- Each received handling unit records its LPN barcode and immediate parent LPN (it does not store a container type).
- Multiple workers can scan the same receipt at the same time. Because an LPN can only be scanned **once** per receipt, assign distinct pallets or boxes to each worker so they do not overlap on the same barcode.
- Managers can also join and scan cargo directly if needed, since the Manager role includes Worker permissions.

## Closing a Goods Receipt

Close the Goods Receipt once unloading and scanning are finished at the gate.

### When Is a Goods Receipt Considered Done?

The system allows closing a Goods Receipt **strictly when zero workers have an active (`IN_PROCESS`) session** on it.

It does **not** automatically require that:

- all expected pallets or boxes were scanned,
- scanned quantities match the ASN totals, or
- at least one worker scanned anything at all.

Because of this, **the manager is responsible for confirming on the dock** that unloading is truly complete (or that missing cargo should be reported as a shortage) before closing the receipt.

### What Happens When You Close a Receipt

All of the following happen together:

1. The Goods Receipt changes from `OPEN` to `CLOSED`.
2. The linked ASN changes from `ARRIVED` to `CLOSED`.
3. A **Discrepancy Report** is generated automatically if any SKU's total received quantity differs from the ASN's expected total.

Once closed, neither the Goods Receipt nor the ASN can be reopened. Late cargo found after closure cannot be added to the closed receipt and must follow a supervisor-approved separate delivery process.
