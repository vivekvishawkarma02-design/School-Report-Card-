# Universal Stock Management

## Overview
The Universal Stock module lets any school define its own inventory categories, items, variants, units, suppliers, and thresholds with **zero hard-coded item names or prices**. All legacy `OptionalFeeCatalogueItem` and 15-field `StockTransactionRecord` entries continue working seamlessly alongside new items.

## Firestore Collections (under `/organisations/{orgId}/`)
1. `stockCategories/{categoryId}` — School-defined categories (Books, Uniforms, Stationery, Sports, Lab, Canteen, or any custom name). Optional Quick Start templates create category names only when explicitly triggered by the user.
2. `stockItems/{itemId}` — School-defined items with `unit`, optional `variants` (e.g., S/M/L or colors), `sellingPricePaise` & `defaultCostPaise` (`Long` paise), `lowStockThreshold`, optional `linkedFeeHeadId` / `legacyCatalogueItemId`, and `active` flag.
3. `stockSuppliers/{supplierId}` — Supplier directory (name, phone, address, GST optional, active).
4. `stockSettings/{schoolId}` — Per-school settings: `allowNegativeStock` (default `false`; toggling requires `settings: edit`), `customUnits`, `defaultLowStockThreshold`, `autoCashBookOnStockPurchase`.
5. `stockTransactions/{txId}` — Append-only ledger (`allow update: if false`) supporting 10 `txType`s:
   - `STOCK_IN`, `ADJUSTMENT` (legacy + new)
   - `ISSUE_STUDENT`, `ISSUE_STAFF`, `ISSUE_CLASS`
   - `RETURN`, `DAMAGE_LOST`, `STOCK_TAKE_ADJUST`
   - `TRANSFER_OUT`, `TRANSFER_IN` (Owner-only)
6. `stockTransfers/{transferId}` — Two-step inter-school transfer workflow (Owner-only): `PENDING -> ACCEPTED | CANCELLED`. Conservation invariant guarantees `TRANSFER_OUT(-qty)` + `TRANSFER_IN(+qty) = 0` net across the organisation.

## Fee & Cash Book Integration
- **FREE**: Issues stock with zero fee impact.
- **ADD_TO_FEE_DUES**: Atomically appends a `StockDueCharge` to `studentFeeOverrides.stockDueCharges` (`FeeHeadType.STOCK_DUE`) and logs `ISSUE_STUDENT`. Appears in Fee Collection, Dues, Leaving Dues summary, and Parent total due (via `ChildSummaryTrigger.FEES` without exposing stock item details).
- **COLLECT_NOW**: Atomically creates a `FeeReceiptRecord` (`feeReceipts`) + `FeeAuditLog` + `ISSUE_STUDENT` transaction linked by `receiptId`.
- **Double-Deduction Guard**: Receipts linked to an `ISSUE_STUDENT` transaction via `receiptId` are not deducted a second time from legacy receipt counting.
- **Cancelled-Receipt Reversal**: When a linked `FeeReceiptRecord` is `CANCELLED`, its stock deduction is reversed cleanly in balance computation.
- **Lifecycle Safety**: Issuing stock to `LEFT` or `ARCHIVED` students is blocked.

## Valuation, Alerts & Reports
- Weighted-average unit cost computed purely from `STOCK_IN` & `OPENING` entries in `Long` paise.
- Low-stock alerts surface on Home (`HomeAttentionType.LOW_STOCK_ITEMS`) and Finance/Manage hub (`ROUTE_STOCK` badge).
- A4 PDF reports (Inventory Summary/Valuation, Low-Stock Alert, Stock Ledger) chunked at `<= 200` rows per page using `LogoLoading`, plus formula-safe CSV exports.

## Listener & Read Budget
- Observed lazily via `SharedCollectionListeners.observeOrgCollection` ONLY when `ModuleKey.STOCK` is active (0 background listeners when Stock is not open).
- Zero Cloud Functions. Zero stock catalog fields written to `childSummaries`.
