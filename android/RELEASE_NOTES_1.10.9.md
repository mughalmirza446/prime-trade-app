# PRIME TRADE Official Android 1.10.9

## Rank Requests & Recommendations
- Added the native Rank Requests & Recommendations page to Android navigation and the dashboard module grid.
- Employee promotion requests, Main Branch Admin rank recommendations, and Owner Assistant appointment requests use the same authenticated PRIME TRADE Official API as the Web App.
- Added a native Permission Change Request form for Main Admin, Deputy Admin and Owner's Assistant. It displays only eligible subordinate accounts, reads the saved rank/department, and filters modules through the native rank ceiling.
- Recommendation and permission-change target lists are separate. Main Admin recommendation choices are restricted to Deputy Admin and Senior Operations Executive.
- Requests never grant access on submission. The protected Owner makes the final decision in private Owner Control.
- Game Zone remains isolated from all business rank and permission workflows.

## Security & verification
- Added Unit Tests proving that permission requests cannot exceed the target employee's existing rank or department ceiling.
- CI must pass OSV, MobSF, Android Lint/Unit Tests, emulator security smoke tests, ClamAV malware scan, and signed APK integrity checks before release.
- Version: 1.10.9 / Version Code 75.
