# PRIME TRADE Android 1.13.46

- Added a dedicated, hardware-accelerated Official Game Zone WebView inside the Android APK so Game Zone loads the same live production frontend as the Official Web App.
- The APK now shares the exact Game Zone interface, current game catalogue, 3D/WebGL visuals, multiplayer pages, tournaments, analytics, Player ID community and cloud progress instead of maintaining a separate visual fork for the online experience.
- Replaced the native PTG-only Friends Chat shortcut with the Official Web Game Zone community shortcut. Friend invitations, requests, accept/reject actions and private gaming groups now use the same PT-XXXXXXXX Player ID and server records as the Web App.
- Kept native offline game screens available as a fallback; business workspaces, employee Messenger, financial records and role permissions remain native.
- Security: same-origin HTTPS navigation only, TLS failures are rejected, no JavaScript bridge, no file/content access, pop-ups/external navigation blocked, media/geolocation permission requests denied, and no new Android permission.
- Added unit tests for trusted Game Zone origin allowlisting and blocked lookalike, HTTP, user-info and nonstandard-port URLs.
- CI must pass Android lint, unit tests, emulator security smoke tests, dependency and APK security scans, signing checks and release packaging. A real-device session test and friend request/accept test across two separate player accounts remains required.
