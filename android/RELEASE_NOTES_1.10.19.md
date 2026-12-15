# PRIME TRADE Official Android 1.10.19

## Game Zone permission correction
- Fixed the access-policy mismatch that hid newer Game Zone routes behind the generic “Owner granted mismatch permission” message.
- All native Game Zone game routes now use one dedicated game-page rule for Owner Assistant, Admin, Deputy Admin, Senior Operations Executive, Department Supervisor, Staff, Warehouse and Game Zone-only accounts.
- This change does not grant Customers, Invoices, Cash Menu, Payments, Expenses, Products, Warehouse records, business reports or security administration. Those remain separately permission-gated.
- Added unit coverage for all 15 game destinations across employee ranks, applicants and Game Zone-only accounts.

## Chess Pro — straight 90-degree top-down table
- Changed the chess camera from a diagonal 35-degree yaw / 37-degree tilt to a straight overhead 90-degree view.
- Board rows and columns now align horizontally and vertically with the phone screen; the table is no longer shown as a skewed diamond / angled trapezoid.
- Kept raised 3D-rendered pieces, sculpted silhouettes, metallic pedestals, contact shadows, highlights, legal-move markers, move rules, AI ranks, pinch zoom and static board flip.
- Updated the visible game accessibility description and in-game HUD to identify the 90-degree top-down table.

## Build and verification
- Version name: 1.10.19
- Version code: 85
- CI must pass Android unit tests, emulator navigation and gameplay smoke tests, dependency and mobile security scans, malware scanning, APK integrity and signed release publication before this build is treated as ready.
