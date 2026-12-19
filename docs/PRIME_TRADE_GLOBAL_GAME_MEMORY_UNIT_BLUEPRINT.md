# PRIME TRADE — Global Game Memory & Platform Upgrade Blueprint

**Blueprint version:** 1.0  
**Prepared:** 19 December 2026  
**Systems:** Official Web App · Android APK · Private Owner Control  
**Principle:** One player identity, one shared game-memory contract, three purpose-built clients.

## 1. International product direction

PRIME TRADE should feel like a connected global product rather than three separate applications. The web experience, native Android Game Zone and private Owner Control share one design language and one game-data contract.

**Visual language**
- Deep navy surfaces, teal/cyan connection accents and restrained champagne-gold highlights.
- Responsive game cards, clear hierarchy, legible status indicators, accessible contrast and large touch targets.
- Subtle motion only where it improves feedback; reduced-motion support and an Android performance mode for lower-end devices.
- The Game Memory badge must make the state visible: Cloud Synced, Saving, Offline Queue or Conflict Preserved.
- Owner Control uses a denser operations view but keeps the same status colours and game identity.

## 2. Three-system architecture

| System | Responsibility | Data rule |
|---|---|---|
| PRIME TRADE Official Web App | Authentication, Game Zone APIs, canonical player/game state, match and progress records | The authoritative system of record |
| PRIME TRADE Android APK | Native game adapters, encrypted device vault, offline outbox and retry worker | Local-first; no silent overwrite; sync when connected |
| Private Owner Control | Signed Official snapshot, independent archive mirror, conflict/health monitoring, backup governance | Private Owner-only control plane |

Employee permissions and the Game Zone player-rank system remain separate. A Game Zone player does not receive business access by saving a game.

## 3. Shared Game Memory Unit (GMU)

The canonical identity for a save is:

workspace_owner_id + user_id + game_code

Every canonical save contains:
- schema_version — the shape of the stored game data.
- revision — a monotonically increasing save version.
- state — common progress plus platform-specific data.
- state_hash — SHA-256 checkpoint fingerprint.
- source_platform and source_device_id — where the latest checkpoint originated.
- last_event_id — idempotency key for safe retries.
- created_at, updated_at, last_played_at — server timestamps.

To keep the Free-plan table quota unchanged, the Game Memory Unit extends two existing Official Game Zone tables rather than creating new tables:
- game_zone_player_stats: one latest canonical memory snapshot per player and game, alongside existing verified game statistics.
- game_zone_activity_events: checkpoint event IDs and revision metadata; stale cross-device conflict copies are stored in the dedicated memory columns with their full JSONB snapshot and no expiry.

The save API uses optimistic revision checks. An out-of-date device receives a conflict response and its submitted snapshot is preserved separately; it is not allowed to silently replace a newer save. Repeated event IDs are idempotent, repeated identical state hashes do not create new revisions, and requests are capped at 60 KB per checkpoint.

### Canonical game catalogue

| Shared code | Game |
|---|---|
| chess | Chess Pro |
| checkers | Checkers Pro |
| connect | Connect Four |
| tictactoe | Tic-Tac-Toe Arena |
| block | Block Puzzle |
| sort | Sort Puzzle |
| merge | 2048 Merge |
| word | Word Connect |
| sudoku | Sudoku Pro |
| memory | Memory Match |
| snake | Prime Snake |
| tetris | Tetris Pro |
| reflex | Tap Rush Reflex |
| mines | Minesweeper Pro |
| lights | Lights Out |

## 4. First implementation delivered in the current release

### Official Web App
- Versioned Game Memory fields added to the existing Game Zone stats and activity tables, plus the authenticated /api/game-zone-memory endpoint.
- Server-side hash, revision validation, duplicate-request handling and conflict journal.
- Web Game Zone checkpoints include shared progress, local settings and the active runtime-state snapshot where it fits the safe payload limit.
- Remote state is retained locally as the merge base so a Web checkpoint does not discard Android-specific state.
- Premium sync-status badge: Cloud Connected, Saving, Offline Queue or Conflict Preserved.

### Android APK
- New encrypted Game Memory Store using the existing Android Keystore AES-GCM cipher.
- Dedicated WorkManager sync pipeline. It is separate from business SyncWorker and does not depend on employee business permissions or the location-verification gate.
- Adapters capture progress from the existing native game preference stores for the 15 canonical games.
- Native Game Zone includes a Memory Unit card and a manual Sync action.
- A stale revision is preserved as a conflict, not overwritten.

### Private Owner Control
- New independent Owner database mirror for the latest canonical game states.
- Signed Official export now includes game-memory snapshots and preserved conflict snapshots.
- Each imported snapshot is added to Owner's existing version archive.
- New Game Memory Unit panel shows saved states, unique players, preserved conflicts, source device/platform, revision and last checkpoint.
- Manual signed memory refresh action.

## 5. Important current boundary

The Official Web Game Zone now stores and restores validated runtime checkpoints for all 15 catalogue titles, including Chess move-history/FEN replay and pending Tic-Tac-Toe AI turns. Android has the encrypted SharedPreferences adapter and WorkManager queue source; its v1.13.5 emulator and signed-release gates are running. **Exact Android native mid-match board restoration and real two-account Web↔Android multiplayer recovery have not yet been manually verified.** Those remain explicit release gates.

Likewise, only Chess, Checkers, Connect Four and Tic-Tac-Toe are currently treated as true real-time head-to-head multiplayer titles. Other catalogue games remain solo/score-challenge until their multiplayer transport and cross-device tests are completed.

## 6. Step-by-step upgrade programme

### Phase 1 — Shared memory foundation
- Deploy the Official schema/API, Web client, Android encrypted outbox and Owner mirror.
- Validate idempotent saves, revision increments, conflict preservation and Owner visibility.
- Confirm encrypted local saves survive process termination and retry after a network outage.

### Phase 2 — Game-by-game restore adapters
- Implement a canonical save/restore adapter for each game.
- Persist board/grid, active level, score, turn, timer, random seed, settings and any pending animation/action.
- Restore on a second device only after checking the latest server revision.
- Start with Chess, Checkers, Connect Four and Tic-Tac-Toe; then the remaining 11 games.
- Add explicit user-facing choices for a genuine conflict: keep this device, use cloud copy, or compare/merge progress.

### Phase 3 — Multiplayer continuity
- Server-authoritative match state, turn version, match sequence and replay-safe actions.
- Reconnect after app backgrounding, device sleep and network loss without resetting the match.
- Cross-device tests: two accounts, Web ↔ Android, Android ↔ Android and Web ↔ Web.
- Do not call cross-device multiplayer complete until the two-account manual tests pass.

### Phase 4 — Competition and player identity
- Separate lifetime XP, game-specific skill rating, season points and arcade points.
- Season ladders, promotion/demotion history, player privacy, verified match results and anti-abuse review.
- Tournament brackets, check-in and recorded champions.

### Phase 5 — Premium game studio and performance
- Shared component tokens for boards, pieces, cards, controls and modal layouts.
- High-detail graphics on capable devices; adaptive effects/performance mode for low-end devices.
- Touch, keyboard, controller and accessibility testing.
- Visual parity review between Official Web and Android native games.

### Phase 6 — Owner command, storage and security
- Memory freshness, revision trends, conflict queue, account/device inventory and sync error alerts.
- Automated daily backup checks, checksum verification and a restore drill.
- Retention policy for routine checkpoint events with conflicts and important audit versions retained separately.
- Owner-only export and review; never expose the Owner Control plane publicly.

### Phase 7 — Scale and release
- Load tests, indexes, queue/backoff tuning and API rate limits.
- Web syntax/API tests; Android lint, unit tests, emulator smoke tests, security scans, malware scan and release-signature checks.
- Staged rollout, release notes and a tested rollback path.

## 7. Release gates

A phase is complete only when its tests pass. Minimum GMU checks:
1. First save creates revision 1.
2. Next valid save increments the revision.
3. Same event ID can be retried without a second write.
4. Same state hash does not create a new revision.
5. Stale revision creates a preserved conflict snapshot and does not change the canonical row.
6. A player cannot read another player's memory.
7. A blocked player cannot write a checkpoint.
8. Owner Control remains private and imports the signed snapshot.
9. Android keeps the encrypted outbox on offline/network failure and retries when connectivity returns.
10. Per-game restore and cross-device multiplayer require real, two-account device tests.

## 8. Operational rule

Official owns the canonical player state. Android owns only its encrypted local queue and adapter state. Owner Control owns the governance mirror and long-term archive. Every client identifies its source device and revision. No system may silently discard a newer save, infer a successful sync from an HTTP attempt, or label an untested feature as complete.


## 9. Live deployment snapshot — 19 December 2026

| Component | Verified baseline | Status |
|---|---|---|
| Official Web App | v195 | Live; authenticated Game Memory API, full Game Memory hero/architecture UI and validated restore adapters for the 15-game Web catalogue |
| Private Owner Control | v132 | Live; private Memory Console diagram, KPI panel and immutable checkpoint/conflict history |
| Android APK | v1.13.4 latest signed; v1.13.5 queued | Latest signed release (v1.13.5 build queued); the newer Game Memory source is committed but not yet released |
| Android Game Memory source | branch `android-apk-build`, commit `9d52955c7524c93e0dda03adf3ec51d638cafddd` | v1.13.5 run #536 is in progress; emulator, release, ClamAV and signature gates remain |


The shared Official API save/conflict behaviours were validated with a disposable test account: first save, event retry, revision increment, stale-device conflict preservation and post-cleanup empty read. All synthetic records were removed after testing.

The Owner archive schema and UI are deployed. A real Owner-authenticated same-origin signed import still needs to be completed from the Owner session before the archive can be considered populated and operationally verified.

The Google Play Services fonts provider caused an emulator crash in the auth-bridge smoke test. A debug-only local WebView bridge and AOSP emulator were added to remove that external dependency. The previous candidate passed emulator, compile, ClamAV and signature gates but targeted the already-released v1.13.4 tag; v1.13.5 now has a unique version code and its complete CI is in progress.

**Not yet complete:** exact native Android mid-match board restoration on every game, plus a manual two-account Web ↔ Android multiplayer recovery test. Web has the 15-title restore adapters; Android's encrypted progress adapter is in the v1.13.5 CI candidate, but the two-device live test still needs to pass before calling cross-device play complete.
