package com.primetrade.official;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AppUpdateManagerTest {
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
