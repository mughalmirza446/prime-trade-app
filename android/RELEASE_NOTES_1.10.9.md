# PRIME TRADE Official Android 1.10.9

## Blueprint rank and access workflow
- Adds the native Rank Requests & Recommendations page to the dashboard and module navigation.
- Loads role-derived rank, score and allowed history from the authenticated Official API.
- Employees can submit an Owner-reviewed request for a higher employee rank; a request by itself never changes rank or access.
- Main Branch Admin can recommend eligible employees in the same branch for Deputy Admin or Senior Operations Executive.
- Owner's Assistant can submit Deputy/Senior appointment requests and review a selected read-only notification feed; it cannot approve, reject or change business records.
- Main Admin, Deputy Admin and Owner's Assistant can request scoped permission changes for eligible subordinate employees. Permission-only approvals keep the existing employee rank, branch, department and access expiry unchanged.
- Each permission choice is limited by the target employee's current rank and Department ceiling. The Official server repeats identity, branch, role and Owner-confirmation checks.
- The native app receives separate server-returned eligible employee lists for rank recommendations and permission changes; no local list can expand a user's permitted scope.
- Final rank and permission decisions are made only in the private Owner Control System after fresh step-up verification. Approval revokes existing Web and Android sessions; new access takes effect after the next sign-in.
- Web and Android use the same authenticated Official API. Game Zone remains isolated from business ranks and request workflows.

## Verification
- Unit tests cover all eight employee ranks, the separate Game Zone profile, Reports gating, request visibility, department ceilings and the rule that rank/request visibility does not grant extra business modules.
- The release is installable only after the current CI workflow passes emulator smoke tests, OSV dependency scan, MobSF, Android Lint/Unit Tests, ClamAV and APK integrity/security verification.

**Version:** 1.10.9 · **Version Code:** 75.
