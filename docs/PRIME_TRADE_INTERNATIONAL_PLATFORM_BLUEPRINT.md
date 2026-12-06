# PRIME TRADE — International Platform & Network Blueprint

**Scope:** PRIME TRADE Official Web App, private Owner Control System, and native Android application.  
**Document status:** Engineering blueprint; it does not represent a security certification, multi-region deployment, or production capacity guarantee.  
**Current mobile baseline:** 1.2.5 / versionCode 26 / package `com.primetrade.official`.

## 1. Product boundary

PRIME TRADE is designed as one connected business platform with three separate surfaces:

1. **Official Web App — operational system of record.** Customers, invoices/cash memos, payments, expenses, products, stock, suppliers, purchase bills, employee work profiles and operational activity are created and maintained here.
2. **Owner Control — private governance and control plane.** Owner verification, access approvals, employee/device oversight, audit review, secure backups, restore governance, system health and approved administrative commands live here. It must not create a second accounting ledger or become a second employee-operating app.
3. **Native Android — mobile operating client.** It provides role-filtered daily operations, encrypted local cache/outbox, controlled offline workflows, sync status, invoice detail and mobile diagnostics. Official remains authoritative for every accepted transaction.

**Data ownership rule:** Owner Control and Android consume or submit bounded operations to Official; neither silently edits or duplicates the source of truth.

## 2. Target network architecture

```
                   Users / Employees / Owner
                             |
               HTTPS + authenticated sessions
                             |
              +--------------+--------------+
              |                             |
       Official Web / PWA              Native Android
       operational client              mobile client
              |                             |
              +-------------+---------------+
                            |
                 Versioned Official API
                auth / authorization / rate limit
                            |
               +------------+------------+
               |                         |
         Operational DB             File / media store
        workspace-scoped             private access
               |
     transactional outbox + audit trail
               |
      signed, idempotent sync channel
               |
       Private Owner Control plane
       - owner session / passkey
       - approval queue
       - audit & staff monitoring
       - backup / restore governance
       - system health / sync status
```

The diagram is the target architecture, not a claim that every box is already deployed. Today, Official and Owner Control are separate hosted projects with a signed HMAC export/sync integration; Owner sync is scheduled and Owner dashboard refreshes periodically. The next network phase should move to incremental, versioned sync events without weakening the existing signed server-to-server boundary.

## 3. Security and trust boundaries

- Every request must be authenticated and authorized at the API. Hiding a screen or menu is not authorization.
- Use workspace/tenant-scoped records for every query and mutation. A user from Workspace A must never read, update, export, archive or delete records from Workspace B.
- Owner-only operations require the registered Owner identity plus a verified, short-lived Owner session. Staff sessions must not be accepted by Owner APIs.
- Owner-to-Official commands must be signed, time-bounded, replay-resistant and idempotent. Log the actor, approval, target, reason, request ID, result and timestamp.
- Use secure cookies, HTTPS-only endpoints, strict origin checks, safe redirects, rate limits, input validation, output filtering and least-privilege service access.
- Keep secrets in managed secret storage. Never put HMAC keys, API tokens, session cookies, customer records or invoice payloads in browser storage, Android diagnostics or application logs.
- High-impact actions (permission changes, restores, exports and permanent deletion) must use confirmation, audit records and where appropriate a second approval.
- Location remains a separately consented employee feature. Collect only what is required, show the employee when it is active and enforce the documented retention period.
- Do not describe the product as ISO, SOC 2, GDPR or OWASP certified unless a competent independent assessment has actually confirmed the relevant certification/attestation.

## 4. Data architecture and accounting integrity

### Workspace isolation
- Continue the current `user_id` and `workspace_owner_id` foundations while establishing a canonical `tenant_id`, `branch_id` and `legal_entity_id` model.
- Use database-enforced tenant filters/row-level security where supported, not only frontend filters.
- Add automated cross-tenant negative tests for every CRUD, search, export, archive, attachment and report endpoint.
- Index tenant + common filter keys together; do not fetch every record to render one screen.

### Financial records
- Treat posted invoices, payments, expenses, supplier bills and stock movements as auditable transactions.
- Corrections should use reversal/adjustment entries. Do not silently overwrite historical financial facts.
- Introduce journal entries and reconciliation controls before presenting a full balance sheet, P&L or net profit.
- Keep invoice totals, payments, customer balances, supplier payables and stock movement totals reconcilable to Official records.
- Use server-side calculations and validation for totals, discounts, tax, payment limits, stock availability and rounding.

### Multi-currency and tax
- Current live workspace base currency is PKR. The existing business date and display clock are Pakistan-focused (Asia/Karachi).
- Do not relabel PKR amounts as USD/AED/SAR or apply an arbitrary exchange rate.
- Before enabling foreign currencies, add a currency master, decimal precision rules, dated FX-rate source and provenance, transaction currency, base currency, exchange-rate snapshot per transaction, realized/unrealized FX accounting and reconciliation reports.
- Each branch/legal entity needs an explicit tax jurisdiction and tax configuration. Tax rules must be versioned and effective-dated. Support jurisdiction-specific invoice numbering, tax IDs and e-invoicing only after the relevant rules are verified.

## 5. International experience

### Locale and language
- Store language, locale, time zone, number format and calendar preferences separately from transaction facts.
- Use locale-aware dates, numbers, plural rules and currency formatting. Preserve original customer/product names and source text.
- Build tested English, Urdu, Arabic and Punjabi language packs. Urdu/Arabic need correct RTL layout, mirrored icons/navigation where appropriate, mixed-direction form inputs, accessible reading order and correct PDF/print layout.
- Translate all user-visible UI, validation errors, search empty states, emails, push notifications, exports, invoice PDFs, accessibility labels and help material before marking a language fully supported.
- Time-zone preferences affect presentation only. Store event timestamps in UTC; retain a business-local date/time and time-zone identifier where financial cut-off rules require it.
- Keep explicit labels for source timezone where displaying audit/device events.

### Regional rollout
- Add country, legal entity, branch, tax jurisdiction, default language, base currency, time zone, fiscal year and date format to an owner-governed workspace configuration.
- Introduce per-branch defaults only after migration and reconciliation tests. Do not let employees independently change company-wide currency, tax or calendar settings.
- Maintain a region-by-region compliance checklist before allowing new country registrations.

## 6. API, event and synchronization standards

- Version public API contracts (for example `/api/v1`) and define request/response schemas.
- Every write from Android or another client needs a globally unique idempotency key and a server-side duplicate response.
- Use a transactional outbox so business data and the event describing the change commit together.
- Deliver events at least once and make consumers idempotent. Track event ID, tenant, entity ID, entity version, event type, timestamp and correlation ID.
- Use incremental sync cursors and per-tenant checkpoints. A client must only advance its cursor after records are committed locally.
- Support conflict detection with entity versions, explicit 409 responses and review workflows for concurrent edits. Do not use last-write-wins for posted money/stock records.
- Use bounded pagination, filtering and field selection. Add backoff with jitter for rate limits and temporary server errors.
- Preserve the current HMAC Owner sync until a tested replacement is deployed. Do not expose sync credentials to the browser or Android.
- Build delivery status and retry queues for email/push notifications; respect customer consent and deduplicate reminders.

## 7. Android client requirements

- Continue the native-first architecture with a restricted authentication WebView only where required.
- Keep credentials and private offline payloads encrypted using Android Keystore-backed keys. Do not include private cache/outbox in consumer cloud backup.
- Every offline action must be marked local/provisional until Official acknowledges it. Rejected and conflict states must remain visible with recovery steps.
- Use idempotency keys and retry-safe WorkManager scheduling. Test app termination, reboot, low storage, network loss, token expiry and server 429/5xx responses.
- Maintain role-based module access and repeat permission checks on the server.
- Add real push delivery only with token lifecycle management, opt-in controls, notification privacy and verified ownership. Local sync-status UI is not remote push.
- Global language/layout preferences are currently device-local. The current app can apply the selected language direction; complete translation and actual regional rendering remain future work.
- Keep mobile accounting currency and posting calendar read-only from Official until a formally migrated multi-currency model exists.

## 8. Reliability, scale and disaster recovery

Do not infer capacity from a small live dataset. Establish target service levels and test them at staged concurrency.

| Stage | Engineering gate before scaling |
|---|---|
| Pilot / 100 active users | Tenant isolation tests, idempotency, backup restore drill, baseline latency and error dashboards |
| 1,000 active users | Load test realistic peak reads/writes, connection-pool tuning, pagination, queue backpressure, indexes and API rate limits |
| 10,000 active users | Multi-instance services, partitioning strategy where justified, event-driven sync, cache strategy, observability, failover and regional data requirements |

- Measure p50/p95/p99 latency, 4xx/5xx rate, database pool saturation, queue age, failed notification deliveries, sync lag, Android crash-free users and ANR rate.
- Set and publish RPO/RTO targets for each data class. Daily backups alone are not a complete disaster-recovery plan.
- Encrypt backups, verify checksums, retain immutable backup metadata and alert on missing/stale snapshots.
- Run recurring restore drills into an isolated environment. Confirm record counts, foreign-key integrity, permission boundaries and reconciliation totals before considering recovery successful.
- Keep a documented rollback path for code deployments and a separate safe restore plan for data.

## 9. Accessibility, privacy and compliance

- Target WCAG 2.2 AA for web interfaces and accessible Android controls, scalable text, TalkBack/keyboard support and reduced-motion handling.
- Use OWASP ASVS and OWASP API Security Top 10 as engineering test references; use NIST CSF 2.0 for risk/governance mapping and ISO/IEC 27001 as an ISMS reference where relevant.
- Complete a privacy/data inventory: purpose, lawful basis where applicable, data minimization, retention, access, export and deletion.
- Define data residency and cross-border transfer review before serving customers in regions with specific requirements.
- Publish an accurate privacy notice, terms, retention schedule and support/recovery route before public distribution.

## 10. Current implementation status

### Already present
- Separate active Official Web App and Owner Control projects.
- Workspace/user scoping foundations and role/permission checks in the Official API.
- Signed HMAC Owner export/sync integration.
- Owner email verification, passkey support, private session controls, employee approvals, audit, backup and Trash/archive surfaces.
- Android native workspace, encrypted local storage/outbox, WorkManager sync, role-aware modules, invoice details/PDF sharing and safe diagnostics.
- CI checks have previously passed for Android lint/tests, emulator smoke tests, dependency scanning, MobSF, secret scanning, APK integrity and release compilation.

### Newly added in the global-readiness foundation
- Official and Owner web settings include language/direction, display time-zone and locale controls; these are browser-local preferences.
- Web display number formatting continues to use the Official PKR currency; time-zone preferences affect the top display clock only.
- Owner Control has a dedicated Global Standards tab that documents its private role and connection to Official.
- Android settings add device-local language/layout and time-zone preference controls. The current source does not claim every screen is translated.
- PKR and Asia/Karachi remain the ledger and business-date defaults.

### Mobile workflow alignment
- Android cash memos now collect configurable tax / levy lines and preserve the breakdown in the encrypted offline outbox, subject to Official server revalidation.
- Android supplier purchase bills support Raw Material item creation, unit selection, supplier tax entry and explicit non-recoverable tax capitalization.
- Native Expenses includes Raw Material and Fuel / Energy categories.

### Not yet implemented — do not claim as live
- Workspace-level, server-synced regional configuration.
- Full verified translations across every module, email, PDF and notification.
- True multi-currency ledger, FX revaluation, jurisdiction-specific tax engine and tax/e-invoicing integrations.
- Fully event-driven incremental sync and a general external API platform.
- Independently validated 1,000/10,000-user performance capacity, multi-region failover or regulatory certification.
- Production Play Store signing and public launch assets if not completed through the release process.

## 11. Delivery phases

1. **Reliability first:** close payment reminder errors, verify all role gates, add tenant-isolation regression tests, measure sync lag and complete a backup restore drill.
2. **Workspace foundation:** tenant/branch/legal entity configuration, governed regional settings and migration tooling.
3. **International UX:** complete language packs, RTL, time zones, locale formatting, accessibility and PDF/email templates.
4. **Finance expansion:** multi-currency ledger, dated FX snapshots, tax configuration and jurisdiction-specific invoicing.
5. **Network scale:** versioned API, idempotent event/outbox pipeline, incremental sync, pagination and realistic load tests.
6. **Launch governance:** privacy/compliance review, restore and failover drills, production Android signing, Play Console testing and gradual release.

**Release rule:** Every phase must be tested against Official data, employee permissions, cross-tenant boundaries, accounting reconciliation and Android offline recovery before it is promoted to production.


## 10.1 Financial evidence and Owner-controlled PUS Tax

- Every new cash memo includes an Official-server-calculated fixed PUS Tax, enabled at PKR 1.00 by default. The workspace Owner can edit the amount or disable it; employee-supplied values cannot override the Owner's rule.
- Non-cash customer payments require the original bank/wallet slip before they can be saved, including the initial payment entered during cash-memo creation.
- Every supplier purchase requires its original bill/invoice attachment. An online initial supplier payment or later online supplier payment requires a separate payment receipt.
- Non-cash expense payments require an original payment receipt; cash entries do not.
- Original documents live in private Official storage, while Owner Control receives audit metadata linked to the relevant record. Viewing uses short-lived signed URLs and workspace/module permission checks.
- The mobile client uses the same validation rules and uploads originals before submitting online operations. Supplier purchase/payment and online proof flows are online-confirmed operations, not optimistic offline saves.
- Supported document formats are PDF, JPEG, PNG and WebP, up to 6 MB. Legacy records remain intact and are visibly marked as lacking a file rather than assigned invented evidence.
