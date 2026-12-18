# PRIME TRADE Android 1.13.2 — Shared Queue Matching & Recovery

## Online Arena matchmaking
- Quick Match and Ranked Match retry the shared server queue while waiting, with a throttled request cadence.
- The native Android app now joins the same waiting queue as PRIME TRADE Official on PC and mobile.
- Repeated retries reuse the existing waiting room instead of creating duplicate rooms.
- The server deterministically matches the older compatible queue first so near-simultaneous searches converge on one shared match.

## Reconnection and match safety
- Unfinished active matches restore from the server ledger after reconnect or a new device sign-in.
- Back navigation remains protected during a waiting or active match; a participant must cancel or finish the match first.
- Active matches have a two-hour reconnection grace measured from the last saved move. Expiry preserves the move history and does not assign a winner.
- A device may screen-lock or disconnect temporarily; reconnecting within the grace period restores the saved board and whose turn it is.

## Validation
- Android source tests cover exit protection and throttled matchmaking retry rules.
- The workflow must pass lint, unit tests, emulator smoke tests, APK integrity checks, malware scan, signing and GitHub release publication.
- Real two-account PC-to-Android gameplay remains a required manual acceptance check; CI/emulator success alone does not claim that cross-device live play was manually tested.
