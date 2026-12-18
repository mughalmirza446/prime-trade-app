# PRIME TRADE NEXUS ULTRA — 1.13.0 Analytics, Store & Membership Pause

## Scope
Coordinated update across Official Web App, Game Zone, private Owner Control and Android APK.

## Membership pause
- Hide the Game Zone membership catalogue and replace the membership page with a temporary pause notice.
- Server-side `/api/plans` returns an explicit paused response for GET; all POST membership actions return HTTP 423.
- Existing subscriptions, approvals, request history and audit records are retained; no membership rows are deleted.
- Core Game Zone access and current Store allowance compatibility remain. New plan sales, requests, edits and payments stay closed until separately reopened by the Owner.

## Game Zone charts
- Player charts use only lifetime stats from the authenticated `/api/game-zone-progress` endpoint.
- KPI values: completed rounds, verified wins, starts, reward points and personal best.
- Charts: verified completed rounds by game; personal best by game.
- Empty state explicitly indicates when there are no verified results.

## Owner Control charts
- Game Zone usage: last 14 recorded PKT dates using daily usage records.
- Most played games: duration grouped from individual play-session records.
- Verified results: completed rounds, wins and best score grouped by game from player-stat records.
- Business cash movement: monthly actual customer receipts vs actual expenses for six months, six-month net movement and current outstanding invoices.
- Existing sales graph remains.
- All graphs are derived from the latest signed Official snapshot; no forecasting or fabricated data.

## Game Store
- Extend the catalog from the existing 3 items per game to 6 items per game (90 items across 15 games).
- Preserve existing catalog event IDs, item ownership, wallet balances, purchase history and equipped items.
- New item families: Arena Equipment Skin, Champion Avatar Frame, Victory Trail Effect.
- New and existing items are cosmetic only; no pay-to-win mechanics, score boosts, cashout or real-money wallet.
- The Store page presents item family, price, feature state, owned/equipped state and safe unlock/equip controls.
- Owner-only catalogue editing remains server-enforced.

## Android
- Native Game Analytics mirrors the Web player charts using authenticated saved player statistics.
- Native Store card artwork identifies equipment skins, themes, frames and visual effects.
- Membership package picker is replaced with a clear temporary pause notice.
- Training Circuit, fifteen native games, Tournament Center and existing player progress are preserved.

## Security and validation
- Keep Owner Control personal/private and fresh-verification protected.
- Do not change employee rank ceilings, business module permissions or Owner visibility.
- No schema migration or new database table required.
- Validate charts with empty and non-empty fixtures; validate catalog top-up idempotency; confirm purchase/equip endpoints remain permission-safe.
- Run Android lint/unit tests, emulator security tests, OSV, MobSF, CodeQL, secret scan, build, ClamAV, APK integrity and signed release asset validation.
