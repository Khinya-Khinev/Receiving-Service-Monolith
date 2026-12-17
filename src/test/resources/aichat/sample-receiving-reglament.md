---
title: "Warehouse Receiving Regulations"
department: "Inbound Logistics"
---

# Warehouse Receiving Regulations

## 1. General Rules

All inbound deliveries must arrive with an approved Advanced Shipping Notice (ASN).
Dock supervisors verify seal numbers before opening trailer doors.

## 2. Pallet Inspection

### 2.1 Damaged Goods

Quarantine any pallet showing crushed corners, torn shrink-wrap, or moisture staining.
Attach a red hold tag with the ASN reference and notify the shift manager immediately.

## 3. Scanner Configuration

```yaml
# Default handheld scanner profile (do not treat as a Markdown heading)
scanner:
  mode: barcode-1d-2d
  timeoutSeconds: 30
```

## 4. Detailed Receiving Procedure

Step one requires unloading pallets onto the staging lane while verifying that every license plate number matches the expected manifest. Operators must inspect outer packaging integrity, confirm batch labels remain legible under overhead lighting, and record any missing unit labels before moving stock toward put-away zones. If a discrepancy appears between physical pallet counts and the ASN manifest, the operator must pause put-away transfer, photograph the pallet from two opposite angles, and escalate the variance to the receiving supervisor within fifteen minutes of dock arrival.

Step two covers mixed-SKU handling units that contain multiple stock keeping units inside nested cartons or totes. Each nested carton must be opened only at an authorized inspection station equipped with calibrated barcode scanners and protective ESD mats when electronics are present. Operators scan the parent pallet LPN first, then scan each inner tote LPN, and finally scan individual item barcodes alongside verified lot numbers and expiration dates. Items within thirty days of expiration must be routed to the short-shelf-life holding bay rather than standard reserve racking.

Step three defines temperature-controlled and hazardous-material verification rules for inbound docks. Cold-chain trailers require continuous data-logger verification confirming temperatures stayed between two and eight degrees Celsius throughout transit; any excursion exceeding thirty minutes triggers mandatory quality-assurance hold status. Hazardous containers must display intact UN hazard diamonds, legible safety data sheet identifiers, and secondary containment pallets prior to entering indoor storage aisles. Operators must never stack flammable cartons above eye level or place oxidizers adjacent to organic solvents in staging lanes.

Step four establishes session closure, audit sign-off, and reconciliation timelines at the end of every shift. Before closing a worker receiving session, the operator confirms all scanned quantities against physical staging counts, resolves any open exception flags, and parks mobile equipment in designated charging bays. The receiving manager then reviews discrepancy summaries generated after goods receipt closure, approves outbound discrepancy reports for vendor claims, and releases verified inventory for automated put-away dispatch.
