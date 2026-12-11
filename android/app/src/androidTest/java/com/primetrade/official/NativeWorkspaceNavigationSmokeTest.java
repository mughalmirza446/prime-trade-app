package com.primetrade.official;

import android.content.Intent;
import android.view.View;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.lang.reflect.Field;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;

@RunWith(AndroidJUnit4.class)
public final class NativeWorkspaceNavigationSmokeTest {
    @Test
    public void primarySectionsRenderWithoutClosingWorkspace() throws Exception {
        android.content.Context context =
                InstrumentationRegistry.getInstrumentation().getTargetContext();
        AuthVault.clear(context);

        Intent launch = new Intent(context, MainActivity.class);
        launch.putExtra("pt_test_skip_startup_lock", true);
        launch.putExtra("pt_test_skip_ads", true);

        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(launch)) {
            scenario.onActivity(activity -> {
                try {
                    Field storeField = MainActivity.class.getDeclaredField("offlineStore");
                    storeField.setAccessible(true);
                    OfflineStore store = (OfflineStore) storeField.get(activity);
                    JSONObject profile = new JSONObject();
                    profile.put("profile", new JSONObject().put("role", "owner"));
                    store.saveCache("staff_profile", profile);

                    Field workspaceField = MainActivity.class.getDeclaredField("nativeWorkspace");
                    workspaceField.setAccessible(true);
                    NativeWorkspaceView workspace =
                            (NativeWorkspaceView) workspaceField.get(activity);
                    assertNotNull("Native workspace must be constructed", workspace);

                    String[] sections = {
                            "dashboard", "invoices", "customers", "payments", "expenses",
                            "products", "warehouse", "suppliers", "reports", "profile",
                            "settings", "notifications"
                    };
                    for (String section : sections) {
                        workspace.render(section);
                        assertFalse(section + " showed the render-failure recovery panel",
                                containsText(workspace, "This section could not be opened"));
                        assertFalse(section + " unexpectedly finished MainActivity",
                                activity.isFinishing());
                    }

                    // The dashboard is left selected so the test does not leave a background
                    // screen or an active modal behind when ActivityScenario closes.
                    workspace.render("dashboard");
                    assertNotNull(activity.findViewById(android.R.id.content));
                } catch (Exception error) {
                    throw new AssertionError("Native workspace navigation smoke test failed.", error);
                }
            });
        }
    }

    private static boolean containsText(View view, String expected) {
        if (view instanceof android.widget.TextView) {
            CharSequence value = ((android.widget.TextView) view).getText();
            if (value != null && value.toString().contains(expected)) return true;
        }
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (containsText(group.getChildAt(i), expected)) return true;
            }
        }
        return false;
    }
}
