---
title: State Machines and Operational Lifecycles
audience: all
module: lifecycles
doc_type: regulation
version: 2.0
language: en
---

# State Machines and Operational Lifecycles

The receiving process is governed by three coordinated lifecycles: the **ASN**, the **Goods Receipt**, and the **Worker Receiving Session**. Every completed transition is final and cannot be reversed.

## ASN Lifecycle

An Advanced Shipping Notice (ASN) tracks the high-level arrival and completion status of an inbound shipment.

| State | Meaning | What Is Allowed |
| :--- | :--- | :--- |
| `EXPECTED` | Registered in the system; truck has not started receiving yet. Actual arrival time is empty. | A manager in the same warehouse can open a Goods Receipt for this ASN. |
| `ARRIVED` | A Goods Receipt has been opened for this ASN. Actual arrival time is stamped automatically. | Active receiving is underway. A second Goods Receipt cannot be opened for this ASN. |
| `CLOSED` | Receiving is complete and finalized together with the Goods Receipt. | Final state. Read-only for history and review. |
| `CANCELLED` | Reserved status for cancelled shipments. | Not currently available as a user action. |

### ASN State Transitions

```text
[Create ASN] --> EXPECTED
EXPECTED     --> ARRIVED   (when Manager opens a Goods Receipt for this ASN)
ARRIVED      --> CLOSED    (when Manager closes the associated Goods Receipt)
```

### ASN Lifecycle Rules

- **One Goods Receipt per ASN:** A Goods Receipt can only be opened while the ASN is `EXPECTED`. Trying to open another receipt when the ASN is already `ARRIVED` or `CLOSED` is refused.
- **No separate ASN close action:** Managers cannot close an ASN on its own. It moves from `ARRIVED` to `CLOSED` automatically when the Goods Receipt is closed.
- **Automatic arrival timestamp:** The actual arrival time is captured when the Goods Receipt is opened and cannot be manually entered or backdated.
- **Irreversible:** Once an ASN is `CLOSED`, it cannot be reopened.

## Goods Receipt Lifecycle

A Goods Receipt tracks the active dock-receiving operation for one arrived ASN.

| State | Meaning | What Is Allowed |
| :--- | :--- | :--- |
| `OPEN` | Receiving is active at the assigned dock gate. | Workers from the same warehouse can join. Active workers can scan handling units and SKUs. Cannot be closed while any worker session is still `IN_PROCESS`. |
| `CLOSED` | Receiving is finalized; the linked ASN is also `CLOSED`. | Final state. No worker can join or scan. Automatically triggers the Discrepancy Report. |

### Goods Receipt State Transitions

```text
[Open Goods Receipt] --> OPEN
OPEN                 --> CLOSED   (when Manager closes receipt AND zero worker sessions are IN_PROCESS)
```

### Goods Receipt Lifecycle Rules

- **Prerequisite to open:** The ASN must exist, belong to the manager's warehouse, and be `EXPECTED`. Opening the receipt simultaneously creates the receipt as `OPEN` and marks the ASN as `ARRIVED`.
- **Prerequisite to close:** The receipt must be `OPEN`, belong to the manager's warehouse, and have **zero** workers with an `IN_PROCESS` session.
- **Completed worker sessions do not block closure:** Sessions marked `COMPLETED` are fine. A Goods Receipt may also be closed even if **no worker ever joined** it.
- **Partial closure is allowed:** Closing does not require 100% of expected pallets or quantities to be scanned. Missing goods are automatically reported as shortages.
- **Irreversible:** A `CLOSED` Goods Receipt cannot be reopened, joined, or scanned into.

## Worker Receiving Session Lifecycle

Each worker operates inside a Worker Receiving Session while scanning cargo for a Goods Receipt.

| State | Meaning | What Is Allowed |
| :--- | :--- | :--- |
| `IN_PROCESS` | Worker is actively assigned to one `OPEN` Goods Receipt. | Worker can scan LPNs and SKUs, navigate back up container levels, check their active container path, or complete their session. |
| `COMPLETED` | Worker finished their work and released the session. Completion time is recorded and active container position is cleared. | Final state for that session. Automatically triggers Put-Away for the units scanned in that session. |

### Worker Session State Transitions

```text
[Join OPEN Goods Receipt] --> IN_PROCESS
IN_PROCESS                --> COMPLETED   (when Worker completes their session)
```

### Worker Session Lifecycle Rules

- **One active session per worker:** A worker can only be `IN_PROCESS` on **one** Goods Receipt at a time. To work on another delivery, finish and complete the current session first.
- **No manager force-close:** Managers cannot force-complete another worker's active session. That worker must complete their own session before the receipt can be closed.
- **Empty completion is allowed:** A worker can complete their session even if they scanned zero handling units or items.
- **Irreversible:** Once a session is `COMPLETED`, it cannot be reopened or edited.

## How All Three Lifecycles Stay in Sync

| Action | ASN Status | Goods Receipt Status | Worker Session Status | Automatic Result |
| :--- | :--- | :--- | :--- | :--- |
| Manager registers ASN | `EXPECTED` | — | — | Ready for truck arrival |
| Manager opens Goods Receipt | `EXPECTED` → `ARRIVED` | → `OPEN` | — | Available for workers to join |
| Worker joins Goods Receipt | `ARRIVED` | `OPEN` | → `IN_PROCESS` | Worker starts scanning |
| Worker completes session | `ARRIVED` | `OPEN` | `IN_PROCESS` → `COMPLETED` | Put-Away sent for that worker's scanned units |
| Manager closes Goods Receipt | `ARRIVED` → `CLOSED` | `OPEN` → `CLOSED` | All must be `COMPLETED` (or none) | Discrepancy Report generated if any totals differ |
