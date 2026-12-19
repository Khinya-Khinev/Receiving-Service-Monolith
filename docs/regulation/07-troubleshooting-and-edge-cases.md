---
title: Troubleshooting and Dock Edge Cases
audience: all
module: troubleshooting
doc_type: regulation
version: 2.0
language: en
---

# Troubleshooting and Dock Edge Cases

Use this guide when a worker or manager runs into a rejected scan, a blocked action, or an unusual situation on the dock.

## Worker Scanning and Session Situations

### A scanned LPN barcode is declined as not in the ASN

- **Why:** The LPN barcode you scanned does not exist anywhere on the shipment's ASN.
- **What to do:**
  1. Re-scan carefully to rule out a misread or scanning the wrong shipping label.
  2. Confirm with your manager that this pallet or box actually belongs to the truck at your dock gate.
  3. Set the unexpected container aside for manager review — do not substitute a different barcode.

### A scanned SKU barcode is declined as not in the ASN

- **Why:** The SKU barcode does not appear on any expected line of the shipment's ASN.
- **What to do:**
  1. Check that you scanned the product SKU barcode (and not a box LPN or carrier tracking label).
  2. Set the item aside and notify your manager as a potential mis-ship or substitution.

### A scanned LPN is declined as already scanned

- **Why:** Every LPN barcode can only be scanned **once** inside a single Goods Receipt — whether by you earlier or by a coworker on the same delivery.
- **What to do:**
  - Check whether another worker already scanned this pallet or box. Never invent a fake barcode to force it through.
  - If you scanned the box yourself, pressed **Navigate Back**, and then realized you forgot an item inside it, you **cannot scan that LPN again** to reopen it. Report the missed SKU and quantity to your manager right away.

### You cannot scan a SKU because no container is selected

- **Why:** You are at the top level (not inside any scanned pallet or box), either because you have not scanned a container yet or because you navigated back out of your last container.
- **What to do:** Scan the handling unit LPN barcode first, then scan the SKUs inside it.

### You cannot join a Goods Receipt because you already have an active session

- **Why:** Each worker can only be actively joined to **one** Goods Receipt at a time.
- **What to do:** Check your active session view to see which delivery you are still joined to, finish scanning there, and press **Complete Session** before joining a new delivery.

### Navigate Back is refused

- **Why:** You are already at the top level (not inside any container), or your session is no longer active.
- **What to do:** Check your active container path. If none is shown, you are ready to scan the next top-level pallet or complete your session.

### You accidentally scanned a sibling box without pressing Navigate Back

For example, after finishing `BOX-A` inside `PLT-1`, you forgot to navigate back and scanned `BOX-B`. The system records `BOX-B` inside `BOX-A` (`/PLT-1/BOX-A/BOX-B`).

- **Can you undo or move it?** Not directly — recorded scans cannot currently be edited or deleted.
- **What to do:** Tell your manager and put-away lead about the misplaced nesting before completing your session. Note that **SKU totals in the Discrepancy Report remain accurate**, because discrepancies sum quantities across the entire receipt regardless of nesting.

## Manager and ASN Situations

### You cannot close a Goods Receipt because workers are still active

- **Why:** At least one worker session on that Goods Receipt is still `IN_PROCESS` (or the receipt was already closed by another manager).
- **What to do:** Check with the workers assigned to that dock gate and ask them to complete their sessions. Managers cannot force-complete a worker's active session. Once everyone has finished, close the receipt.

### A worker went home without completing their session

- **Impact:** That Goods Receipt **cannot be closed** until the worker signs back in and completes their session (or IT/support resolves the open session).
- **Prevention:** Make pressing **Complete Session** a mandatory step before breaks or end-of-shift sign-out.

### You cannot open a Goods Receipt for an ASN

- **Why:** A Goods Receipt can only be opened while an ASN is `EXPECTED`. Most commonly, another manager already opened a receipt for this truck (`ARRIVED`), or the shipment is already `CLOSED`.
- **What to do:** Check the Goods Receipts list for an existing open receipt linked to that ASN instead of opening a new one.

### Warehouse mismatch message

- **Why:** The ASN or Goods Receipt belongs to a different warehouse than your signed-in account.
- **What to do:** Confirm you picked the right shipment and are signed into the account for that warehouse.

### An ASN cannot be registered because of duplicate identifiers

- **Why:** ASN numbers, external reference numbers, and expected LPN barcodes must all be **unique across all past and present shipments** and all warehouses.
- **What to do:** Verify the shipment was not already registered. If a vendor reused an old LPN barcode from an earlier shipment, ask for a new unique LPN before registering the ASN.

### An ASN is rejected for invalid details

Common reasons an ASN fails registration:

- Expected arrival date is not in the future.
- Every unit has a parent LPN (at least one top-level unit is required).
- A container or SKU line references a parent LPN that does not exist in the ASN.
- A leaf container (a box/unit with no child containers) has no SKU lines inside it.
- Container nesting contains a loop (for example, A inside B and B inside A).
- Any expected SKU quantity is less than `1`.

## General Situations

### Fewer goods arrived than expected (or nothing arrived at all)

Do **not** enter fake zero quantities to finish a delivery. Workers simply scan what actually arrived (matching the ASN) and complete their sessions. When the manager closes the Goods Receipt, all unscanned expected SKUs automatically show up as `SHORTAGE` in the Discrepancy Report.

### Wi-Fi dropped right as you pressed a button

Wait a moment and let the app retry automatically. If a repeated request arrives within **60 seconds**, the system recognizes it and prevents duplicate containers or double-counted quantities.

### Returning to a second delivery after finishing the first

Once you complete your session on one Goods Receipt, you are free to join another `OPEN` Goods Receipt right away. Your previous completed work stays archived and separate from your new active session.

### A paged list resets or rejects the current page

If filters (such as status, vendor, or parent LPN) or sort order are changed while viewing page 2 or later, clear your position and reload from page 1.
