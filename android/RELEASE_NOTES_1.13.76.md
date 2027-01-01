# PRIME TRADE Official Android 1.13.76

## Resource & Recovery Guard

- Added a native Resource & Recovery Guard panel to Settings.
- Shows local encrypted API-cache count, local row count, outbox waiting/failed/quarantined counts, local database footprint and last successful cache refresh.
- Added an Owner/user-initiated SQLite quick-check. The check does not sync, retry, rewrite or delete business records.
- Reuses the existing encrypted OfflineStore and Android Keystore AES-GCM protection.
- No new Android permissions or network telemetry.

## Safety

- Existing pending invoice/payment outbox and server-acknowledgement semantics are unchanged.
- Corrupt local records remain quarantined for review; app storage must not be cleared as a recovery shortcut.
- The diagnostics panel shows local counts only. It does not transmit customers, invoices, payments, messages, credentials, device identifiers or GPS data.
