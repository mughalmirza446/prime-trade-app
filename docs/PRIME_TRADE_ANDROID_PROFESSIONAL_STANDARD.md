# PRIME TRADE Official Android — Professional Product Standard

**Product:** PRIME TRADE Official Android  
**Current package:** com.primetrade.official  
**Current build baseline:** versionName 1.2.6, versionCode 27, minSdk 24, targetSdk 36  
**Companion system:** PRIME TRADE Official Web App + private PRIME TRADE Owner Control

## 1. Product promise

The Android app is the daily operating tool for authorised PRIME TRADE owners and employees. It must make billing, customer accounts, payments, inventory, suppliers and reporting fast and dependable on a phone. It is not just a WebView wrapper: the signed-in experience should remain a native Android workspace, with the restricted WebView used only for the approved authentication bridge.

The Official Web App remains the business system of record. Owner Control remains a separate, private administration surface. Employee accounts must never inherit owner-only controls.

## 2. Professional user experience

### Visual system
- Keep the approved PRIME TRADE navy, gold and white identity.
- Use one consistent typography scale, spacing system, card shape, icon family and button hierarchy.
- Use clear page titles, concise helper text, loading states, empty states, error states and confirmation states.
- Keep primary actions visually obvious and place destructive actions away from routine actions.
- Use a minimum 48dp interactive target wherever practical. Support Android font scaling, TalkBack labels, readable contrast and keyboard navigation.
- Keep mobile navigation simple. The main destinations are Home, Sales, Stock and More; the full module list is grouped in the module drawer.
- Build adaptive layouts for compact phones, large phones, tablets, foldables, landscape and split-screen. Use a wider two-pane layout when space allows.
- Support English and Urdu, including correct right-to-left layout, number/date presentation and form alignment. Language selection must not translate business names or stored transaction data.

### Standard screen pattern
Every module should have: a title and short explanation, a search/filter area, a clear primary action, a record list, a detail view, empty/loading/error states, and a visible indication when data is local, pending, synced or rejected.

## 3. Navigation and role permissions

The module menu must show only business modules assigned to the signed-in employee. The server remains authoritative and must independently enforce the same access policy.

| Module | Professional capability |
|---|---|
| Dashboard | Today's sales, collections, receivables, expenses, stock alerts, pending sync and recent activity |
| Customers | Search, customer profile, contact details, opening balance, running ledger and payment history |
| Sales / Cash Memos | Multi-item invoice, customer, discount, due date, partial payment, unpaid balance and invoice preview |
| Products | SKU, barcode, category, unit, purchase price, sale price, reorder level and product history |
| Warehouse | Stock IN/OUT, adjustments, stock ledger, low-stock alerts and stock valuation |
| Payments | Invoice-linked and account payments, payment method, date, receipt and reversal controls |
| Expenses | Category, amount, date, note, proof/attachment and expense history |
| Suppliers | Supplier profile, purchase bills, payable balance, supplier payments and supplier ledger |
| Reports | Date-filtered sales, collections, receivables, payables, expenses, stock and margin/profit views |
| Notifications & Sync | Pending/failed records, sync state, reminder events and actionable error details |
| Profile | Employee identity, designation and assigned permissions |
| Settings | App security, device privacy, language, diagnostics, app version and sign-out safeguards |

A staff member must see only their permitted modules and data. Owner permissions, employee presence controls, role assignments and permanent-deletion controls stay in Owner Control.

### Device-local global preferences (added in build 24)
- App Settings now contains a Global language & regional preferences panel.
- The user can save English, Urdu, Arabic or Punjabi as a device-local language/layout preference; Urdu and Arabic select right-to-left layout direction.
- The user can save a preferred display time-zone profile from a curated list.
- The current module copy is not yet fully translated. The UI must not claim full localization until all screens, accessible labels, validation messages, PDFs and notifications have verified language packs.
- These preferences are stored locally on the device and are not sent to Official or Owner Control.
- Accounting currency remains PKR from Official. The mobile client cannot independently change the ledger currency, exchange rate, tax region or posting calendar.
- Transaction dates, due dates and financial periods continue using the Official business calendar, Asia/Karachi, until a controlled regional migration is implemented and reconciled.


### Tax and supplier raw-material mobile workflows (added in build 26)
- Native cash memos accept up to eight configurable percentage or fixed PKR tax / levy lines (for example, Fuel Tax or GST). Values are calculated after discount and placed in the encrypted offline outbox; Official remains authoritative and recalculates the final saved invoice on sync.
- Native supplier purchase bills can add new/reused Raw Material products with an explicit unit (kg, liter, piece, bag, carton or pack).
- Supplier bill tax can be entered on mobile; tax is included in the supplier payable total. A separate checkbox includes the tax in inventory cost only when the Owner marks it as non-recoverable.
- Expense categories include Raw Material and Fuel / Energy. Supplier bills must not be re-entered as a second expense.
- Supplier purchase operations still require an online server validation. Cash memo drafts remain provisional until Official acknowledges the sync.

## 4. Business rules and transaction safety

- A bill must use server-confirmed product/customer identifiers whenever available. Locally created records need stable client mutation IDs until acknowledged by the server.
- Invoice totals must be calculated from line items and validated again by the Official server. Discounts, partial payments, due dates and rounding need consistent rules.
- A payment must not silently exceed the selected invoice balance. Unlinked account payments must be clearly labelled.
- Stock OUT must check available stock, including pending offline sales and adjustments. The server must repeat the check when the mutation arrives.
- Supplier purchases must update supplier payable and stock in one server-side transaction. Supplier payments must be linked to the correct supplier account.
- Rejected transactions must remain visible with a reason and must never be shown as completed.
- Any reversal, refund, void or correction needs a separate auditable transaction; do not rewrite historical financial records silently.

## 5. Offline-first behaviour

The app already has encrypted local storage, a pending mutation outbox, a WorkManager sync worker and server-acknowledgement handling. Maintain those safeguards.

### Current behaviour confirmed in source
- Customers, products, cash memos/invoices, customer payments, expenses and stock movements can be saved to the encrypted local outbox for later sync.
- Cached customers, products, invoices, payments, expenses and stock records can be read offline.
- Supplier records can be viewed from the saved supplier snapshot, but supplier creation, purchase bills and supplier payments currently require an internet connection.
- Customer and supplier financial ledgers require the appropriate permission and a successful server request for a complete live statement.
- A record must leave the outbox only after a valid server acknowledgement. Corrupt entries must be quarantined, not repeatedly transmitted.
- The interface must distinguish **Saved on this phone**, **Waiting to sync**, **Synced with Official**, **Rejected — action needed** and **Conflict — review required**.

### Next offline requirements
- Define an explicit offline capability matrix for every action.
- Add safe conflict resolution for concurrent edits and duplicate submissions.
- Use idempotency keys for every write. Test retries after app termination, network loss and server timeouts.
- Never claim a local invoice, payment, supplier purchase or stock adjustment is final until Official confirms it.
- Show last successful sync time and the number of queued, rejected and quarantined records without truncating important warnings.

## 6. Search, filters and record detail

### Implemented in the current Android source
- Live text search across customer name/phone/email/address, invoice number/customer, product name/SKU/barcode/category, warehouse products, payments, expenses, supplier name/contact and purchase bill number/supplier.
- Searchable lists show a no-match state and provide accessible search-field labels.
- Invoice cards open a detail view. Online records are fetched through the Official invoice-detail endpoint, which scopes the invoice to the signed-in workspace and checks Cash Memos permission.
- Pending offline cash memos are reconstructed from the encrypted local outbox and marked **Pending sync**.
- Invoice detail shows item rows, subtotal, discount, total, received amount and remaining balance.
- Invoice PDF sharing uses a private app-scoped FileProvider. The PDF distinguishes server-confirmed invoices, cached summaries and provisional offline drafts. Missing cached item detail is explicitly labelled.

### Implemented in 1.4.2 Android source
- Cash Memo item lines can scan a product barcode / SKU and select the matching cached product.
- If the Google Code Scanner module is already installed, scanning is available offline. A first-time component install still requires internet.
- Prime Snake is a self-contained offline mini-game with a portrait board, swipe gestures, large directional controls, pause/resume, restart, three speeds and a device-local best score. It does not read or write business records.
- The workspace's fixed POS Tax is displayed and stored in the invoice as **POS Tax**. The existing Official setting/API keys remain compatible; one POS Tax line is inserted automatically, and attempts to add a second custom POS Tax are rejected.

### Remaining refinements
- Add status and date filters to each transaction list, plus pagination/incremental loading for very large histories.
- Add a full invoice edit/void/reversal workflow only through auditable Official server operations. Never silently rewrite a confirmed invoice.
- Add print-preview and real-device layout checks for long invoices, Urdu item names and multi-page PDF output.

## 7. Reports and exports

### Implemented in the current Android source
- Report date range with strict YYYY-MM-DD validation.
- Invoice sales, customer receipts and expenses are filtered by their business date within the selected range.
- Customer receivables are deliberately labelled as an all-time cached estimate; stock valuation and low-stock counts are current snapshots, not period totals.
- Cash movement is labelled as receipts less recorded expenses and is never presented as net profit.
- CSV summary export includes the selected report period, generation date, last-sync label and provisional queue status.
- Finance metrics are omitted from the CSV when the signed-in employee lacks the corresponding permission.
- CSV and invoice PDF files are created in app-private cache and shared through the app-scoped FileProvider, not broad public storage.

### Remaining refinements
- Add detailed invoice/payment/expense/payable/stock movement reports with customer, supplier, product and status filters.
- Add a full purchase and stock valuation report with cost-method definitions.
- Add PDF report layouts and verify their rendering on physical Android devices.
- Gross margin and net profit must remain disabled until all cost, return, discount and expense rules reconcile with Official records.

## 8. Notifications and reminders

The current Notifications screen reports local sync/queue status and recent records. It is not yet a complete remote push-notification service.

The professional service should support permission-aware in-app and push alerts for sync failures, due invoices, payment confirmations, low stock, supplier payables and Owner-issued notices. Users must be able to control non-essential notification categories. Do not expose customer financial details on a locked-screen notification.

Email reminders are a separate server-side feature. Respect customer contact preferences, consent and reminder schedules. Record delivery attempts and prevent duplicate sends.

## 9. Security and privacy

Preserve the existing protections:
- Exact-origin authentication bridge; HTTPS-only official API; no arbitrary host or redirect forwarding.
- Android Keystore-backed AES-GCM encryption for credentials and local business payloads.
- App lock using Android biometrics/device credentials.
- Minimal Android permissions; no unnecessary location, contacts, SMS, microphone or broad storage access.
- Android cloud backup disabled for private local cache/outbox.
- Employee permissions checked by both the app and server.
- No credentials, cookies, session tokens, customer records or invoice data in diagnostics, crash logs or analytics.

Before public release, complete a privacy review, publish a real privacy policy, complete the Play Console Data safety form accurately, define retention/deletion behaviour and provide a support/recovery path. Do not claim the app scans or removes malware from the phone; Google Play Protect is the device-level protection surface.

## 10. Architecture and maintainability

The current Android application uses native Java screens, a restricted WebView authentication bridge, SQLite-backed encrypted offline storage, a dedicated network client and WorkManager. This is a meaningful native foundation.

For the next major engineering phase, split the large activity/view classes into clear UI, domain and data responsibilities. Introduce repositories as the single source of truth, typed request/response models, testable business use cases and observable UI state. Migrate modules incrementally to the current recommended Android UI toolkit rather than rewriting every screen at once. Preserve API contracts, local database migrations and working offline records during every refactor.

## 11. Performance and accessibility acceptance

- Cold start should show a responsive screen or progress indicator promptly.
- Avoid network calls on the main thread. Paginate or incrementally load long lists.
- No data loss on rotation, process recreation, backgrounding or temporary network loss.
- Handle slow/unstable connectivity, HTTP 401, 403, 409, 429 and 5xx distinctly.
- Support small screens and large text without clipping primary actions.
- All interactive controls need meaningful accessibility labels and adequate touch targets.
- Verify dark/light system behaviour and system bar/inset handling before release.

## 12. Release and Play Store readiness

Current baseline: minSdk 24, targetSdk 36, version 1.4.3 / versionCode 35. The recent CI build verifies the debug APK, compiles a release APK and runs Android lint, unit/emulator tests, dependency scanning, MobSF analysis and ClamAV scanning.

Still required for a public Play Store release:
1. Create and securely store the production upload keystore; keep passwords in protected CI secrets.
2. Configure a signed release build and produce the Android App Bundle (.aab). Do not publish the debug APK.
3. Verify application ID, versionCode increment, release non-debuggable status, signing certificate and bundle integrity.
4. Test the signed release in Play Console internal testing on real devices.
5. Complete store listing, screenshots, app icon, feature graphic, privacy policy, Data safety and content declarations.
6. Roll out gradually and monitor crashes, ANRs, sync failures and feedback.

Google Play requires new apps and app updates to target Android 16 (API 36) or higher from 31 August 2026. Keep the target API current and re-run compatibility tests before each release.

## 13. Release acceptance checklist

- [ ] Owner and employee accounts see only their assigned modules.
- [ ] Customer, product, invoice, payment, expense and stock workflows pass online and offline tests.
- [ ] Supplier online-only operations are clearly labelled; no fake offline success.
- [ ] No duplicate or missing transactions after retry or app restart.
- [ ] Invoice totals, stock balances, customer ledgers and supplier payables reconcile with Official.
- [ ] Search, filters, detail pages and report exports pass role/permission tests.
- [ ] Notifications respect preferences and do not reveal sensitive details on lock screens.
- [ ] Large text, TalkBack, landscape, tablet and low-end-device checks pass.
- [ ] Security, privacy, performance, crash and ANR checks pass.
- [ ] Signed AAB and signing identity are verified before Play Store rollout.

**Working principle:** Data accuracy and permission enforcement take priority over adding more visual features. Every feature must be testable, recoverable and clear about whether its data is local or confirmed by PRIME TRADE Official.


## 14. Financial proof and Owner-controlled cash-memo tax

- Cash memos include a server-calculated, fixed POS Tax configured by the workspace Owner. The current default is PKR 1.00; the Owner can change or disable it. Client-provided POS Tax values are not trusted.
- Cash payments may be posted without evidence; all non-cash customer payments must have an uploaded original bank/wallet receipt before the transaction commits.
- The amount received while creating a cash memo is subject to the same online-payment receipt rule.
- Supplier purchase bills require an attached original source invoice. A non-cash supplier payment—whether paid at purchase time or later—requires its own payment receipt, separate from the supplier's bill.
- Non-cash expenses require original receipt evidence; cash expenses do not.
- Evidence is stored in private Official file storage, validated by file signature, bounded to PDF/JPEG/PNG/WebP and 6 MB, linked to the business record and retained in the Owner archive as metadata. Original storage keys must never be exposed to client or Owner archive APIs.
- Legacy entries are not backfilled with fake proof. New proof requirements are enforced by the Official backend, not only the user interface.

