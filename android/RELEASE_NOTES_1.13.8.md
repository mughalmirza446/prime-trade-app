# PRIME TRADE Official Android 1.13.8

**Release focus:** PRIME ARCADE fast human-first matchmaking with automatic AI fallback  
**Date:** 19 December 2026

## Game Zone
- Quick Match and Ranked Match now give signed-in PRIME TRADE human players first priority.
- If no compatible human opponent is available after about 10 seconds, the server starts a clearly labelled PRIME TRADE AI opponent instead of keeping the player in an endless search.
- The Android arena identifies whether a human or PRIME TRADE AI opponent joined.
- The same saved match, board state, and reconnect flow are retained while switching from the search queue to the AI match.
- Quick AI matches remain unranked; only Ranked results update skill rating.

## Compatibility and security
- The server remains authoritative for AI moves and match results.
- Owner-controlled Game Zone access checks, private room invitations, and business-module permissions are unchanged.
- No additional Android permissions or background sensor loops are introduced.

## Validation
- Added Android unit tests for the human-first waiting message and human/AI result labels.
- CI must pass lint, unit tests, emulator smoke tests, APK builds, security scans and integrity checks before the APK is considered ready.
