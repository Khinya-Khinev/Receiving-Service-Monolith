---
title: Warehouse Receiving Overview and Glossary
audience: all
module: overview
doc_type: regulation
version: 2.0
language: en
---

# Warehouse Receiving Overview and Glossary

This regulation defines how inbound warehouse receiving works from the moment a delivery is pre-registered until goods are handed off for put-away and audited for discrepancies.

## End-to-End Receiving Flow

Every inbound delivery passes through three operational phases:

1. **Preparation (Manager):** Register an Advanced Shipping Notice (ASN) describing the expected shipment, then open a Goods Receipt at a physical dock gate when the truck arrives.
2. **Parallel Receiving (Workers):** One or more workers join the open Goods Receipt at the same time. Each worker scans handling units (pallets, boxes, inner cartons) and SKU quantities inside their own independent session. Every scanned barcode is checked against the ASN, and items not listed on the ASN are declined. When a worker finishes their portion, they complete their session, which automatically sends the units they scanned for **Put-Away**.
3. **Closure and Audit (Manager):** Once every worker session on the receipt is completed, the manager closes the Goods Receipt. Closing the receipt also closes the ASN and automatically triggers a **Discrepancy Report** comparing expected totals against total received quantities across all workers.

```text
[Manager] Create ASN (Expected)
    |
    v
[Manager] Open Goods Receipt at Gate (ASN -> Arrived, Receipt -> Open)
    |
    +--> [Worker A] Join -> Scan Units & SKUs -> Complete Session --> Put-Away for Worker A
    +--> [Worker B] Join -> Scan Units & SKUs -> Complete Session --> Put-Away for Worker B
    |
    v  (only when zero workers are still actively receiving)
[Manager] Close Goods Receipt (Receipt -> Closed, ASN -> Closed) --> Discrepancy Report
```

## Core Concepts Glossary

### Inbound Delivery / ASN (Advanced Shipping Notice)

An **ASN** is the pre-arrival electronic manifest of a shipment expected from a vendor at a specific warehouse. It records the vendor name, warehouse, ASN number, external reference number, expected arrival date, actual arrival time (recorded automatically when receiving starts), expected handling units (container hierarchy), and expected SKU quantities.

### Goods Receipt

A **Goods Receipt** is the operational receiving document opened by a manager at a specific dock gate when an inbound delivery arrives. It links one ASN to a physical receiving event and coordinates one or more parallel worker receiving sessions.

### Receiving Mode

The **Receiving Mode** specifies how a receiving operation is conducted. Currently, the only supported mode is **ASN Matching** (checking received cargo against the expected ASN).

By business rule, the receiving mode chosen when opening a Goods Receipt is **not required to match** the receiving mode stored on the ASN itself. The Goods Receipt's mode is the single source of truth for the dock operation and for every worker session that joins it.

### Worker Receiving Session

A **Worker Receiving Session** is a single worker's active workspace inside a Goods Receipt. It tracks which receipt the worker joined, when they started and finished, and which container they are currently scanning inside. Multiple workers can work on the same Goods Receipt at the same time, each in their own session.

### Handling Unit (LPN)

A **Handling Unit** is any physical tracked container that moves through the warehouse — for example, a pallet, a shipping box, or an inner carton. Every handling unit is identified by a **License Plate Number (LPN)** barcode. Handling units can be nested inside other handling units (parent-child relationships).

### Content (SKU and Quantity)

**Content** represents actual goods stored directly inside a handling unit. Each content entry records a **SKU** (product barcode/identifier) and a positive whole-number **quantity** (at least `1`). Goods cannot be recorded loosely without a container: a worker must always be inside a scanned handling unit before recording SKU quantities.

### Put-Away

**Put-Away** is the downstream warehouse task of moving received handling units from the receiving dock into storage locations. Put-Away is triggered automatically **per worker session** as soon as that worker completes their session, carrying the full container tree scanned by that worker.

### Discrepancy Report

A **Discrepancy Report** is the post-receipt audit comparing total expected SKU quantities from the ASN against total actual SKU quantities received across all workers on the Goods Receipt. It runs automatically after the manager closes the Goods Receipt and flags shortages, surpluses, and unexpected substitutions.

## Roles and Warehouse Access Hierarchy

Every user account belongs to **exactly one warehouse** and carries a cumulative role. Higher roles automatically inherit lower-role capabilities:

| Role | What They Can Do |
| :--- | :--- |
| **Worker** | View open Goods Receipts in their own warehouse, join a receipt, scan handling units and SKUs, navigate back out of containers, complete their own session, view their own daily statistics. |
| **Manager** | Everything a Worker can do, plus: register and search ASNs, view ASN summaries and expected unit details, open and close Goods Receipts, inspect full received unit details. |
| **Admin** | Everything a Manager and Worker can do, plus: register new manager and worker accounts and upload updated warehouse regulation documents to the AI assistant. |

## Warehouse Isolation Rule

Users can **only** view and operate on deliveries belonging to their own assigned warehouse:

- ASN and Goods Receipt lists only show records for your assigned warehouse.
- You cannot create an ASN for another warehouse, or open, view, join, or close another warehouse's ASN or Goods Receipt.
- If you need to handle deliveries at another facility, sign in with an account assigned to that warehouse.
