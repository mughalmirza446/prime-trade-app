# PRIME TRADE International Business Systems Upgrade Blueprint

**Revision:** 2.0  
**Prepared:** 21 December 2026  
**Scope:** Official Web App, private Owner Control System, Android APK  
**Status:** N1 source integration in progress; later releases are planned and must not be treated as deployed.

## 1. Architecture principles

1. **One business source of truth.** Official Web App owns invoices, payments, expenses, products, stock movements, supplier bills, purchase orders, customer records and financial attachments. Owner Control is a separate governance plane. Android is a role-aware client and encrypted offline queue, not a second ledger.
2. **Server-side authorization.** Every API verifies the current account, workspace, branch and permission. Hiding a client-side button is never the security boundary.
3. **Least privilege.** Reports, Finance, Warehouse, CRM and Owner-only operations are independently scoped. Game-only identities never receive business aggregates or customer financial records.
4. **Audit before automation.** AI may summarize verified aggregates and recommend an action; it cannot autonomously post money, refund, change prices, write off balances, create purchase orders, send customer messages or delete records.
5. **Safe release process.** Existing records and PKR accounting must be preserved. Schema changes require additive migrations, a tested backup, rollback plan and data reconciliation.

## 2. Existing foundations discovered

The current codebase already contains an AI Business Assistant, Smart Inventory, customer ledger/CRM views, supplier and purchase-order functions, financial document attachments, a read-only financial reconciliation API, Owner risk analysis, passkey/OTP authentication, Owner signed sync, backup metadata verification, encrypted Android local storage and a server-acknowledged offline outbox.

This program upgrades and connects those foundations. It does not claim that each proposed function is already fully delivered.

## 3. N1 — AI Business Intelligence v2 (next update)

### Official Web App
- Add aggregate-only reconciliation context to the AI Business Assistant when the current server-side Reports permission is granted.
- Check invoice total/status/payment allocation, supplier bill payment allocation, stock movement versus on-hand stock, missing non-cash proofs and old pending document uploads.
- Respect workspace and branch scope in every SQL query. Exclude soft-deleted business records where applicable.
- Label indicators as **review items**, not fraud determinations. Do not return names, document contents, account numbers or transaction-level samples to the AI.
- Display the aggregate reconciliation counts beside the AI response. No automated ledger repair.

### Owner Control
- Expose backup-email delivery totals (sent/pending/failed) for the last 24 hours without exposing recipient addresses.
- Expand the live security review with the current audit-event snapshot count and Android app-session telemetry.
- Correct backup wording: storage size and SHA-256 metadata matching is not a restore test and does not prove that an archive can be recovered.

### Android APK
- Add a native, on-demand, read-only AI Business Review card to the business Dashboard.
- Call the same Official API; server-side permission enforcement remains authoritative.
- Do not render the card for Game-only or unapproved business profiles.
- Preserve AES-GCM encrypted offline records, Android Keystore credentials, HTTPS-only networking, restricted WebView bridge and short background relock.

### N1 release gates
- AI API JavaScript syntax passes and deployment dry-run is clear.
- Owner and branch-scoped test accounts receive only their permitted aggregates.
- Game-only, unapproved and Reports-denied accounts are denied the integrity section.
- AI request and dashboard query do not create or update business records.
- Android lint, unit tests, emulator navigation/security tests, debug and signed release builds all pass.
- Manual smoke test confirms identical source scope on Web and Android.

## 4. N2 — Smart POS & Finance

- Cashier shift start/end, opening float, cash-in/cash-out with reason and dual-control thresholds.
- End-of-shift cash reconciliation: expected cash, counted cash, variance, explanation and approval.
- Split tender and multi-method receipts with allocation to the same invoice.
- Refunds/voids as linked reversal entries; original financial rows remain auditable.
- Credit limits, due-date policy and discount approval bands.
- Receipt/invoice templates, regional tax profile and locale formatting.
- Mandatory proof attachment for online/non-cash payments; preserve current cash no-proof flow and supplier/expense document rules.
- Idempotency keys to prevent duplicate submission on retries.

**Acceptance:** invoice, customer-payment, supplier-payment and cash-drawer totals reconcile; duplicate retries are harmless; all reversals retain the original reference; proof policy is enforced server-side. Preserve PKR and the current configurable PKR 1 tax default until a separately tested country/currency migration is approved.

## 5. N3 — Inventory, Procurement & CRM

- Goods Received Note (GRN) linked to an approved Purchase Order and supplier bill.
- Supplier quotation comparison based only on recorded quotations and purchase history, not invented live prices.
- Stock transfer between approved branches/locations with dispatch and receipt confirmation.
- Batch/lot and expiry support where product type requires it.
- Reorder recommendations that consider configured thresholds and recorded sales velocity.
- Human approval before creating or sending a Purchase Order.
- Customer segmentation based on permitted invoice activity.
- Consent-aware reminders; no automatic customer contact without explicit workflow approval.

**Acceptance:** PO → GRN → supplier bill → stock movement traceability; branch-level stock reconciliation; no silent stock correction; customer-contact consent and audit events.

## 6. N4 — Enterprise Security & Audit

- Owner step-up authentication for deleting/exporting sensitive records, changing permissions, issuing backup restores and changing payment policy.
- Passkey-first sign-in with tested recovery; session inventory, revocation and device metadata.
- Formal role/permission matrix for every API and sensitive UI action.
- Append-only audit events with previous/next values or safe hashes, actor, action, object, time and correlation ID.
- Tamper-evident audit hash chain with periodic external anchor and verification job.
- Backup restore drills, retention schedule, encryption/key-rotation runbooks and incident response playbooks.
- Separate security assessment of Web/API and Android client.

**Acceptance:** negative role tests, cross-branch isolation tests, audit tamper tests, key rotation rehearsal, restore drill and independent penetration assessment. ISO/IEC 27001 certification must not be claimed without the formal audit.

## 7. N5 — Global Operations & Localization

- Multi-currency ledger with source/time stamp, FX rate, rounding and revaluation policy.
- Country-specific tax profiles with effective dates and tax audit report.
- Business timezone, locale, number/date format and language preferences.
- Document retention and data residency strategy per jurisdiction.
- Country-level compliance checklist reviewed by a qualified local professional.

**Acceptance:** no rewrite of historical PKR transactions; deterministic currency conversion; tax calculations verified with country-specific tests; legal/accounting review before regional launch.

## 8. N6 — Scale, Observability & Resilience

- API latency, rate-limit, error and database query-budget monitoring.
- Queue back-pressure, retry ceilings, dead-letter inspection and idempotent sync.
- Load tests for agreed concurrent users, invoice volume and sync throughput.
- Backup age, object-integrity, restore-success and restore-duration metrics.
- Incident severity, escalation, recovery time and recovery-point objectives.
- Staged deploy, health-gated rollout and documented rollback.

**Acceptance:** agreed capacity target achieved; alerts delivered; backup restore proven; rollback rehearsed; no increase in data-loss or cross-tenant risk.

## 11. N7 — Game Zone resilience and database query budget

- Inventory which UI entry points trigger progress, Game Memory, store, hub and coach calls on app/page startup.
- Coalesce concurrent identical requests into one in-flight promise; ensure the 17-game catalogue does not fan out duplicate per-game database requests.
- Use short-lived cache only for non-sensitive summaries; keep private Game Memory uncached across session boundaries.
- Add exponential backoff with jitter for HTTP 429/503 and honor Retry-After. Do not retry a non-idempotent checkpoint write without the original event ID.
- Keep Game Memory and progress reads batched (one query per snapshot), use keyset pagination for history/archive lists, and bound concurrent writes.
- Add API request correlation ID, query count/latency metrics, rate-limit counters and Owner-visible service health without exposing private game boards or chat.

**Acceptance:** simulate 100+ concurrent startup requests, verify bounded database calls and no duplicate rewards/checkpoints, preserve offline outbox data, and confirm recovery after a temporary 429/503.

## N7 — Game Zone resilience and database query budget

### Current implementation progress — 21 December 2026
- Added a managed Game Zone GET request coordinator for the hub, progress, store, private memory and match reads.
- Limits concurrent managed reads to four and coalesces identical in-flight GET requests.
- Caches only the non-sensitive dashboard summary GET endpoints for 650 ms, with a maximum of 50 cache entries. Cache is cleared on page hide/page show.
- Keeps Game Memory and Match reads in-flight-only; no stale checkpoint or match response is cached.
- Retries only idempotent GET responses for HTTP 429, 502, 503 and 504, up to two retries, with jitter and Retry-After support. POST writes, payment operations and Game Memory checkpoint POSTs are not automatically retried.
- Arena bootstrap retries only transient failures, with bounded exponential backoff and automatic refresh when connectivity returns or the page becomes visible.
- Official business workspace GET requests use bounded three-attempt backoff; POST/PUT/DELETE remain single-attempt.
- Game Zone sends coarse counters (safe GET retries, 429/503 hits, active and queued reads) through the existing 30-second throttled diagnostics event. Official migration 0049 adds `game_diagnostics` to the audit event allow-list without changing existing rows, so the telemetry insert is accepted by the database. Owner Control consumes the signed Official snapshot and displays per-session aggregate counters; it does not expose board data, private chat or business records.

### Verification status
- JavaScript syntax checks passed for the updated Game Zone request coordinator, Arena bootstrap, Game Zone client, Official app client, Game Zone activity API and Owner Control client.
- A controlled request-coordinator test passed: simultaneous identical reads shared one request pipeline; a simulated 503 was retried and recovered; the short-lived cache reused the successful GET; POST bypassed the read retry layer; eight distinct managed reads never exceeded four concurrent requests.
- A parser test confirmed that Owner diagnostics extract API retries, rate-limit hits and queue/active-read counters correctly.
- Full production 100+ concurrent-user load test, offline mobile testing, and sustained 429/503 recovery in a physical Android device remain outstanding release gates.

## 9. International reference frameworks

- NIST Cybersecurity Framework 2.0 for governance, identification, protection, detection, response and recovery.
- OWASP ASVS for Web/API verification; OWASP MASVS for Android application security.
- ISO/IEC 27001 as an information-security management-system readiness target.
- PCI DSS only if cardholder data enters the application's scope. Prefer hosted/tokenized payment collection so PRIME TRADE does not store card data.

These are implementation references, not a certification or compliance claim.

## 10. Release evidence policy

A feature is called **live** only after source changes are deployed, tests pass, role-denial behavior is verified and the production endpoint/UI is checked. A Git commit is not a signed APK. A green static scan is not a penetration test. A backup object's metadata check is not a restore proof. A visual screen is not evidence that a workflow is safe.
