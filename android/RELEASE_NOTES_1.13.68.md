# PRIME TRADE Android 1.13.68

## Messenger parity and navigation upgrade

- Added an unread-message count badge to the native bottom Messages navigation item.
- The unread badge refreshes while the signed-in app is in the foreground, refreshes when the app resumes, caps the displayed count at 99+, and pauses its own polling when the host app is paused.
- Added a native emoji and quick-sticker picker to the employee Messenger composer, including quick captions such as congratulations, thank-you, great work and let's go.
- Preserved the existing native private employee Messenger: one-to-one chats, team groups, search, unread-only filter, message replies, reactions, edit/delete, file and PDF sharing, private attachment previews, native voice recording, and private voice playback.
- The native unread count uses the same authenticated Official Messenger conversation endpoint as the web app; it does not create a second mobile message store.
- Owner Control and Official Web App Messenger now use the same employee conversation service, including signed Owner access to realtime updates, uploads and private media streams.

## Security and compatibility

- Owner-to-Official Messenger requests remain signed with the configured HMAC secret and require the Owner's verified session.
- File and voice media remain private to active conversation participants and are streamed through authenticated routes.
- Voice recording remains foreground-only and requires microphone permission only after the user starts recording.
- No background location, precise location, contacts, SMS, package installer or broad storage permissions were added.
- The update uses the existing Android libraries and current app architecture; no paid SDK or subscription was introduced.
- Android release signing and publication still depend on the existing production signing secrets in GitHub Actions.
