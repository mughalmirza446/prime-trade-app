# PRIME TRADE Official Android 1.10.2

- Records Game Zone player identity, app sign-in/open time, last-seen heartbeat, game open/close events and explicit sign-out time.
- Game Zone records are timestamp-only. No precise coordinates are written to any Game Zone session or event.
- Requires a local one-shot location availability check before first sign-in and every native biometric / device-lock re-verification; Game Zone coordinates are discarded locally.
- Requires a fresh foreground one-shot location before online business mutations and before saving a new offline business mutation.
- Stores offline business action location stamps inside the encrypted local outbox. After the business mutation syncs successfully, the worker sends the action/location audit event to the Official server using a retry-safe event ID.
- Online business action audit covers invoices, customer payments, expenses, customers, products, stock movements and supplier records.
- Owner Control receives action name, record type/ID, employee identity, coordinates, capture time and device information. Game Zone users appear in a separate timestamp-only panel.
- Keeps background location permission and continuous GPS watchers disabled. Game Zone heartbeat sends timestamps only while the app is foreground-active.
- Preserves package ID com.primetrade.official, existing encrypted offline storage and in-app update mechanism.

## Record retention
- Detailed action-location and Game Zone event history is retained for 180 days.
- No precise location data is recorded for Game Zone-only profiles.
