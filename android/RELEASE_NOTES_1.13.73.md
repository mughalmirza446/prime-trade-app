# PRIME TRADE Android 1.13.73

## Batch and expiry inventory parity

- Added batch / lot code and optional expiry-date entry to each native supplier purchase line.
- Added batch / lot code and optional expiry-date entry to Warehouse stock-in.
- Added a live Warehouse batch and expiry radar using the same authenticated Official inventory endpoint.
- Lot quantities, expiry validation and sale allocation remain server-authoritative in the Official Web App; the APK does not create a separate stock ledger.
- The shared ledger allocates new sales by earliest expiry first (FEFO) and blocks expired batches from new invoices when eligible stock is insufficient.
- Existing historical stock is preserved as a legacy lot with no invented historic expiry date.
- Uses the existing stock-movements ledger and supplier bill item fields; no additional database tables, paid SDKs or subscription services were introduced.

## Compatibility and security

- Preserves existing weight-based POS, kg / g / litre / ml unit calculations, barcode workflows, supplier documents and Owner-approved access controls.
- Owner Control receives the lot register and consumption history through its signed Official snapshot and reports expiry risk / stock-ledger balance.
- Inventory endpoints remain authenticated and branch / permission scoped.
- Existing Game Zone and messaging functionality is unchanged.
