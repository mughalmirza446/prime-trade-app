# PRIME TRADE Official Android 1.10.4

## Dashboard and performance
- Refresh staff identity in-place without rebuilding the dashboard or jumping the current screen.
- Keep full cached business rows for totals, while choosing only the three newest recent rows in a bounded top-N pass instead of fully sorting every dashboard list.
- Upgrade dashboard quick actions and module tiles with stronger visual hierarchy, color accents, tactile ripples, and clearer touch targets.

## Game Zone visual and speed improvements
- Unify the premium arcade control palette and tap feedback across the native games.
- Pace decorative ambient redraws at a device-friendly 30 FPS; game input, board updates, chess AI work and gameplay timers remain independent.
- Make the existing Reduced Motion preference stop decorative ambient animation across the arcade.
- Make Prime Snake obey the global Haptic touch feedback preference for turns, score events and level changes.

## Security continuity
- The public GitHub/sideload APK continues to declare no location permission.
- No distribution requests REQUEST_INSTALL_PACKAGES; updates continue through the verified official release page and Android's installer confirmation.
