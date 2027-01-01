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

import java.lang.reflect.Field;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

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
                        if ("settings".equals(section)) {
                            assertNotNull("Settings must expose the encrypted API cache resource row",
                                    findText(workspace, "Encrypted API cache"));
                            assertNotNull("Settings must expose the local optimistic row resource row",
                                    findText(workspace, "Local optimistic rows"));
                            assertNotNull("Settings must expose the encrypted offline outbox health row",
                                    findText(workspace, "Offline outbox"));
                            assertNotNull("Settings must expose the local SQLite integrity action",
                                    findText(workspace, "Run local integrity & resource check"));
                        }
                        if ("customers".equals(section)) {
                            assertNotNull("Native Customers page must expose Customer Retention Radar",
                                    findText(workspace, "CUSTOMER RETENTION RADAR"));
                        }
                        if ("products".equals(section)) {
                            assertNotNull("Native Products page must expose Stock Aging & Dead-Stock Radar",
                                    findText(workspace, "STOCK AGING & DEAD-STOCK RADAR"));
                        }
                        if ("customers".equals(section)) {
                            assertNotNull("Native Customers page must expose Customer Retention Radar",
                                    findText(workspace, "CUSTOMER RETENTION RADAR"));
                        }
                        if ("products".equals(section)) {
                            assertNotNull("Native Products page must expose Stock Aging & Dead-Stock Radar",
                                    findText(workspace, "STOCK AGING & DEAD-STOCK RADAR"));
                        }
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

        // The viewport assertions do not depend on animated polish. Disable decorative
        // arcade motion and haptics in this instrumentation process to keep the emulator
        // graphics/memory budget stable while several game pages are measured.
        context.getSharedPreferences("pt_global_preferences", android.content.Context.MODE_PRIVATE)
                .edit().putBoolean("reduced_motion", true).putBoolean("haptics_enabled", false).apply();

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
                    workspace.render("game_online");
                    assertTrue("Native Game Zone must expose the Online Friendly Arena",
                            containsText(workspace, "ONLINE FRIENDLY ARENA"));
                    assertFalse("Online Friendly Arena must not show a render-failure panel",
                            containsText(workspace, "This section could not be opened"));
                    assertNotNull("Online Arena must list Ludo Pro as a multiplayer game",
                            findText(workspace, "LUDO PRO · 2–4 PLAYER ARENA"));
                    assertNotNull("Online Arena must open Ludo's dedicated 2/3/4-player rooms",
                            findText(workspace, "OPEN LUDO PRO ARENA · 2 / 3 / 4 PLAYERS"));
                    View fullBoard = findByDescription(workspace,
                            "Full-size PRIME TRADE head-to-head chess and board-game arena. The board scales to the phone screen width.");
                    assertNotNull("Online Friendly Arena must provide its full-size scalable board", fullBoard);
                    int minimumBoardHeight = Math.round(320
                            * activity.getResources().getDisplayMetrics().density);
                    assertTrue("Online board must not fall back to the old 340dp fixed mini-board",
                            fullBoard.getLayoutParams().height >= minimumBoardHeight);
                    assertNotNull("Online Arena must provide private two-player chat",
                            findByDescription(workspace,
                                    "Private two-player match text chat. Only invited players can view and send messages."));
                    assertNotNull("Private chat must provide a message composer",
                            findByDescription(workspace, "Write a private message to your match opponent."));
                    assertNotNull("Private chat must provide a secure Send action",
                            findByDescription(workspace, "Send a private message to the opponent in this match."));
                    View openLudoArena = findText(workspace,
                            "OPEN LUDO PRO ARENA · 2 / 3 / 4 PLAYERS");
                    assertNotNull("Online Arena must expose the Ludo launch button", openLudoArena);
                    openLudoArena.performClick();
                    assertNotNull("Tapping Ludo must keep the Native Workspace alive",
                            findText(workspace, "LUDO NATIVE ARENA"));
                    assertNotNull("Ludo Arena must offer a two-player private room",
                            findText(workspace, "CREATE 2-PLAYER ARENA"));
                    assertNotNull("Ludo Arena must offer a three-player private room",
                            findText(workspace, "CREATE 3-PLAYER ARENA"));
                    assertNotNull("Ludo Arena must offer a four-player private room",
                            findText(workspace, "CREATE 4-PLAYER ARENA"));
                    workspace.render("game");
                    assertNotNull("Game Zone must show Snake", findText(workspace, "PRIME SNAKE"));
                    assertNotNull("Game Zone must show Block Puzzle", findText(workspace, "BLOCK PUZZLE"));
                    assertNotNull("Game Zone must show Sort Puzzle", findText(workspace, "SORT PUZZLE"));
                    assertNotNull("Game Zone must show Word Connect", findText(workspace, "WORD CONNECT"));
                    assertNotNull("Game Zone must show Chess Pro", findText(workspace, "CHESS PRO"));
                    assertNotNull("Game Zone must show Tic-Tac-Toe Arena", findText(workspace, "TIC-TAC-TOE ARENA"));
                    assertNotNull("Game Zone must show Minesweeper Pro", findText(workspace, "MINESWEEPER PRO"));
                    assertNotNull("Game Zone must show Lights Out", findText(workspace, "LIGHTS OUT"));
                    assertNotNull("Game Zone must show Tap Rush Reflex", findText(workspace, "TAP RUSH REFLEX"));

                    Field appBarField = NativeWorkspaceView.class.getDeclaredField("appBar");
                    Field navField = NativeWorkspaceView.class.getDeclaredField("bottomNav");
                    appBarField.setAccessible(true);
                    navField.setAccessible(true);
                    assertEquals("Top app bar should hide in Game Zone", View.GONE,
                            ((View) appBarField.get(workspace)).getVisibility());
                    assertEquals("Bottom navigation should hide in Game Zone", View.GONE,
                            ((View) navField.get(workspace)).getVisibility());

                    // Tap Rush must open its native five-round reaction board.
                    workspace.render("game_reflex");
                    assertNotNull("Tap Rush must expose its native reaction board",
                            findByDescription(workspace,
                                    "Tap Rush Reflex five-round reaction training game. Wait for green, then tap the large target."));
                    View reflexTarget = findByDescription(workspace,
                            "Tap Rush Reflex. START TEST. TAP TO BEGIN");
                    assertNotNull("Tap Rush must expose its start target", reflexTarget);
                    reflexTarget.performClick();
                    assertNotNull("Tap Rush must enter the wait-for-green state",
                            findByDescription(workspace,
                                    "Tap Rush Reflex. WAIT FOR GREEN. DO NOT TAP YET"));
                    reflexTarget.performClick();
                    assertNotNull("An early tap must be recorded as a false start with a penalty",
                            findByDescription(workspace,
                                    "Tap Rush Reflex. FALSE START. +1,500 ms PENALTY"));

                    // Chess is viewed straight down at 90 degrees: no diagonal table tilt or camera orbit.
                    workspace.render("game_chess");
                    assertNotNull("Chess must expose the straight 90-degree top-down board",
                            findByDescription(workspace,
                                    "PRIME TRADE 90-degree top-down chessboard with raised 3D pieces. Tap a piece and then a highlighted square to move. Drag a piece onto a legal square or pinch to resize the board."));
                    assertNotNull("Chess must expose a normal board flip control",
                            findByDescription(workspace, "⇄  FLIP BOARD"));
                    assertEquals("360-degree camera slider must be absent", null,
                            findByDescription(workspace, "Rotate the chessboard camera from zero to 360 degrees"));

                    String[] nativeNewGameSections = {"game_tictactoe", "game_mines", "game_lights"};
                    String[] nativeNewGameBoards = {
                            "TIC-TAC-TOE ARENA playable touch board",
                            "MINESWEEPER PRO playable touch board",
                            "LIGHTS OUT playable touch board"
                    };
                    for (int i = 0; i < nativeNewGameSections.length; i++) {
                        workspace.render(nativeNewGameSections[i]);
                        assertNotNull(nativeNewGameSections[i] + " must open a populated playable board",
                                findByDescription(workspace, nativeNewGameBoards[i]));
                    }

                    // Block Puzzle must expose the advanced controls on a real attached device.
                    workspace.render("game_block");
                    assertNotNull("Block Puzzle must expose its responsive 10 by 10 board",
                            findByDescription(workspace,
                                    "Block Puzzle 10 by 10 board. Select a piece, then tap its top-left placement cell."));
                    assertNotNull("Block Puzzle must expose Smart Auto-Place",
                            findByDescription(workspace,
                                    "Smart auto-place the available block in the best valid position to clear a line when possible."));
                    assertNotNull("Block Puzzle tray must support drag-to-place",
                            findByDescription(workspace,
                                    "Three available block shapes. Tap to select a shape or drag it onto the board to place it."));

                    // Word Connect must expose both manual tap-to-build and swipe controls.
                    workspace.render("game_word");
                    assertNotNull("Word Connect must expose Submit Word",
                            findText(workspace, "✓  SUBMIT WORD"));
                    assertNotNull("Word Connect must expose its interactive letter wheel",
                            findByDescription(workspace,
                                    "Letter buttons. Tap letters one by one, then press Submit Word. Or swipe across letters to submit a word."));

                    // Open the Snake child page to verify its actual board and touch controls.
                    workspace.render("game_snake");
                    View backToHub = findByDescription(workspace, "Back to PRIME TRADE Game Zone");
                    assertNotNull("A game child must provide a route back to Game Zone", backToHub);
                } catch (Exception error) {
                    throw new AssertionError("Game Zone navigation setup failed.", error);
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
                    assertNotNull("Snake LCD board must exist on the Snake page", board);
                    assertNotNull("Snake direction controls must exist", down);
                    assertTrue("LCD board must have a non-zero measured height", board.getHeight() > 0);
                    assertTrue("Down control must have a non-zero measured height", down.getHeight() > 0);

                    Rect bounds = new Rect();
                    boolean boardFullyVisible = board.getGlobalVisibleRect(bounds)
                            && bounds.height() == board.getHeight();
                    assertTrue("Snake LCD board must be fully visible without scrolling. boardHeight="
                                    + board.getHeight() + "px, visibleHeight=" + bounds.height()
                                    + "px, workspaceHeight=" + workspace.getHeight() + "px"
                                    + ", screenHeightDp=" + activity.getResources().getConfiguration().screenHeightDp,
                            boardFullyVisible);
                    boolean downFullyVisible = down.getGlobalVisibleRect(bounds)
                            && bounds.height() == down.getHeight();
                    assertTrue("Snake direction control must be fully visible with the board. controlHeight="
                                    + down.getHeight() + "px, visibleHeight=" + bounds.height()
                                    + "px, workspaceHeight=" + workspace.getHeight() + "px",
                            downFullyVisible);

                    View backToHub = findByDescription(workspace, "Back to PRIME TRADE Game Zone");
                    assertNotNull("Snake page back arrow must return to Game Zone", backToHub);
                    backToHub.performClick();
                    assertNotNull("Returning from Snake must show the Game Zone hub",
                            findText(workspace, "BLOCK PUZZLE"));

                    Field appBarField = NativeWorkspaceView.class.getDeclaredField("appBar");
                    Field navField = NativeWorkspaceView.class.getDeclaredField("bottomNav");
                    appBarField.setAccessible(true);
                    navField.setAccessible(true);
                    assertEquals("Top app bar stays hidden in the Game Zone hub", View.GONE,
                            ((View) appBarField.get(workspace)).getVisibility());
                    assertEquals("Bottom navigation stays hidden in the Game Zone hub", View.GONE,
                            ((View) navField.get(workspace)).getVisibility());

                    View exitGameZone = findByDescription(workspace, "Back to PRIME TRADE workspace");
                    assertNotNull("Game Zone must provide a route back to the business workspace", exitGameZone);
                    exitGameZone.performClick();
                    assertEquals("Top app bar must return after leaving Game Zone", View.VISIBLE,
                            ((View) appBarField.get(workspace)).getVisibility());
                    assertEquals("Bottom navigation must return after leaving Game Zone", View.VISIBLE,
                            ((View) navField.get(workspace)).getVisibility());

                    workspace.setAppUpdateInfo("Mandatory update", "1.13.22",
                            "Security update required", true, true);
                    assertTrue("A mandatory update must take over the entire workspace",
                            containsText(workspace, "Update required to continue"));
                    assertTrue("The required signed update action must be visible",
                            containsText(workspace, "Download required update"));
                    assertEquals("App bar must not offer a bypass from mandatory update",
                            View.GONE, ((View) appBarField.get(workspace)).getVisibility());
                    assertEquals("Bottom navigation must not offer a bypass from mandatory update",
                            View.GONE, ((View) navField.get(workspace)).getVisibility());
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

    private static View findText(View view, String expected) {
        if (view instanceof android.widget.TextView) {
            CharSequence value = ((android.widget.TextView) view).getText();
            if (value != null && expected.contentEquals(value.toString())) return view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findText(group.getChildAt(i), expected);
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
