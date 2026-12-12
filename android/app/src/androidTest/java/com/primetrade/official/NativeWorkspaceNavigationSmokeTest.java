package com.primetrade.official;

import android.content.Intent;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.lang.reflect.Field;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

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


    @Test
    public void gameUsesFullViewportAndKeepsBoardAndControlsVisibleTogether() throws Exception {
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
                    workspace.render("game");

                    View back = findByDescription(workspace, "Back to PRIME TRADE workspace");
                    assertNotNull("Game must provide a visible route back to the workspace", back);

                    Field appBarField = NativeWorkspaceView.class.getDeclaredField("appBar");
                    Field navField = NativeWorkspaceView.class.getDeclaredField("bottomNav");
                    appBarField.setAccessible(true);
                    navField.setAccessible(true);
                    assertEquals("Top app bar should hide while playing", View.GONE,
                            ((View) appBarField.get(workspace)).getVisibility());
                    assertEquals("Bottom navigation should hide while playing", View.GONE,
                            ((View) navField.get(workspace)).getVisibility());
                } catch (Exception error) {
                    throw new AssertionError("Game immersive mode setup failed.", error);
                }
            });

            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            scenario.onActivity(activity -> {
                try {
                    Field workspaceField = MainActivity.class.getDeclaredField("nativeWorkspace");
                    workspaceField.setAccessible(true);
                    NativeWorkspaceView workspace =
                            (NativeWorkspaceView) workspaceField.get(activity);
                    View board = findByDescription(workspace,
                            "Prime Snake 20-level game board. Swipe up, down, left or right to steer.");
                    View down = findByDescription(workspace, "Move down");
                    assertNotNull("LCD board must exist in workspace game mode", board);
                    assertNotNull("Direction controls must exist in workspace game mode", down);

                    Rect bounds = new Rect();
                    boolean boardFullyVisible = board.getGlobalVisibleRect(bounds)
                            && bounds.height() == board.getHeight();
                    assertTrue("LCD board must be fully visible without scrolling. boardHeight="
                                    + board.getHeight() + "px, visibleHeight=" + bounds.height()
                                    + "px, workspaceHeight=" + workspace.getHeight() + "px"
                                    + ", screenHeightDp=" + activity.getResources().getConfiguration().screenHeightDp,
                            boardFullyVisible);
                    boolean downFullyVisible = down.getGlobalVisibleRect(bounds)
                            && bounds.height() == down.getHeight();
                    assertTrue("Down control must be fully visible with the LCD board. controlHeight="
                                    + down.getHeight() + "px, visibleHeight=" + bounds.height()
                                    + "px, workspaceHeight=" + workspace.getHeight() + "px",
                            downFullyVisible);

                    View back = findByDescription(workspace, "Back to PRIME TRADE workspace");
                    back.performClick();
                    Field appBarField = NativeWorkspaceView.class.getDeclaredField("appBar");
                    Field navField = NativeWorkspaceView.class.getDeclaredField("bottomNav");
                    appBarField.setAccessible(true);
                    navField.setAccessible(true);
                    assertEquals("Top app bar must return after exiting the game", View.VISIBLE,
                            ((View) appBarField.get(workspace)).getVisibility());
                    assertEquals("Bottom navigation must return after exiting the game", View.VISIBLE,
                            ((View) navField.get(workspace)).getVisibility());
                } catch (Exception error) {
                    throw new AssertionError("Game viewport and back-navigation check failed.", error);
                }
            });
        }
    }

    private static View findByDescription(View view, String description) {
        if (description.contentEquals(String.valueOf(view.getContentDescription()))) return view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findByDescription(group.getChildAt(i), description);
                if (found != null) return found;
            }
        }
        return null;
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
