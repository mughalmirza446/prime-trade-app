package com.primetrade.official;

import android.content.Context;
import android.util.Base64;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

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
        packed[packed.length - 1] ^= 0x01;
        String tampered = prefix + Base64.encodeToString(packed, Base64.NO_WRAP);

        try {
            LocalDataCipher.decrypt(tampered);
            fail("Modified encrypted business data must not decrypt successfully.");
        } catch (Exception expected) {
            // AES-GCM authentication tag correctly rejects modified ciphertext.
        }
    }

    @Test
    public void appStartsWithNativeLoginAndRestrictedHiddenWebBridge() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        AuthVault.clear(context);

        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> {
                View root = activity.findViewById(android.R.id.content);
                assertNotNull("Activity content must be present", root);
                assertNotNull("Native sign-in must be visible", findText(root, "Secure sign in"));

                WebView bridge = findWebView(root);
                assertNotNull("The native authentication bridge should exist", bridge);
                WebSettings settings = bridge.getSettings();

                assertTrue("The bridge needs JavaScript for the approved auth SDK", settings.getJavaScriptEnabled());
                assertFalse("File access must stay disabled", settings.getAllowFileAccess());
                assertFalse("Content URI access must stay disabled", settings.getAllowContentAccess());
                assertFalse("Geolocation must stay disabled", settings.getGeolocationEnabled());
                assertEquals("Mixed HTTP content must stay blocked",
                        WebSettings.MIXED_CONTENT_NEVER_ALLOW, settings.getMixedContentMode());

                int oneDp = Math.round(activity.getResources().getDisplayMetrics().density);
                assertTrue("The website auth bridge must remain visually hidden",
                        bridge.getWidth() <= oneDp * 2 && bridge.getHeight() <= oneDp * 2);
            });
        }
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
