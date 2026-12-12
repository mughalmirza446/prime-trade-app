# PRIME TRADE Official Android 1.6.7

- Moved Google Mobile Ads consent and SDK preparation out of app startup; they begin only after Game Zone is opened with validated internet.
- Added a fail-closed Game Zone screen gate. Ads are blocked as soon as the user leaves Game Zone or the app goes into the background.
- Removed ad controls from business Settings; ad privacy choices are available only inside Game Zone.
- Kept Snake interstitials to the existing natural break after level 10 (at most one per run).
- Set the Google Mobile Ads request content rating ceiling to G and disabled SDK coarse-location collection.
- No new game has been installed yet; six game concepts are presented separately for owner selection.
- Production ads remain disabled until the owner's real AdMob App ID and Snake ad-unit ID are configured.
