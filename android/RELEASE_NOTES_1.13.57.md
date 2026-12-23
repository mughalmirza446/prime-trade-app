# PRIME TRADE Android 1.13.57

## Smart private storage manager
- Settings now shows the size and count of temporary Messenger voice-note and attachment-preview files stored in PRIME TRADE's app-private cache.
- Added a refresh action to re-measure temporary chat storage on demand.
- Added a confirmation-protected cleanup action that stops active voice playback and removes only temporary Messenger preview copies.
- Saved chat messages remain on the Official service. Encrypted business records, invoices, payments and pending offline-sync entries are not included in this cleanup.
- Chat voice notes continue to be deleted from the temporary cache after playback, or through the in-chat Remove copy action. Image and PDF preview copies remain temporary and are removed when their preview closes.
- No Gallery, public Downloads, all-files, or storage permission is added.

## Previous 1.13.56 improvements retained
- Native in-chat voice-note playback with seek, pause and 1× / 1.5× / 2× playback speed.
- In-app private previews for images, PDFs and supported text files.
- Temporary private-cache handling for formats opened through another Android viewer.
- Native Android Game Zone and offline Ludo vs PRIME TRADE AI remain separate from the Official Web Game Zone.
