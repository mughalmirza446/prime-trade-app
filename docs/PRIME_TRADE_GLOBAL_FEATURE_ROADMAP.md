# PRIME TRADE — International Feature Roadmap

This is the coordinated roadmap for the Official Web App, Owner Control and Android APK. A feature is marked **Existing** only when already present in the product; **Added in 1.13.63 / 1.13.65** means implemented in the relevant source or web deployment, with APK features still gated by their signed build and acceptance checks; **Planned** is not yet implemented.

## Existing platform foundation
- Business dashboard, invoices/cash memos, payments, expenses and customer/supplier records.
- Inventory and stock intelligence, purchase orders, supplier ledger and customer retention tools.
- Business analytics, section-level metrics, daily sales/collection/order goals and trend charts.
- PRIME TRADE Messenger, employee controls, attendance, Owner audit, data export and backup workflows.
- Game Zone, multiplayer access rules and Android offline features.

## Added in the coordinated upgrade
### Prime Operations Desk — Added in 1.13.63
- Owner and approved operations managers create and assign tasks by branch and active employee.
- Task title, instructions, category, priority, due date and accountable employee.
- Employee workflow: open → in progress → blocked / resumed → submitted for review.
- Manager workflow: approve completion, return for correction, reassign, cancel or reopen.
- Version checks prevent silent overwrites when two devices update the same task.
- Time-stamped task history with actor, action, old/new status and notes.
- Role and branch scoping; Owner Assistant is read-only; Game Only accounts cannot access business tasks.
- One Official API feeds Web and Android. Owner Control receives a signed, read-only snapshot.
- Android keeps a locally encrypted snapshot, isolated by employee and branch.
- Task records remain separate from invoices, customer balances, payments and stock ledgers.

### Smart Business Health & Action Center — Official Web v359 / Owner Control v209 / Android 1.13.65 source
- Read-only, role- and branch-scoped inventory, receivables, supplier-payables, document-proof and team-workflow indicators.
- Real percentages retain their denominator; low-stock, overdue invoice, overdue supplier bill and missing non-cash-proof indicators are not presented as arbitrary risk scores.
- Prioritised alerts include source section and a safe next step. No bill, payment, price, stock, reminder or customer record is changed.
- Official Web and Android use the same `/api/business-health` response. Android uses an employee/branch-isolated Android Keystore-encrypted offline snapshot.
- Owner Control receives a signed health summary and displays a private read-only radar; session lock clears the panel.
- Trash-aware active-record filters are applied to the Business Health denominators.

## Priority roadmap — next releases

### P1 · Operations intelligence
1. **Exception & Alert Center:** configurable rules for overdue invoices, low stock, supplier delays, unmatched receipts, failed syncs and approval queues. Alerts must show source records and severity; no automatic ledger edits.
2. **Workflow Builder:** Owner-configured triggers, approvals, escalation timers and notifications for purchase orders, expenses, discounts, price changes, returns and stock adjustments.
3. **Team Performance & SLA:** completion rates, ageing, turnaround time, overdue tasks and branch comparisons using real activity only.
4. **Calendar & Dispatch Board:** delivery windows, assigned drivers, route status, proof-of-delivery attachments and customer notifications.

### P2 · Inventory, sales and finance
5. **Barcode / QR Operations:** scan to receive stock, pick/pack orders, transfer between branches, count inventory and open product records. Preserve manual fallback for devices without scanning support.
6. **Demand & Reorder Forecasting:** explainable sales velocity and seasonality, suggested reorder quantities and supplier lead-time risk; Owner approval before purchase orders are created.
7. **Cash-flow & Receivables Forecast:** projected collections, invoice ageing buckets, payment-risk signals and scenario planning; show assumptions and uncertainty.
8. **Multi-currency & Regional Settings:** configurable currencies, exchange-rate timestamp/source, number/date formats and country-specific tax settings. Never assume a tax rate or silently convert posted records.
9. **Returns, Warranty & Quality:** return authorisation, inspection checklist, reason codes, replacements/refunds and linked stock/accounting entries with approval history.

### P3 · Customer, supplier and integration ecosystem
10. **Customer Portal:** secure order history, statements, invoices, payment instructions, delivery status and support requests.
11. **Supplier Portal:** purchase orders, confirmations, delivery appointments, supplier invoices and dispute records.
12. **Integration Hub:** documented API keys, webhooks, retry queue and delivery logs for approved email/SMS providers, payment gateways, accounting packages, shipping partners and e-commerce channels.
13. **Import & Data Mapping Studio:** guided CSV/Excel import, duplicate detection, field mapping, dry-run validation and rollback-safe batches.

### P4 · Security, reliability and AI governance
14. **Identity Hardening:** passkeys/MFA, device/session management, least-privilege permissions and optional SSO when identity-provider credentials are configured.
15. **Offline Sync Control Center:** encrypted local queue, server revisions, conflict resolution, retry visibility and clear last-synced timestamps. Financial writes stay server-confirmed.
16. **Backup & Recovery Drills:** scheduled versioned exports, integrity checks, restore rehearsal and recovery-point/recovery-time reporting.
17. **AI Document Intelligence:** extract draft data from supplier invoices, receipts and order documents; require human verification before posting.
18. **AI Risk & Forecast Assistant:** identify anomalies, unusual margin/price movement and demand risks with explanations, source links and confidence; recommendations never post transactions without authorised approval.

## Release gates for every platform
- One canonical API and data model across Official Web and Android; Owner Control receives only signed snapshots for its read-only panels.
- Permission, role, branch and ownership tests for every API.
- Unit, integration, emulator/device and responsive-browser checks.
- Security/dependency scans, encrypted local storage and backup/restore validation.
- No fabricated percentages, no silent financial edits, and no external integrations advertised as active until credentials and end-to-end delivery are verified.
