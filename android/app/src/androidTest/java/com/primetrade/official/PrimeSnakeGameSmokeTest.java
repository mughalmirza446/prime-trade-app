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
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public final class PrimeSnakeGameSmokeTest {
    @Test
    public void gameScreenRendersAndStartsWithoutCrashing() {
        android.content.Context context =
                InstrumentationRegistry.getInstrumentation().getTargetContext();
        AuthVault.clear(context);
        Intent launch = new Intent(context, MainActivity.class);
        launch.putExtra("pt_test_skip_startup_lock", true);
        launch.putExtra("pt_test_skip_ads", true);

        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(launch)) {
            scenario.onActivity(activity -> {
                PrimeSnakeGameView game = new PrimeSnakeGameView(activity);
                activity.setContentView(game);

                View board = findByDescription(game, "Prime Snake 20-level game board. Swipe up, down, left or right to steer.");
                assertNotNull("The full game LCD/board must be present", board);
                assertNotNull("The UP control must be present", findByDescription(game, "Move up"));
                assertNotNull("The DOWN control must be present", findByDescription(game, "Move down"));
                assertNotNull("The LEFT control must be present", findByDescription(game, "Move left"));
                assertNotNull("The RIGHT control must be present", findByDescription(game, "Move right"));
                assertTrue("The responsive board must receive a real height", board.getLayoutParams().height > 0);
                View start = findByDescription(game, "Start or continue Prime Snake");
                assertNotNull("Prime Snake START control must be present", start);
                start.performClick();
            });

            // Let two normal game ticks and the first board draw execute.
            // Do not wait for an idle looper: the Snake loop continuously schedules ticks.
            try {
                Thread.sleep(350L);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new AssertionError("Game UI smoke test was interrupted.", interrupted);
            }

            scenario.onActivity(activity -> {
                View root = activity.findViewById(android.R.id.content);
                assertNotNull("Activity must remain alive after opening and starting Prime Snake", root);
                // Detaching the view stops its Handler callback before the test exits.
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
