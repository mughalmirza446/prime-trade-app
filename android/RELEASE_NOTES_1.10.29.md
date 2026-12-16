# PRIME TRADE Android 1.10.29

Version code: 95

## Online Friendly Arena latency and stability fix
- Repeated server polls no longer clear the locally selected chess/checkers piece unless the authoritative match version, board, turn, status or game has actually changed.
- The board only redraws on a real server-state change. The board layout height is only reapplied when its measured target changes, avoiding a full re-layout on every poll.
- Chat messages are appended incrementally. Empty polls do not remove and rebuild the full chat history; the history remains capped at 40 messages.
- Online match polling adapts its post-response delay to measured request time, keeping the normal poll cycle closer to one second rather than always adding a fixed 900 ms to server response time.
- Online match HTTP requests use bounded 8-second connect and 10-second read timeouts. Other business API requests retain their existing timeout values.

## Scope
- This is a client-side optimization. The Friendly Arena still uses authoritative HTTP polling, not a persistent WebSocket/realtime subscription. Server-side response time and production network latency still need observation on two physical phones.
- Chess, checkers, Connect Four and Tic-Tac-Toe move validation and room permissions remain server-authoritative.
- CI and two-device real-network verification are required before release.
