# PRIME TRADE Android 1.10.32

Version code: 98

## Online Friendly Arena
- Added direct Quick Match and Ranked Match controls to the native Android arena.
- Both modes use the same authenticated PRIME TRADE matchmaking service as the Official Web Game Zone.
- Waiting searches show a clear state and can be cancelled; private invitation rooms remain available separately.
- Room and move state continues to be validated by the server.

## Network recovery and data use
- Added Android validated-network monitoring. The arena pauses polling when internet is lost and refreshes the current room when validated internet returns.
- Polling uses a more conservative cadence on mobile networks and bounded backoff after errors.
- Network callbacks are released when the arena view is removed.

## Device and offline behaviour
- Single-player games remain locally playable without internet. Live remote matchmaking, rooms, chat and tournaments require an internet connection.
- The quick/ranked controls are disabled until the device has validated connectivity.

## Validation
- The instrumentation smoke test now checks that Android Quick Match and Ranked Match controls render.
- The release must pass Android lint, unit tests, emulator smoke tests, APK integrity and security checks.
- Physical testing on 1 GB and 2 GB RAM handsets and real mobile/Wi-Fi network transitions remains necessary; emulator success is not a substitute for those checks.
