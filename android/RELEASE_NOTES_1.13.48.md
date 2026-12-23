# PRIME TRADE Android 1.13.48

- Added native Messenger voice-note recording with a clear microphone-use disclosure and Android permission prompt shown only after the employee taps the microphone button.
- Recording is foreground-only, limited to 120 seconds and 8 MB, and is cancelled without sending if the app leaves the foreground.
- Voice notes use AAC in an MP4/M4A container and upload through Official's shared `/api/chat?action=send_voice` endpoint using the authenticated employee session.
- Web App and Android therefore use the same private voice-note messages and authenticated audio stream; image, PDF, Office and document picker features remain.
- Added Ludo Arena to the Official Web Game Zone with 1v1, three-player, four-player and human-vs-computer modes. The Web App and Android's official Game Zone WebView share the same frontend and match backend.
- CI continues to reject camera, broad storage, contacts, SMS, phone, overlay and background-location permissions. Only user-initiated Messenger microphone access is newly allowed and required.
- Android API 36 / JDK 17 CI must pass lint, unit tests, emulator smoke tests, dependency/security scans, APK signature/permissions checks and release packaging.
- Real two-account device testing for friend invitations, Ludo matchmaking and voice-note playback remains required after installation.
