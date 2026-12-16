# PRIME TRADE Android 1.10.30

Version code: 96

## Entry-level device rendering
- The device performance tier is explicitly configured for Online Friendly Arena as well as solo games, so 1–2 GB RAM phones no longer accidentally use the default high-quality renderer.
- Low-RAM chess/checkers boards use lightweight inlay surfaces and piece materials without per-square gradients, clip paths, or heavy shadow effects.
- Low-RAM arcade tiles, discs, crystal blocks and wood frames use simpler layered fills while retaining depth, contrast and a premium board appearance.
- Chess piece movement redraws are paced to the device tier: about 30 FPS on low-RAM, 40 FPS on balanced devices and up to 60 FPS on high-end devices.
- Low-RAM piece movement duration is kept in a smooth 200–240 ms range; balanced devices use 260–310 ms.

## Network and gameplay
- Server-authoritative online match rules, owner access checks, offline solo-game rules and match data remain unchanged.
- This update reduces local rendering cost; it does not claim to remove server or weak-network latency.

## Validation
- Android lint, unit tests, emulator game/navigation smoke tests, APK build and a real 1 GB / 2 GB RAM device test are required before release.
