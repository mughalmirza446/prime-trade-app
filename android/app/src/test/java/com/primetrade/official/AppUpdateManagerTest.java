package com.primetrade.official;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AppUpdateManagerTest {
    @Test
    public void acceptsOnlyTheOfficialHttpsReleasePage() {
        assertTrue(AppUpdateManager.isTrustedReleasePage(
                "https://github.com/mughalmirza446/prime-trade-app/releases/tag/v1.10.3"));
        assertFalse(AppUpdateManager.isTrustedReleasePage(
                "https://example.com/mughalmirza446/prime-trade-app/releases/tag/v1.10.3"));
        assertFalse(AppUpdateManager.isTrustedReleasePage(
                "https://github.com/other/repo/releases/tag/v1.10.3"));
        assertFalse(AppUpdateManager.isTrustedReleasePage(
                "http://github.com/mughalmirza446/prime-trade-app/releases/tag/v1.10.3"));
    }

    @Test
    public void minimumSupportedVersionForcesOlderInstallationsToUpdate() {
        assertTrue(AppUpdateManager.isMandatoryVersion(126L, 125L));
        assertTrue(AppUpdateManager.isMandatoryVersion(126L, 1L));
        assertFalse(AppUpdateManager.isMandatoryVersion(126L, 126L));
        assertFalse(AppUpdateManager.isMandatoryVersion(0L, 125L));
        assertFalse(AppUpdateManager.isMandatoryVersion(125L, 126L));
    }

    @Test
    public void acceptsGithubReleaseFriendlyAssetLabel() {
        assertTrue(AppUpdateManager.isOfficialApkAsset(
                "app-release.apk",
                "PRIME_TRADE_Official_1.6.1.apk"));
    }

    @Test
    public void acceptsOfficialNameWhenItIsTheActualAssetName() {
        assertTrue(AppUpdateManager.isOfficialApkAsset(
                "PRIME_TRADE_Official_1.6.1.apk",
                ""));
    }

    @Test
    public void rejectsUnbrandedOrNonApkAssets() {
        assertFalse(AppUpdateManager.isOfficialApkAsset("app-release.apk", ""));
        assertFalse(AppUpdateManager.isOfficialApkAsset(
                "app-release.apk", "PRIME_TRADE_Official_1.6.1.zip"));
        assertFalse(AppUpdateManager.isOfficialApkAsset(
                "unrelated.apk", "another-app.apk"));
    }
}
