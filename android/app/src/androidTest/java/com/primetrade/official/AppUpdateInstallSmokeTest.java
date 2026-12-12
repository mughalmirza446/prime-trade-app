package com.primetrade.official;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Environment;

import androidx.core.content.FileProvider;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.util.Arrays;

/** Verifies the manifest permission and the private APK URI used by the in-app updater. */
@RunWith(AndroidJUnit4.class)
public class AppUpdateInstallSmokeTest {
    @Test
    public void releaseManifestRequestsInstallPermission() throws Exception {
        android.content.Context context =
                InstrumentationRegistry.getInstrumentation().getTargetContext();
        PackageInfo info = context.getPackageManager().getPackageInfo(
                context.getPackageName(), PackageManager.GET_PERMISSIONS);
        assertNotNull(info.requestedPermissions);
        boolean sideloadDistribution = BuildConfig.FLAVOR.startsWith("sideload");
        assertEquals(sideloadDistribution, Arrays.asList(info.requestedPermissions).contains(
                "android.permission.REQUEST_INSTALL_PACKAGES"));
    }

    @Test
    public void downloadedApkDirectoryCanBeSharedWithSystemInstaller() throws Exception {
        android.content.Context context =
                InstrumentationRegistry.getInstrumentation().getTargetContext();
        File directory = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
        assertNotNull(directory);
        assertTrue(directory.exists() || directory.mkdirs());
        File probe = new File(directory, "pt-update-provider-smoke.apk");
        try {
            assertTrue(probe.createNewFile());
            Uri uri = FileProvider.getUriForFile(
                    context, context.getPackageName() + ".fileprovider", probe);
            assertNotNull(uri);
            assertTrue("The installer must receive a private content URI.",
                    "content".equals(uri.getScheme()));
        } finally {
            // The probe is empty and is not an installable package.
            //noinspection ResultOfMethodCallIgnored
            probe.delete();
        }
    }
}
