# PRIME TRADE Android 1.10.33

Version code: 99

## Native Tournament Hub
- Added a Tournament Hub entry directly inside the Android Online Friendly Arena.
- Players can create single-elimination tournaments, join by invitation code, review participants and follow each round.
- Tournament organisers can start brackets and confirm each current-round pairing; BYE players advance automatically and the final champion is recorded by the shared server.
- APK and Official Web App use the same authenticated tournament API and bracket state.

## Multiplayer and recovery
- Quick Match and Ranked Match remain available beside private invitation rooms.
- Validated Android network monitoring pauses online polling while offline and restores the current room after internet returns.
- Tournament actions remain server-authorised; the app does not invent or locally trust winner results.

## Validation
- Instrumentation tests now verify the Quick Match, Ranked Match and native Tournament Hub controls render.
- Lint, unit tests, emulator smoke tests, security scans and signed APK integrity checks must pass before release.
- Tournament score verification remains organiser-confirmed unless a pairing is explicitly linked to a server-validated match result.
- Physical 1 GB / 2 GB RAM and real mobile-network transition tests are still required.
