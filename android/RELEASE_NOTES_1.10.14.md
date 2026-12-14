# PRIME TRADE Official Android 1.10.14

## Ultra Pro visual and Game Zone release
- Refined the native workspace dashboard, KPI cards, game entry panel, game artwork sizing and primary play targets.
- Harmonized Native Chess 360's 3D arena with the Web Chess palette: ivory, deep teal, emerald and gold. The native and browser implementations retain their own chess engines while sharing the same 35-level rank names and presentation.
- Native Game Zone includes six games: Prime Snake, Block Puzzle, Sort Puzzle, Word Connect, Chess 360° and Tap Rush Reflex.
- Tap Rush Reflex includes five randomized rounds, early-tap penalties, average reaction time and device-local best score.
- The Dashboard's game count and accessibility description both identify six native games.

## Game Zone access and security
- Corrected the Tap Rush route in the central native access policy and module mapping.
- Added automated policy tests proving that Owner Assistant, Admin, Deputy Admin, Senior Operations Executive, Department Supervisor, Staff, Warehouse, Applicants and Game Zone-only accounts can open the eligible Tap Rush/Game Zone route without granting business-module access.
- Existing business-module permission ceilings, Owner approval, server-side checks, private login and encrypted offline storage remain in place.

## Build and verification
- Version name: 1.10.14
- Version code: 80
- Sideload and Google Play variants are tested and built separately by the Android CI workflow.
- Signed release artifacts and public release publication require the configured production signing key.
