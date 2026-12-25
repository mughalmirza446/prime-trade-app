# PRIME TRADE Android 1.13.72

## Native grocery POS quantity and unit parity

- Added product-stock-unit-aware billing for piece, kg, g, litre, ml, pack, box, dozen and bottle items.
- Added quick quantity chips for 250 g, 500 g, 750 g and 1 kg, plus equivalent litre / millilitre presets.
- Saved invoice line items now include their selected stock unit so the Official API can verify and deduct inventory in the same base unit.
- Cash memo detail, PDF and receipt output display quantities and rates together with their units.
- Preserved barcode / SKU quick-add, branch-scoped product validation, offline draft queue, tax and payment rules.

## Shared privacy and data integrity

- Native business views continue to use the same authenticated Official APIs and workspace-scoped records.
- Official now records metadata-only business data access in its existing immutable audit ledger for Owner review; message content, customer details and payment values are not copied into that ledger.

## Graphics and compatibility

- Preserved the existing adaptive native game graphics tiers and low-memory animation budgets.
- No new Android permissions, paid SDKs, subscriptions or external game engines were added.
- The Game Zone remains independently accessible under the existing Owner-issued access rules.
