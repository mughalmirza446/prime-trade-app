# PRIME TRADE Android 1.5.1

- Added a permanent, role-neutral PRIME TRADE App ID in the format `PTA-########`.
- The App ID is allocated when a verified account first starts its access request and is preserved when the Owner approves the account.
- Removed Staff / Owner role labels from the Android identity card and profile identity area; the Owner's security controls remain server-enforced.
- Renamed the Products & Stock navigation entry to **Menu Editor** without changing product, inventory, barcode or POS data keys.
- Owner-selected modules are independently enforced by the Official server. Owner, branch, settings and permanent-deletion restrictions remain protected.
- Preserved the native navigation state, profile-photo caching, Android login audit, offline queue and existing POS/payment proof rules.
- Debug validation package: `com.primetrade.official.v151` (versionCode 43, versionName 1.5.1-test); this is a separate test install and does not overwrite the earlier debug package.
