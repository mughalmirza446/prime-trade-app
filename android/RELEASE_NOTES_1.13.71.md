# PRIME TRADE Android 1.13.71

## Ludo crash-resilience and regression coverage

- Hardened Native Ludo network callbacks so every response is delivered through the Android main-thread boundary before changing views.
- Added safe handling around transport failures and UI render callbacks.
- Added Ludo board guards for zero-size drawing and unexpected player-seat data.
- Reduced separate hardware-layer allocation on LOW and BALANCED devices; retained the existing richer renderer for HIGH / ULTRA / MAX profiles.
- Added a low-memory fallback at the Ludo screen boundary so a graphics allocation failure does not intentionally close the wider PRIME TRADE workspace.
- Added emulator smoke coverage for the actual Online Arena Ludo launch button, Offline Quick Play, native 15×15 board creation and the Dice action.

## Graphics and colour refinements

- Updated Ludo pawns to brighter ruby, emerald, amber and cobalt jewel tones.
- Refined the Ludo board with deeper felt, brighter track tiles, a gold inner rim, glossy home zones and clearer safe-square markers.
- Enhanced shared enamel / glass surface reflections, accent lighting and contrast across native game cards, panels and statistics.
- Kept LOW / BALANCED devices on a reduced animation budget while preserving the same game artwork, colours and rules.

## Compatibility

- No new Android permissions, external game engines, paid SDKs, subscriptions or external game services were added.
- Existing offline play, server-validated private tables, match rules, player records and cloud progress remain unchanged.
