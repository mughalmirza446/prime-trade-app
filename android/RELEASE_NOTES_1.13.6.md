# PRIME TRADE Official Android 1.13.6

**Release focus:** PRIME ARCADE adaptive ultra rendering  
**Date:** 19 December 2026

## Game Zone improvements
- Premium chess move animations now adapt to the device's actual display refresh rate: 60Hz, 90Hz and up to 120Hz.
- High-tier arcade ambient effects target 60 FPS; balanced devices use a 30 FPS ambient budget and low-RAM devices retain a lighter 15 FPS budget.
- Premium arcade backdrops use a richer 64-particle star field, denser perspective grids and more detailed walnut inlay.
- Mid-range devices receive a moderate detail increase; low-RAM devices keep conservative rendering budgets to protect responsiveness and battery life.
- The app does not force a higher display refresh mode. It uses the refresh rate already active on the device.

## Compatibility and safety
- Game rules, player identity, business permissions, offline business records and Game Memory data formats are unchanged.
- Reduced-motion preferences remain respected.
- Android minimum and target SDK levels remain unchanged.

**Validation:** Android lint, unit tests, emulator smoke tests, release compilation, security scans, malware scan, APK integrity/signature checks and signed-release publication are required in CI before this version is considered complete.
