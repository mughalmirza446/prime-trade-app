# PRIME TRADE Official Android 1.10.3

## Security and permissions
- The public GitHub/sideload APK declares no location permission, avoiding sensitive-location permission alerts during sideload security review.
- The Google Play flavor keeps optional approximate foreground location only; it is requested only for a user-approved location-aware action.
- Skipping or unavailable location never blocks sign-in, unlock, online business records or encrypted offline saves; only the optional location audit stamp is omitted.
- Removed precise and background location permissions from every flavor.
- Removed REQUEST_INSTALL_PACKAGES from sideload and Play Store variants.
- Check Update opens the verified official GitHub release page in the browser; Android handles the install after the user confirms it.

## Chess
- Refined native pieces with clearer knight/horse, bishop mitre, pawn helmet, rook battlements and king/queen crowns.
- Raised the elite chess engine to five-ply search with a bounded node budget.
