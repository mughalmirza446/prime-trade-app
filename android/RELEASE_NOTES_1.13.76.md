# PRIME TRADE Official Android 1.13.76

## Resource & Recovery Guard

- Added a native Resource & Recovery Guard panel to Settings.
- Shows local encrypted API-cache count, local row count, outbox waiting/failed/quarantined counts, local database footprint and last successful cache refresh.
- Added an Owner/user-initiated SQLite quick-check. The check does not sync, retry, rewrite or delete business records.
- Reuses the existing encrypted OfflineStore and Android Keystore AES-GCM protection.
- No new Android permissions or network telemetry.


## Official Brand Stamp & Professional Printing

- Uses the exact checksum-verified original PRIME TRADE logo inside the shared green-and-gold official stamp artwork.
- Adds the official stamp to native A4, A5 and A6 invoice PDFs and to 80 mm, 58 mm compact and 58 mm ultra-compact thermal receipts.
- Adds an issuer signature line across the lower area of the stamp so the bill can be manually signed.
- Adds a non-destructive local SQLite integrity and storage-footprint check in Settings.
- Android CI validates that the canonical stamp embeds the exact original logo bytes before building.

## Safety

- Existing pending invoice/payment outbox and server-acknowledgement semantics are unchanged.
- Corrupt local records remain quarantined for review; app storage must not be cleared as a recovery shortcut.
- The diagnostics panel shows local counts only. It does not transmit customers, invoices, payments, messages, credentials, device identifiers or GPS data.
