# PRIME TRADE Android 1.13.45

- Native employee Messenger now supports authenticated file picking and upload directly from Android Documents, Photos, and supported media providers.
- Attachment uploads use the signed-in PRIME TRADE session, multipart transfer, a 10 MB client limit, server-side byte-signature validation, and the existing private conversation-membership checks.
- Native chat bubbles now expose private attachment open/download and voice-note playback actions through authenticated same-origin streaming and the app-scoped FileProvider cache.
- Added message reply, reaction, edit (server-enforced 15-minute window), and delete actions, including group-admin moderation where permitted by the Official server.
- Kept the existing role/permission model, offline financial queue, games, and original verified PRIME TRADE branding unchanged.
- Build verification is performed by the Android API 36 / JDK 17 CI workflow; real-device file-picker, file-open and cross-account verification remains necessary before public release.
