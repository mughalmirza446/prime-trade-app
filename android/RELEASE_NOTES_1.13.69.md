# PRIME TRADE Android 1.13.69

## Native employee Messenger read receipts

- Added delivery-read visibility to the native employee Messenger using the existing per-member conversation read timestamps.
- Direct conversations show "Seen" below your outgoing messages after the other employee has read the conversation.
- Group conversations show "Seen by N" based on the active participants whose read timestamp is at or after the message timestamp.
- Read state is retrieved from the existing Official Messenger API. No new tracking table, separate mobile message store or additional permission is used.
- Existing unread navigation badge, native emoji/quick-sticker picker, private file/PDF sharing, voice recording/playback, group chats, reactions, replies, message edit/delete and message search remain included.

## Compatibility and security

- The feature uses the same participant-scoped read timestamps already maintained by the Official Messenger service.
- No new Android permissions, paid SDKs, external services or subscriptions were added.
- Employee conversations remain private to the active participants; group members only see the read state exposed by the shared Messenger API.
