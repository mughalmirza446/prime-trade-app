# PRIME TRADE Android 1.13.55

- Restored the Android Game Zone as a standalone native arcade. Every game tile now opens its own Android renderer directly; no game tile routes to the Official Web Game Zone or its WebView.
- Removed the Official Web Game Zone launch card from the Android Game Zone. Native Android Friends is kept as a separate Android social section; online services are optional and do not gate solo games.
- Kept the existing native puzzle, Chess, Checkers, Tetris, Snake, Snooker and Racing renderers, their Android controls, local progress paths and adaptive device graphics.
- Added a complete offline Ludo 1 vs PRIME TRADE AI mode on the Android-native board: local random dice, legal move checks, six-to-release, exact home finish, safe-square protection, capture and extra-turn handling. Live private rooms remain optional when internet is available.
- Retained native Messenger fixes from 1.13.54: no Performance & percentages panel in Messages, visible Recent Conversations and message-history scrollbars, and automatic older-message pagination.
- No added permissions. The Android Game Zone runs without a WebView dependency; internet is reserved for optional live multiplayer, social services and account features.
