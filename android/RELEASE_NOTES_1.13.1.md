# PRIME TRADE Android 1.13.1 — Live Match Recovery & Cross-Device Arena

## Online Arena reliability
- Restore the signed-in player's unfinished waiting/active match from the shared server ledger when the Arena is opened or the network returns.
- Resume the same match on another Android device, browser, or PC using the same approved PRIME TRADE account.
- Keep an active chess/checkers/connect-four/tic-tac-toe match protected from system Back and the Arena Back button until it is cancelled or completed.
- Add an explicit participant-level Cancel Match action; cancellation preserves move history and does not record a winner or ranking loss.
- Allow either player to resign at any time, not only on their own turn.
- Keep the display awake while a live match is active.

## Screen lifecycle
- Stop rebuilding the native workspace automatically on Activity resume. Screen-off, lock overlay, and normal foreground return no longer throw away the Online Arena view state.
- If Android recreates the Arena, fetch the current match from the server rather than starting an empty room.

## Validation gate
- Run lint, unit tests, Android emulator smoke tests, APK build, integrity checks, malware scan, signing, and release publication before treating this version as released.
- Real two-account device-to-PC and device-to-device gameplay still requires a live manual match test after installation.
