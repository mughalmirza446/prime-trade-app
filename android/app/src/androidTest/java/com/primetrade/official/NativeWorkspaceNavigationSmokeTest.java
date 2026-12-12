package com.primetrade.official;

import android.content.Intent;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.lang.reflect.Field;\nimport java.util.concurrent.CountDownLatch;\nimport java.util.concurrent.TimeUnit;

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
            final NativeWorkspaceView[] workspaceRef = new NativeWorkspaceView[1];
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
                    workspaceRef[0] = workspace;

                    // AuthVault is intentionally cleared so startup shows the login page.
                    // Reveal the already-created workspace so section tests exercise attached UI,
                    // not an invisible GONE view that has never been measured.
                    revealWorkspaceForInstrumentation(activity, workspace);
                    workspace.render("dashboard");
                } catch (Exception error) {
                    throw new AssertionError("Native workspace navigation setup failed.", error);
                }
            });

            awaitWorkspaceLayout(scenario, workspaceRef[0]);

            scenario.onActivity(activity -> {
                try {
                    NativeWorkspaceView workspace = workspaceRef[0];
                    assertNotNull("Workspace reference must be retained", workspace);
                    assertTrue("Workspace must be attached to the Activity window",
                            workspace.isAttachedToWindow());
                    assertTrue("Workspace must have a real measured width and height",
                            workspace.getWidth() > 0 && workspace.getHeight() > 0);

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

                    // Leave the real, attached workspace on its dashboard before closing.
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
            final NativeWorkspaceView[] workspaceRef = new NativeWorkspaceView[1];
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
                    workspaceRef[0] = workspace;

                    revealWorkspaceForInstrumentation(activity, workspace);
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

            awaitWorkspaceLayout(scenario, workspaceRef[0]);

            scenario.onActivity(activity -> {
                try {
                    NativeWorkspaceView workspace = workspaceRef[0];
                    assertNotNull("Workspace reference must be retained", workspace);
                    assertTrue("Workspace must be attached before viewport measurements",
                            workspace.isAttachedToWindow());
                    assertTrue("Workspace must be measured before viewport measurements. width="
                                    + workspace.getWidth() + "px, height=" + workspace.getHeight() + "px",
                            workspace.getWidth() > 0 && workspace.getHeight() > 0);

                    View board = findByDescription(workspace,
                            "Prime Snake 20-level game board. Swipe up, down, left or right to steer.");
                    View down = findByDescription(workspace, "Move down");
                    assertNotNull("LCD board must exist in workspace game mode", board);
                    assertNotNull("Direction controls must exist in workspace game mode", down);
                    assertTrue("LCD board must have a non-zero measured height", board.getHeight() > 0);
                    assertTrue("Down control must have a non-zero measured height", down.getHeight() > 0);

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
                    assertNotNull("Game back navigation must exist", back);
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

    private static void revealWorkspaceForInstrumentation(
            MainActivity activity, NativeWorkspaceView workspace) throws Exception {
        Field signInField = MainActivity.class.getDeclaredField("nativeSignIn");
        Field webField = MainActivity.class.getDeclaredField("web");
        Field nativeModeField = MainActivity.class.getDeclaredField("nativeMode");
        signInField.setAccessible(true);
        webField.setAccessible(true);
        nativeModeField.setAccessible(true);

        View signIn = (View) signInField.get(activity);
        View web = (View) webField.get(activity);
        if (signIn != null) signIn.setVisibility(View.GONE);
        if (web != null) web.setVisibility(View.GONE);

        // The test starts with cleared credentials and must not invoke a real remote login.
        // It attaches the already-constructed native workspace directly in the debug test APK.
        nativeModeField.setBoolean(activity, true);
        workspace.setVisibility(View.VISIBLE);
        workspace.bringToFront();
        workspace.requestLayout();
        View content = activity.findViewById(android.R.id.content);
        if (content != null) content.requestLayout();
    }

    private static void awaitWorkspaceLayout(
            ActivityScenario<MainActivity> scenario, NativeWorkspaceView workspace) throws Exception {
        assertNotNull("Workspace reference must be available for layout synchronization", workspace);
        CountDownLatch layoutReady = new CountDownLatch(1);

        scenario.onActivity(activity -> {
            if (workspace.isAttachedToWindow()
                    && workspace.getWidth() > 0 && workspace.getHeight() > 0) {
                layoutReady.countDown();
                return;
            }

            ViewTreeObserver observer = workspace.getViewTreeObserver();
            ViewTreeObserver.OnGlobalLayoutListener listener =
                    new ViewTreeObserver.OnGlobalLayoutListener() {
                        @Override public void onGlobalLayout() {
                            if (workspace.isAttachedToWindow()
                                    && workspace.getWidth() > 0 && workspace.getHeight() > 0) {
                                ViewTreeObserver current = workspace.getViewTreeObserver();
                                if (current.isAlive()) current.removeOnGlobalLayoutListener(this);
                                layoutReady.countDown();
                            }
                        }
                    };
            observer.addOnGlobalLayoutListener(listener);
            workspace.requestLayout();
            View content = activity.findViewById(android.R.id.content);
            if (content != null) content.requestLayout();
        });

        assertTrue("Native workspace did not attach and complete layout within 10 seconds.",
                layoutReady.await(10, TimeUnit.SECONDS));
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
