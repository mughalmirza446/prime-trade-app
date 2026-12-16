# PRIME TRADE Android 1.10.31

Version code: 97

## Consistent premium graphics on every supported phone
- All device tiers render the same arcade palette, board materials, 3D-like tile depth, piece finish, perspective floor, atmospheric lights and ambient accents.
- RAM classification no longer selects a visibly simplified board or disables the premium ambient treatment.
- Movement duration and animation cadence are kept consistent; device hardware may naturally miss frames under load, but the app does not deliberately slow game moves on entry-level phones.

## Rendering efficiency
- The chess board's expensive, unchanging wood/ivory surface is cached at the view's native pixel size. Selected squares, legal-move highlights, pieces and moving-piece animation remain live.
- Chess tile geometry and depth order are reused between frames rather than rebuilt and sorted for every animation frame.
- If a low-memory device cannot allocate the board cache, the game safely falls back to direct Canvas drawing rather than crashing or repeatedly attempting the same allocation.

## Responsive layout
- Online Friendly Arena, Chess Pro and the other native board games measure the actual available viewport and re-size their boards for the phone's width and height.
- Snake reserves more of a compact screen for its direction pad and game controls.
- Layout trackers re-apply board sizing when the containing viewport changes, including rotation or resizable windows.

## Validation
- Android lint, unit tests, emulator navigation/game smoke tests, APK integrity, malware scanning and signed APK output must all pass before release.
- Real 1 GB and 2 GB phone testing remains required to confirm frame-rate and memory behaviour outside the emulator.
