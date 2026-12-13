# PRIME TRADE Official Android 1.10.6

## Server-derived operational ranks
- Added five visual account ranks: R5 PRIME (single Owner), R4 DIAMOND (Branch Admin), R3 GOLD (Staff), R2 SILVER (Warehouse Management), and R1 ARCADE (Game Zone Player).
- The rank badge appears on the native Dashboard and protected profile.
- Rank is derived from the account role returned by PRIME TRADE Official. The client cannot set, promote or persist rank.
- Rank does not grant modules or permissions. Every screen remains subject to the existing fail-closed access policy and Official API checks.
- Game Zone Player remains restricted to Game Zone. Owner identity, Owner Control, financial permissions, branch scope and permanent deletion rules are unchanged.

## Verification
- Added unit tests for rank labels, stable rank ordering, and the rule that ranks do not grant business module access.
