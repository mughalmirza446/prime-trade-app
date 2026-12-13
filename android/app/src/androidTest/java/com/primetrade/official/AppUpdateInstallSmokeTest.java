package com.primetrade.official;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;

import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Arrays;

/** Security regression tests for the browser-based, user-controlled update flow. */
@RunWith(AndroidJUnit4.class)
public class AppUpdateInstallSmokeTest {
    @Test
    public void noDistributionRequestsUnknownSourceInstallPermission() throws Exception {
        android.content.Context context =
                InstrumentationRegistry.getInstrumentation().getTargetContext();
        PackageInfo info = context.getPackageManager().getPackageInfo(
                context.getPackageName(), PackageManager.GET_PERMISSIONS);
        String[] requested = info.requestedPermissions == null ? new String[0] : info.requestedPermissions;
        assertFalse("PRIME TRADE must never request permission to install other APK packages.",
                Arrays.asList(requested).contains("android.permission.REQUEST_INSTALL_PACKAGES"));
    }

    @Test
    public void updaterAcceptsOnlyOfficialHttpsReleasePages() {
        assertTrue(AppUpdateManager.isTrustedReleasePage(
                "https://github.com/mughalmirza446/prime-trade-app/releases/tag/v1.10.3"));
        assertFalse(AppUpdateManager.isTrustedReleasePage(
                "http://github.com/mughalmirza446/prime-trade-app/releases/tag/v1.10.3"));
        assertFalse(AppUpdateManager.isTrustedReleasePage(
                "https://example.com/mughalmirza446/prime-trade-app/releases/tag/v1.10.3"));
        assertFalse(AppUpdateManager.isTrustedReleasePage(
                "https://github.com/someone-else/other-app/releases/tag/v1.10.3"));
    }
}
