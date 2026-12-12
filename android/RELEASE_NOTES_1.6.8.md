# PRIME TRADE Official Android 1.6.8

## Game Zone expansion
- Added native Block Puzzle with a 10x10 board, three-piece tray, row/column clears, combo scoring, one-step undo, hints, restart and local best score.
- Added native Sort Puzzle with 60 progressive levels, 3–6 colours, glass-tube rendering, matching pours, undo and local best-move records.
- Added native Word Connect with 20 curated offline word levels, swipe letter wheel, word board, shuffle, hints, score and saved per-level progress.
- Rebuilt Game Zone as a four-game hub with direct navigation to Snake, Block Puzzle, Sort Puzzle and Word Connect.
- Added explicit in-game return navigation and Android back navigation from each mini-game to Game Zone.
- Game scores/progress are isolated in separate local preferences; no game records are written to business tables or synced to the owner workspace.

## Advertising boundary
- Only playable Game Zone screens activate the existing ads gate.
- Game Zone landing page and all business modules keep ads disabled.
- New mini-games have no ad calls; the existing Snake interstitial remains limited to its natural break and existing consent/network checks.

## Validation
- Added unit coverage for block placement/line clears/undo, sort pours/undo/solved state and all Word Connect word-letter combinations.
- Added Android emulator smoke coverage for all three new native game screens.
