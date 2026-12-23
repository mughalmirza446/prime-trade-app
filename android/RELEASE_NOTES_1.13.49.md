# PRIME TRADE Android 1.13.49

- Fixes the Messenger voice-record button state when a recording is cancelled because the app leaves the foreground; the control is re-enabled when the user returns.
- Native voice-note recording is foreground-only, limited to 120 seconds and 8 MB, with a microphone-use disclosure and Android runtime permission prompt only after the employee taps the voice button.
- Recorded AAC audio is sent through Official's shared `/api/chat?action=send_voice` endpoint using the authenticated employee session.
- Ludo Arena is served by the same Official Game Zone frontend and match backend on Web App and Android, with 1v1, 3-player, 4-player and PRIME TRADE AI modes.
