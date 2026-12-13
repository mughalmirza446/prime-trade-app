# PRIME TRADE Official Android 1.10.7

## Blueprint Access Hierarchy
- Replaced the temporary five-label rank scheme with the eight employee levels listed in the supplied Blueprint, LEVEL 0 through LEVEL 7.
- The Owner's Assistant is identified as an oversight role; Main Branch Admin, Deputy Admin, Senior Operations Executive, Department Supervisor, Staff, and Warehouse Operator display their exact Blueprint titles and level scores.
- Game Zone Player remains a separate non-employee profile, not an employee rank.
- Native rank badges are derived from the trusted Official profile role. Rank scores and labels never grant permissions.
- Native module visibility now also respects the role ceiling and the assigned department for Department Supervisors. The Official server remains authoritative for branch scope, individual permissions, amount limits, approvals, record mutation and session revocation.

## Verification
- Expanded Java unit tests cover all eight level labels/scores, Game Only separation, read-only Owner's Assistant, role ceilings, department-scoped Supervisor access, Warehouse limits, and fail-closed unknown roles.
- Android build 1.10.7 / version code 73 must pass the complete security workflow before it is treated as a release.
