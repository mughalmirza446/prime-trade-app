# PRIME TRADE Official Android 1.13.77

## Premium Central-Emblem Round Seal

- Replaces the incorrect full-logo-in-a-circle treatment with a premium round business seal built from only the central shield, rising bars and arrow emblem in the official PRIME TRADE logo.
- The rectangular logo, full wordmark and TRUST & QUANTITY line are not reproduced inside the seal.
- Uses the same transparent 640 × 640 premium round-seal PNG as the Official Web App and private Owner Control.
- Prints the round seal automatically in the issuer/Owner signature area on A4, A5 and A6 invoice PDFs and 80 mm, 58 mm compact and 58 mm ultra-compact thermal receipts.
- Places a clear handwritten-signature guide across the seal so the bill creator can physically sign over the pre-printed mark.
- Gradle downloads and SHA-256 verifies the canonical asset from the Official Web App before Android packaging; mismatched or unavailable branding fails the build instead of silently using a different stamp.

## Resource & Recovery Guard

- Retains the native Resource & Recovery Guard panel in Settings.
- Shows local encrypted API-cache count, local row count, outbox waiting/failed/quarantined counts, local database footprint and last successful cache refresh.
- Keeps the user-initiated SQLite quick-check read-only. It does not sync, retry, rewrite or delete business records.
- Reuses the existing encrypted OfflineStore and Android Keystore AES-GCM protection.
- No new Android permissions or network telemetry.

## Safety

- Existing pending invoice/payment outbox and server-acknowledgement semantics are unchanged.
- Corrupt local records remain quarantined for review; app storage must not be cleared as a recovery shortcut.
- Diagnostics show local counts only. They do not transmit customers, invoices, payments, messages, credentials, device identifiers or GPS data.
