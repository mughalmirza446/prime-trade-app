# PRIME TRADE Android 1.13.47

- Corrected predictive-back handling in the Official Game Zone Activity by using AndroidX OnBackPressedDispatcher for Android 16 / API 36 compatibility.
- Kept the exact same-origin Official Game Zone frontend inside the APK, including the Web Game Zone's current game UI, 3D/WebGL scenes, multiplayer, PT Player ID community, private groups, tournaments, analytics and cloud progress.
- Improved the connection-error overlay so it remains visible above the WebView, and explicitly disabled third-party cookies in the dedicated Game Zone WebView.
- Top-level navigation remains exact-origin HTTPS only; TLS failures, external pages, pop-ups, media/geolocation permission requests, file/content access and JS-to-native bridge access remain blocked.
- The native offline game fallback and native business workspace remain available.
- Android API 36 / JDK 17 CI must pass lint, unit tests, emulator smoke tests, dependency/security scans, APK signature/permissions checks and release packaging.
- A real-device sign-in plus friend request/accept test between two separate accounts is still required after installation.
