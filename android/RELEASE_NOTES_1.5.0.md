# PRIME TRADE Android 1.5.0

Version code: 42

## Navigation
- Keep the native workspace section and Activity navigation state synchronized.
- Preserve the selected Customer, Settings, Profile, invoice, and other section during sync and app resume.

## Profile photo
- Use the same saved employee photo in the dashboard identity card and Profile screen.
- Refresh the signed photo URL from the Official profile endpoint when the dashboard opens.
- Preserve the last confirmed avatar URL if another profile-cache refresh omits that optional field.
- Follow a limited number of HTTPS object-storage redirects when loading the image; do not forward authentication cookies or session tokens to the image host.

## Android APK login reporting
- Record Android APK sessions separately from browser attendance.
- Include employee identity, app version/build, Android version, device model label, login time, heartbeat, and sign-out state.
- Use a random per-session reference and a SHA-256 hash of a locally generated installation reference; do not transmit hardware serials, passwords, cookies, or authentication tokens as analytics.
- Send a heartbeat every 45 seconds while the Android workspace is active.

## Compatibility and business rules
- Preserve the existing PRIME TRADE package identity, permissions, Owner/employee role checks, POS Tax and online payment-proof rules.
- No business or financial records are changed by this upgrade.
