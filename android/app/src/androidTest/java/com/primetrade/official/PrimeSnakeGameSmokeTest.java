package com.primetrade.official;

import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.assertNotNull;

@RunWith(AndroidJUnit4.class)
public final class PrimeSnakeGameSmokeTest {
    @Test
    public void dashboardQuickBreakPlayOpensAndStartsGameWithoutCrashing() {
        android.content.Context context =
                InstrumentationRegistry.getInstrumentation().getTargetContext();
        AuthVault.clear(context);
        Intent launch = new Intent(context, MainActivity.class);
        launch.putExtra("pt_test_skip_startup_lock", true);

        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(launch)) {
            scenario.onActivity(activity -> {
                OfflineStore store = new OfflineStore(activity);
                NativeWorkspaceView workspace = new NativeWorkspaceView(
                        activity,
                        store,
                        () -> { },
                        () -> { },
                        () -> { },
                        () -> { },
                        customerId -> { },
                        (path, method, body, callback) -> callback.complete(null, "UI smoke test"),
                        (documentType, callback) -> callback.complete(0, "UI smoke test"),
                        callback -> callback.complete(null, "UI smoke test"),
                        () -> { },
                        () -> { },
                        () -> { },
                        section -> { });

                activity.setContentView(workspace);
                View play = findByDescription(workspace, "Open the offline Prime Snake game");
                assertNotNull("Dashboard Quick Break PLAY button must be present", play);
                play.performClick();

                View start = findByDescription(workspace, "Start or continue Prime Snake");
                assertNotNull("Prime Snake start control must be present after Quick Break opens", start);
                start.performClick();
            });

            // The game deliberately posts a movement tick continuously, so the main
            // looper never becomes idle while gameplay is active. Let it run briefly on
            // the test thread, then use ActivityScenario to detach it and stop its Handler.
            try {
                Thread.sleep(350L);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new AssertionError("Game UI smoke test was interrupted.", interrupted);
            }

            scenario.onActivity(activity -> {
                View root = activity.findViewById(android.R.id.content);
                assertNotNull("Activity must remain alive after opening and starting the game", root);
                // Detach the game so its animation callback is stopped before the test exits.
                activity.setContentView(new View(activity));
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
}
