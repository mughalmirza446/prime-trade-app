# PRIME TRADE Official Android 1.10.1

- Adds one-time disclosed GPS verification on native email sign-in and after each fingerprint / device screen-lock re-verification.
- Uses foreground-only FINE / COARSE location permission; does not request background location.
- Connects the trusted Android WebView bridge to the Official login-location endpoint and Owner Control private location map.
- Requires a fresh location before native biometric unlock completes; denial, timeout or unavailable GPS keeps an already locked session locked.
- Upgrades native Chess to an offline computer opponent with 35 numbered levels and seven progressive ranks.
- Adds alpha-beta chess search with increasing difficulty, turn-aware undo, smooth camera-seat flips and lower touch-drag rotation sensitivity.
- Refines the native Staunton-inspired ivory / ebony chess-piece finish.
- Enlarges Snake directional controls for compact, standard and large phones while retaining automatic board/control scaling and the 20-level speed progression.
- Preserves the existing package ID com.primetrade.official, encrypted offline store, native workspace, business access controls and in-app update flow.

## Privacy
Location is requested only when the user signs in or completes an explicit biometric / screen-lock verification. No background-location permission or continuous location watcher is included. The user can turn Location Services off after a successful verification; the next verification requires a fresh point.
