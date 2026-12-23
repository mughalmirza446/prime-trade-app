# PRIME TRADE Android 1.13.58

## Native Messenger Office previews
- Modern Word (.docx), Excel (.xlsx) and PowerPoint (.pptx) attachments can now be opened in a private in-app read-only preview instead of requiring another document app.
- Word preview extracts document text; Excel preview shows saved cell values by sheet; PowerPoint preview shows slide text.
- This is a lightweight text preview, not a full Office layout renderer or editor. Original files are never modified, formulas are not recalculated, and macros are never executed.
- ZIP entry sizes, sheet/slide counts and rendered text are bounded to protect app memory and responsiveness. Unsupported legacy Office formats may still open through a compatible Android viewer using a temporary private copy.

## Smart private storage manager
- Settings shows the size and count of temporary Messenger voice-note and attachment-preview files stored in PRIME TRADE's app-private cache.
- Added a refresh action and a confirmation-protected cleanup action for temporary chat-preview files.
- Cleanup stops current voice playback and removes only temporary Messenger preview copies. External preview copies are included in the reclaimed-space report.
- Saved chat messages remain on the Official service. Encrypted business records, invoices, payments and pending offline-sync entries are not included in this cleanup.
- No Gallery, public Downloads, all-files, or additional storage permission is added.

## Previous improvements retained
- Native in-chat voice-note playback with seek, pause and 1× / 1.5× / 2× playback speed.
- Voice-note temporary copies are removed when playback finishes or through the in-chat Remove copy action.
- Images, PDFs and supported text files open in a private in-app preview and are removed when the preview closes.
- The Android Game Zone remains a separate native Android system with offline solo play and offline Ludo vs PRIME TRADE AI.
