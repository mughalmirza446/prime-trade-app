# PRIME TRADE Official Android 1.10.3

## Security and permissions
- Removed precise location permission; optional approximate foreground location is the only location permission.
- Requests location only after a user chooses a location-aware sign-in, unlock or business-action audit.
- Declining location no longer blocks sign-in, unlocking or ordinary business-record saving.
- Removed REQUEST_INSTALL_PACKAGES from sideload and Play Store variants.
- Check Update opens the verified official GitHub release page in the browser; Android handles the install after the user confirms it.

## Chess
- Refined native pieces with clearer knight/horse, bishop mitre, pawn helmet, rook battlements and king/queen crowns.
- Raised the elite chess engine to five-ply search with a bounded node budget.
