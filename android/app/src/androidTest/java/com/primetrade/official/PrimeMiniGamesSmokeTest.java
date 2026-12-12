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
public final class PrimeMiniGamesSmokeTest {
    @Test
    public void allThreeNewNativeGamesRenderOnDevice() {
        android.content.Context context =
                InstrumentationRegistry.getInstrumentation().getTargetContext();
        AuthVault.clear(context);
        Intent launch = new Intent(context, MainActivity.class);
        launch.putExtra("pt_test_skip_startup_lock", true);
        launch.putExtra("pt_test_skip_ads", true);

        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(launch)) {
            scenario.onActivity(activity -> {
                PrimeBlockPuzzleGameView block = new PrimeBlockPuzzleGameView(activity);
                activity.setContentView(block);
                View blockBoard = findByDescription(block,
                        "Block Puzzle 10 by 10 board. Select a piece, then tap its top-left placement cell.");
                assertNotNull("Block Puzzle board should render", blockBoard);
                assertTrue("Block Puzzle board should be laid out", blockBoard.getLayoutParams().height > 0);

                PrimeSortPuzzleGameView sort = new PrimeSortPuzzleGameView(activity);
                activity.setContentView(sort);
                View sortBoard = findByDescription(sort,
                        "Sort Puzzle colour tubes. Tap a tube and tap an empty or matching tube, or drag a tube directly onto a valid destination.");
                assertNotNull("Sort Puzzle tubes should render", sortBoard);
                assertTrue("Sort Puzzle board should have a visible touch area",
                        sortBoard.getLayoutParams().height > 0);

                PrimeWordConnectGameView words = new PrimeWordConnectGameView(activity);
                activity.setContentView(words);
                View wheel = findByDescription(words,
                        "Letter buttons. Tap letters one by one, then press Submit Word. Or swipe across letters to submit a word.");
                assertNotNull("Word Connect letter wheel should render", wheel);
            });
            scenario.onActivity(activity -> activity.setContentView(new View(activity)));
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
