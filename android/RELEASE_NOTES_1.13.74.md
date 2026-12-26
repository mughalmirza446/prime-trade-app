# PRIME TRADE Android 1.13.74

## Owner-controlled system health and recovery
- Added bounded Android WebView recovery for main-frame network/service errors and renderer exits; the trusted Official bridge is rebuilt without changing business records.
- Added bounded retries for read-only GET requests only. Financial/business POST requests are never blindly replayed, preventing duplicate bills and payments.
- Added a minimal process-crash marker that is sent after the next authenticated, verified business session; no crash stack, cookies, tokens or customer data are stored in the marker.
- Offline sync now retains a recovery-pending marker when transient network/server failures occur and reports successful recovery to the signed Official health ledger after sync succeeds.

## Security and privacy
- Client health signals use the authenticated Official API and are sanitized before storage.
- Game Zone-only sessions may report technical health without gaining business-data access or employee attendance.
- Recovery telemetry is retained for 90 days; employee attendance, financial records, access approvals and security decisions are not part of that telemetry cleanup.
- Web/API retry behavior remains conservative: only safe reads retry automatically; transaction writes require an explicit server acknowledgement or idempotency protection.

## Compatibility
- Preserves the existing Official Web shared data and permission enforcement model.
- Owner Control remains private and receives health signals through the signed Official connection.
- Existing Game Zone, Messenger, inventory and POS features are preserved.
