# PRIME TRADE Android 1.10.22

## Online Friendly Arena
- Expanded the online head-to-head board to scale with the available phone screen width.
- Added a private, persistent text chat for the two invited players in an active board match.
- Reduced the normal Android match refresh interval to approximately 900 ms, with automatic backoff on connection errors.
- Added a live-link latency indicator and improved the native chess board finish.

## Security and verification
- Match moves and chat remain server-authoritative and participant-scoped.
- Chat messages are limited to 500 characters and 20 per player per minute.
- Added Android UI smoke assertions for the scalable board and private chat controls.
