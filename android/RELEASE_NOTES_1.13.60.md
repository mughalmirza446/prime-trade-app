# PRIME TRADE Android 1.13.60

## Ludo is now listed in Online Arena
- Added a dedicated Ludo Pro entry to the Android Online Arena multiplayer game list.
- The entry opens the native Ludo Arena and keeps the existing, separate head-to-head arena for Chess, Checkers, Connect Four and Tic-Tac-Toe.
- Ludo private rooms now offer 2-player, 3-player and 4-player capacities. The existing authenticated `/api/game-zone-ludo` service remains authoritative for room membership, dice, turns, captures, exact finishes and results.
- Room hosts can start only after every selected seat is filled. Non-host players and incomplete rooms cannot start the match from the Android UI.
- Waiting status displays the exact number of occupied and remaining seats.
- The Ludo entry is also accessible when offline; the local 1-vs-PRIME TRADE AI mode remains available, while live rooms clearly require a validated internet connection.
- Added a direct return path from Ludo Arena to Online Arena.

## Messenger test reliability
- Moved local Messenger search matching to pure Java string helpers so unit tests do not call Android's unmocked `JSONObject` stubs.
- Kept the same case-insensitive, Unicode-normalized local conversation and loaded-message search behaviour.

## Previous improvements retained
- Private in-chat voice-note playback and attachment previews.
- Temporary Messenger storage manager.
- Employee messaging, private Game Zone friend requests, native solo games and server-validated multiplayer rooms.
