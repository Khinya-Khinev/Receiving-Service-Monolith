---
title: Worker Operational Guide
audience: worker
module: worker-guide
doc_type: regulation
version: 2.0
language: en
---

# Worker Operational Guide

This guide explains how warehouse workers join an open Goods Receipt, scan pallets, boxes, and goods, understand what gets accepted or declined, navigate back between containers, complete their work, and check daily statistics.

## Finding and Joining a Goods Receipt

Workers can view `OPEN` Goods Receipts for their own warehouse. When you are ready to unload at a dock gate:

1. Select the `OPEN` Goods Receipt for your assigned gate.
2. Join the receipt to start your **Worker Receiving Session** (status becomes `IN_PROCESS`).

### Joining Rules

- **One active receipt at a time:** You can only be actively joined to **one** Goods Receipt at a time. To move to another delivery, complete your current session first.
- **Same warehouse and open status only:** You cannot join a `CLOSED` receipt or a receipt belonging to another warehouse.
- **Teamwork in parallel:** Multiple workers can join the same `OPEN` Goods Receipt and scan different pallets or boxes at the same time.

## How Nested Scanning Works (Entering and Exiting Containers)

Think of scanning as stepping **inside** physical containers, one layer at a time. The app tracks your current location as a path of barcodes (for example, `/PLT-001/BOX-01`).

- **Scanning a handling unit (LPN):** Records that container **inside wherever you currently are**, and automatically **steps inside it**.
  - If you are at the top level (not inside any container), scanning `PLT-001` starts a top-level unit and puts you inside `/PLT-001`.
  - If you are inside `/PLT-001`, scanning `BOX-01` places `BOX-01` **inside `PLT-001`** and puts you inside `/PLT-001/BOX-01`.
  - If you are inside `/PLT-001/BOX-01`, scanning `INNER-01` places `INNER-01` **inside `BOX-01`** and puts you inside `/PLT-001/BOX-01/INNER-01`.
- **Scanning goods (SKU + quantity):** Records that SKU and quantity **directly inside the container you are currently in**. It does **not** move you out of that container, so you can scan several SKUs into the same box one after another.
- **Pressing Navigate Back:** Steps you **up one level** to the parent container (or back to the top level if you were inside a top-level unit).

### Step-by-Step Example

Suppose you unload pallet `PLT-100` containing two boxes: `BOX-A` (10 of `SKU-RED`, 5 of `SKU-BLUE`) and `BOX-B` (20 of `SKU-GREEN`):

| Step | Worker Action | What Is Recorded | Current Location |
| :--- | :--- | :--- | :--- |
| 1 | Scan LPN `PLT-100` | Top-level unit `PLT-100` | `/PLT-100` |
| 2 | Scan LPN `BOX-A` | `BOX-A` inside `PLT-100` | `/PLT-100/BOX-A` |
| 3 | Scan `SKU-RED`, qty `10` | `SKU-RED` × `10` inside `BOX-A` | `/PLT-100/BOX-A` |
| 4 | Scan `SKU-BLUE`, qty `5` | `SKU-BLUE` × `5` inside `BOX-A` | `/PLT-100/BOX-A` |
| 5 | **Navigate Back** | Exits `BOX-A` | `/PLT-100` |
| 6 | Scan LPN `BOX-B` | `BOX-B` inside `PLT-100` | `/PLT-100/BOX-B` |
| 7 | Scan `SKU-GREEN`, qty `20` | `SKU-GREEN` × `20` inside `BOX-B` | `/PLT-100/BOX-B` |
| 8 | **Navigate Back** | Exits `BOX-B` | `/PLT-100` |
| 9 | **Navigate Back** | Exits `PLT-100` to top level | Top level (none) |
| 10 | Scan next pallet `PLT-200` | Top-level unit `PLT-200` | `/PLT-200` |

> **Most Common Mistake:** Always press **Navigate Back** before scanning the next sibling box or pallet! If you finish `BOX-A` and scan `BOX-B` without going back, the system records `BOX-B` **inside `BOX-A`** (`/PLT-100/BOX-A/BOX-B`).

### Nesting Depth Rule

You are **not** limited to only pallet → box (2 layers). Deeper nesting (such as pallet → master box → inner carton → case) is supported. The only practical limit is that the combined slash-separated path (for example, `/PLT-001/BOX-01/INNER-01/...`) must not exceed **255 characters**.

### Loose Boxes and Goods Directly on a Pallet

- **Loose box:** Scan the box LPN at the top level, scan its SKUs, then navigate back.
- **Pallet with loose goods (no inner boxes):** Scan the pallet LPN, scan SKUs directly while inside the pallet, then navigate back.
- **No container-less goods:** You **cannot** scan a SKU when you are at the top level (not inside any handling unit). Scan a container barcode first.

## What Gets Accepted vs. Declined When Scanning

Every barcode you scan is automatically checked against the shipment's ASN:

| Check During Scanning | Result If It Fails |
| :--- | :--- |
| Does this **LPN** exist on the ASN? | **Declined** — the unit is not recorded. Set it aside and notify your manager. |
| Does this **SKU** exist on the ASN? | **Declined** — the item is not recorded. Set it aside and notify your manager. |
| Has this **LPN** already been scanned in this Goods Receipt (by you or a coworker)? | **Declined** — duplicates are blocked within the same receipt. |
| Is the barcode non-empty and at most **50 characters**? | **Declined** — invalid barcode format. |
| Is the SKU **quantity** a whole number of at least `1`? | **Declined** — zero and negative quantities are not allowed. |
| Are you currently inside a scanned container (when scanning a SKU)? | **Declined** — scan a handling unit first. |

### What Is NOT Blocked During Scanning

To keep unloading fast, scanning checks whether each LPN and SKU **exists somewhere** on the ASN, but it does **not** block you for:

- **Quantity differences** (receiving more or fewer units than expected for an expected SKU).
- **Container placement differences** (placing an expected SKU into a different expected box, or nesting a valid box under a different valid pallet).

Any quantity differences across the entire shipment are caught automatically later in the **Discrepancy Report** when the manager closes the Goods Receipt.

## Duplicate Scans Inside One Container

- **Same LPN twice in one receipt:** Never allowed, even by two different workers. Once you navigate back out of a box, you **cannot scan its LPN again** to reopen it.
- **Same SKU twice inside the same box:** Allowed. Each scan adds another quantity entry, and the system automatically **adds them together** for totals (for example, scanning `SKU-1` qty `4` and then `SKU-1` qty `6` counts as `10`).

## Navigating Back and Resuming Your Session

- **Navigate Back** only works while you are inside a container. If you are already at the top level (nothing scanned yet, or already backed out of your root pallet), going back further is refused.
- After a break or device screen timeout, check your active session view to see which Goods Receipt you are on and which container path you are currently inside before continuing to scan.

## Completing Your Session

When you finish unloading and scanning your assigned pallets or boxes:

1. Choose **Complete Session**. (You do not need to manually navigate all the way back to the top level first.)
2. Your session changes permanently to `COMPLETED`.
3. Everything you scanned in this session is automatically sent for **Put-Away**.
4. You are free to join another `OPEN` Goods Receipt, and once all other workers also complete their sessions, the manager can close this receipt.

> **Important:** Completing your session does **not** close the Goods Receipt, and you do not need to wait for coworkers before finishing your own session. However, completion is final — you cannot reopen the session to add forgotten items.

## Daily Statistics

Workers can view their daily receiving totals for the current day:

- **Receipts received:** Number of **distinct** Goods Receipts where you completed a session today.
- **Units scanned:** Total number of handling units (pallets, boxes, inner cartons) scanned across sessions you completed today.

**Timing note:** Daily statistics use **UTC midnight** as the day boundary and only count sessions **after they are completed**. Units scanned in a session that is still `IN_PROCESS` do not appear in daily totals until you complete it.
