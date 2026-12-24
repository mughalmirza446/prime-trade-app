# PRIME TRADE Android 1.13.66

## Messenger reliability and privacy
- Fixed nested vertical scrolling in the conversation list and message history so the inner Messenger lists retain swipe gestures inside the outer workspace screen.
- Deleted messages now display a single shared “This message was deleted” notice instead of showing an old voice player or attachment preview.
- A successful delete request stops active native voice playback, refreshes the conversation, and reports that the message and attachment were deleted for everyone.
- Official Web deletion removes the private attachment object from storage, removes attachment keys, links, reactions and reply metadata from the message record, and leaves a minimal deletion tombstone for all current participants.
- Authenticated media streaming rejects deleted voice notes and files. Only conversation participants can access chat history and media; group moderation permissions remain limited to the group.
- The app continues to request microphone access only after the user explicitly starts a voice recording. No camera or background microphone permission is added.

## Platform parity
- Android consumes the same Official chat API and shared deletion state as the Web Messenger.
- Existing employee conversations, groups, files, reactions, and message search remain available.
- Calling is not included in this build. A production voice/group calling provider and its private credentials must be configured before enabling calls; no insecure demo relay is shipped.
