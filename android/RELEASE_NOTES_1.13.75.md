# PRIME TRADE Android 1.13.75

## Owner Control central monitoring and recovery
- Added bounded recovery for the signed WebView bridge after main-frame network/service failures and renderer exits, including recovery while an already verified native business session is active.
- Added limited retry for read-only Official API requests only. Financial and business writes are not blindly replayed, so a bill or payment cannot be duplicated by an automatic retry.
- Stores only a minimal crash-class marker and timestamp when the process exits unexpectedly; the next authenticated, verified business session reports the sanitized signal to Official.
- Offline sync retains a recovery-pending marker across transient network/server failures and reports recovery after the saved work successfully syncs.

## Security and privacy
- Client health telemetry is sent through the authenticated Official endpoint and stored in the existing append-only audit sequence.
- Telemetry excludes raw stack traces, tokens, cookies, customer data, private messages and GPS coordinates.
- Game Zone-only accounts may submit limited technical health events without gaining employee attendance or business-data access.
- Existing role/permission enforcement, biometric verification, Game Zone and Messenger flows remain in place.

## Compatibility
- Uses the existing Official API and Owner-signed control plane; no additional employee database or background GPS collection is introduced.
- Preserves the existing Official Web shared business-data workflow and the private Owner Control System.
