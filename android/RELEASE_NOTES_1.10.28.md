# PRIME TRADE Android 1.10.28

Version code: 94

## Performance and animation refinement
- Game emblems now animate only when a useful portion of the card is visible in the scrolling Game Zone. Off-screen emblems stop their ambient animator and resume when scrolled into view.
- The arcade lobby's perspective prism reuses its projection, depth-order and face buffers rather than allocating new geometry arrays on every rendered frame.
- Removed an unused local reference from the chess piece renderer without changing chess rules or move animation.
- All existing game logic, offline records, authorization and reduced-motion settings remain unchanged.

## Validation
- This refinement is intended to reduce background drawing and per-frame garbage collection on lower-memory devices.
- Android Lint, unit tests, emulator security/game smoke tests, APK compilation and real-device frame-rate review must pass before release.
