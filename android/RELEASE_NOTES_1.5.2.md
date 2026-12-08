# PRIME TRADE Android 1.5.2

- Settings → Check for updates now performs a forced live check and automatically starts downloading when a newer, official signed release is available.
- If a background update check is already running, an explicit user check is queued instead of being silently ignored.
- The updater requires a matching package ID, a higher version code, a trusted GitHub release APK, a published SHA-256 checksum and the same APK signing certificate as the installed app.
- Download progress is shown by Android Download Manager. After verification, Android still asks the user to confirm installation.
- Production OTA releases are published only when the stable release keystore is configured in GitHub Actions.
- Preserved PRIME TRADE POS logic, payment proof rules, App ID, offline queue, session reporting and Owner-selected permissions.
