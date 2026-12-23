# PRIME TRADE Android 1.13.50

- The Android Ludo Arena tile now opens the exact Official Game Zone Ludo overlay, rather than the older native 3–4 player-only fallback screen.
- Android and Web therefore use the same Ludo interface, 1v1 / 3-player / 4-player room modes, PRIME TRADE AI difficulty, private room codes, server dice, turns, captures and verified results.
- The native Ludo renderer remains in the APK as a compatibility fallback; the primary Ludo entry now uses the canonical Official Web Game Zone in the existing same-origin WebView.
- Messenger native image, PDF and document upload plus foreground voice recording continue to use the same authenticated Official chat API as the Web App.
- No additional Android permissions were added for the Ludo launch; same-origin HTTPS navigation, TLS rejection and the no-JavaScript-bridge security boundary remain in force.
