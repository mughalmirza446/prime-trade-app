package com.primetrade.official;

import android.content.ContentValues;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.ProviderInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.security.NetworkSecurityPolicy;
import android.util.Base64;
import android.database.Cursor;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.net.HttpURLConnection;
import java.util.UUID;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class AndroidSecuritySmokeTest {
    @Test
    public void authVaultEncryptsAndReadsCredentials() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        AuthVault.clear(context);

        AuthVault.save(context, "session-test-value-12345", "cookie-test-value-12345");
        JSONObject saved = AuthVault.read(context);

        assertNotNull(saved);
        assertEquals("session-test-value-12345", saved.optString("session"));
        assertEquals("cookie-test-value-12345", saved.optString("cookie"));

        AuthVault.clear(context);
        assertNull(AuthVault.read(context));
    }

    @Test
    public void localBusinessDataIsEncryptedAndTamperingIsRejected() throws Exception {
        String original = "{\"customer\":\"TEST-RECORD\",\"amount\":1250}";
        String encrypted = LocalDataCipher.encrypt(original);

        assertTrue(LocalDataCipher.isEncrypted(encrypted));
        assertNotEquals(original, encrypted);
        assertEquals(original, LocalDataCipher.decrypt(encrypted));

        String prefix = "ptenc:v1:";
        byte[] packed = Base64.decode(encrypted.substring(prefix.length()), Base64.NO_WRAP);
        packed[packed.length - 1] = (byte) (packed[packed.length - 1] + 1);
        String tampered = prefix + Base64.encodeToString(packed, Base64.NO_WRAP);

        try {
            LocalDataCipher.decrypt(tampered);
            fail("Modified encrypted business data must not decrypt successfully.");
        } catch (Exception expected) {
            // AES-GCM authentication tag correctly rejects modified ciphertext.
        }
    }

    @Test
    public void unreadableOfflineMutationIsQuarantinedAndNeverAutoRetried() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        OfflineStore store = new OfflineStore(context);
        String localId = String.valueOf(-Math.abs(System.nanoTime()));
        String mutationId = null;
        try {
            JSONObject body = new JSONObject();
            body.put("title", "CI integrity test");
            body.put("category", "Test");
            body.put("amount", 17.50);
            JSONObject localRow = new JSONObject();
            localRow.put("title", "CI integrity test");
            localRow.put("amount", 17.50);

            mutationId = store.enqueue("expenses", "expenses", localId, body, localRow);
            assertNotNull(mutationId);

            ContentValues corrupt = new ContentValues();
            corrupt.put("body", "ptenc:v1:%%%not-valid-base64%%%");
            int updated = store.getWritableDatabase().update(
                    "pending_mutations", corrupt, "mutation_id=?", new String[]{mutationId});
            assertEquals(1, updated);

            int before = store.pendingCount();
            assertTrue("Unreadable mutation must be excluded from sync", store.getPending().isEmpty());
            assertEquals("The original local record must still exist", before, store.pendingCount());
            assertEquals("Quarantined item must count as a failed item", 1, store.failedCount());

            try (Cursor c = store.getReadableDatabase().query(
                    "pending_mutations", new String[]{"status", "body"},
                    "mutation_id=?", new String[]{mutationId}, null, null, null)) {
                assertTrue(c.moveToFirst());
                assertEquals("corrupt", c.getString(0));
                assertEquals("ptenc:v1:%%%not-valid-base64%%%", c.getString(1));
            }

            store.retryFailed();
            try (Cursor c = store.getReadableDatabase().query(
                    "pending_mutations", new String[]{"status"},
                    "mutation_id=?", new String[]{mutationId}, null, null, null)) {
                assertTrue(c.moveToFirst());
                assertEquals("Corrupt data must not be retried automatically", "corrupt", c.getString(0));
            }
            assertNotNull("Integrity issue must be visible to the UI", store.integrityWarning());
            assertTrue("SQLite quick_check must pass on a healthy test database", store.verifyDatabaseIntegrity());
        } finally {
            if (mutationId != null) {
                store.getWritableDatabase().delete("local_rows", "mutation_id=?", new String[]{mutationId});
                store.getWritableDatabase().delete("pending_mutations", "mutation_id=?", new String[]{mutationId});
            }
            store.close();
        }
    }

    @Test
    public void officialHttpRejectsPlainHttpAndForeignHostsAndDisablesRedirects() throws Exception {
        try {
            OfficialHttp.open("http://prime-trade-v14.hatchable.site/api/health");
            fail("Plain HTTP must be rejected.");
        } catch (SecurityException expected) {
            // Cleartext is rejected before any socket can be opened.
        }

        try {
            OfficialHttp.open("https://attacker.example/api/collect");
            fail("A foreign HTTPS origin must be rejected.");
        } catch (SecurityException expected) {
            // Foreign origin is rejected before any session header can be attached.
        }

        HttpURLConnection official = OfficialHttp.open(
                "https://prime-trade-v14.hatchable.site/api/health");
        try {
            assertFalse("API requests must not follow redirects to another origin",
                    official.getInstanceFollowRedirects());
        } finally {
            official.disconnect();
        }
    }

    @Test
    public void privateFileProviderIsNotExportedAndOnlyGrantsReadUris() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        PackageManager pm = context.getPackageManager();
        PackageInfo info = pm.getPackageInfo(context.getPackageName(), PackageManager.GET_PROVIDERS);
        ProviderInfo found = null;
        if (info.providers != null) {
            for (ProviderInfo provider : info.providers) {
                if ("androidx.core.content.FileProvider".equals(provider.name)) {
                    found = provider;
                    break;
                }
            }
        }
        assertNotNull("A private FileProvider must exist for report sharing", found);
        assertFalse("Report provider must not be exported", found.exported);
        assertTrue("The provider must grant temporary read access", found.grantUriPermissions);
        assertEquals("Report provider authority must be app-scoped",
                context.getPackageName() + ".fileprovider", found.authority);
    }

    @Test
    public void nativeFormsResizeWhenTheKeyboardOpens() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        android.content.pm.ActivityInfo info = context.getPackageManager().getActivityInfo(
                new ComponentName(context, MainActivity.class), 0);
        int adjustMode = info.softInputMode & WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST;
        assertEquals("The keyboard must resize the form viewport instead of covering fields",
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE, adjustMode);
    }

    @Test
    public void appManifestDisablesBackupAndRequestsOnlyExpectedPermissions() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        PackageManager pm = context.getPackageManager();
        ApplicationInfo application = pm.getApplicationInfo(context.getPackageName(), 0);
        assertEquals("Android backup must remain disabled",
                0, application.flags & ApplicationInfo.FLAG_ALLOW_BACKUP);

        PackageInfo info = pm.getPackageInfo(context.getPackageName(), PackageManager.GET_PERMISSIONS);
        String[] requested = info.requestedPermissions == null ? new String[0] : info.requestedPermissions;
        for (String forbidden : new String[]{
                android.Manifest.permission.ACCESS_BACKGROUND_LOCATION,
                android.Manifest.permission.ACCESS_FINE_LOCATION,
                android.Manifest.permission.REQUEST_INSTALL_PACKAGES,
                android.Manifest.permission.CAMERA,
                android.Manifest.permission.READ_CONTACTS,
                android.Manifest.permission.WRITE_CONTACTS,
                android.Manifest.permission.READ_SMS,
                android.Manifest.permission.SEND_SMS,
                android.Manifest.permission.RECORD_AUDIO,
                android.Manifest.permission.CALL_PHONE,
                android.Manifest.permission.READ_PHONE_STATE,
                android.Manifest.permission.SYSTEM_ALERT_WINDOW
        }) {
            for (String permission : requested) {
                assertNotEquals("Sensitive permission must not be declared: " + forbidden,
                        forbidden, permission);
            }
        }
        assertTrue("Internet permission is required",
                contains(requested, android.Manifest.permission.INTERNET));
        boolean sideloadDistribution = BuildConfig.FLAVOR.startsWith("sideload");
        if (sideloadDistribution) {
            assertFalse("GitHub sideload APK must not declare sensitive location permission",
                    contains(requested, android.Manifest.permission.ACCESS_COARSE_LOCATION));
        } else {
            assertTrue("Play Store APK must retain user-approved approximate foreground location",
                    contains(requested, android.Manifest.permission.ACCESS_COARSE_LOCATION));
        }
        assertFalse("Precise location must not be requested",
                contains(requested, android.Manifest.permission.ACCESS_FINE_LOCATION));
        assertFalse("No distribution may request package installation permission",
                contains(requested, android.Manifest.permission.REQUEST_INSTALL_PACKAGES));
        assertFalse("Background location must never be requested",
                contains(requested, android.Manifest.permission.ACCESS_BACKGROUND_LOCATION));
        assertTrue("Biometric permission is required",
                contains(requested, android.Manifest.permission.USE_BIOMETRIC));
        assertFalse("Sideload and Play Store builds must not request unknown-source install privilege",
                contains(requested, android.Manifest.permission.REQUEST_INSTALL_PACKAGES));
        assertFalse("Plain HTTP must remain blocked by network policy",
                NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted(
                        "prime-trade-v14.hatchable.site"));
    }

    @Test
    public void barcodeScannerOptionalModuleIsDeclaredForInstallTimeDelivery() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        PackageInfo info = context.getPackageManager().getPackageInfo(
                context.getPackageName(),
                PackageManager.GET_META_DATA | PackageManager.GET_PERMISSIONS);

        assertNotNull("The application metadata must be present", info.applicationInfo.metaData);
        assertEquals("barcode_ui",
                info.applicationInfo.metaData.getString("com.google.mlkit.vision.DEPENDENCIES"));

        String[] requested = info.requestedPermissions == null ? new String[0] : info.requestedPermissions;
        assertFalse("Google Code Scanner must not require direct camera permission",
                contains(requested, android.Manifest.permission.CAMERA));
    }

    @Test
    public void appStartsWithNativeLoginAndRestrictedHiddenWebBridge() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        AuthVault.clear(context);

        Intent launch = new Intent(context, MainActivity.class);
        launch.putExtra("pt_test_skip_startup_lock", true);
        launch.putExtra("pt_test_skip_auth_bridge_network", true);
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(launch)) {
            scenario.onActivity(activity -> {
                View root = activity.findViewById(android.R.id.content);
                assertNotNull("Activity content must be present", root);
                assertNotNull("Native sign-in must be visible", findText(root, "Secure sign in"));

                WebView bridge = findWebView(root);
                assertNotNull("The native authentication bridge should exist", bridge);
                WebSettings settings = bridge.getSettings();

                assertTrue("The bridge needs JavaScript for the approved auth SDK", settings.getJavaScriptEnabled());
                assertEquals("The test-only auth bridge must use a trusted local base origin",
                        "https://prime-trade-v14.hatchable.site/", bridge.getUrl());
                assertFalse("File access must stay disabled", settings.getAllowFileAccess());
                assertFalse("Content URI access must stay disabled", settings.getAllowContentAccess());
                assertFalse("WebView database storage must remain disabled", settings.getDatabaseEnabled());
                assertEquals("Mixed HTTP content must stay blocked",
                        WebSettings.MIXED_CONTENT_NEVER_ALLOW, settings.getMixedContentMode());

                int oneDp = Math.round(activity.getResources().getDisplayMetrics().density);
                assertTrue("The website auth bridge must remain visually hidden",
                        bridge.getWidth() <= oneDp * 2 && bridge.getHeight() <= oneDp * 2);
            });
        }
    }

    private static boolean contains(String[] values, String wanted) {
        for (String value : values) if (wanted.equals(value)) return true;
        return false;
    }

    private static TextView findText(View view, String expected) {
        if (view instanceof TextView && expected.contentEquals(((TextView) view).getText())) {
            return (TextView) view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findText(group.getChildAt(i), expected);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static WebView findWebView(View view) {
        if (view instanceof WebView) return (WebView) view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                WebView found = findWebView(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }
}
