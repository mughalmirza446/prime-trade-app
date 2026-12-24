package com.primetrade.official;

import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;

import org.json.JSONObject;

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
    public void allNewNativeGameBoardsRenderOnDevice() {
        android.content.Context context =
                InstrumentationRegistry.getInstrumentation().getTargetContext();
        AuthVault.clear(context);
        Intent launch = new Intent(context, MainActivity.class);
        launch.putExtra("pt_test_skip_startup_lock", true);
        launch.putExtra("pt_test_skip_ads", true);

        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(launch)) {
            scenario.onActivity(activity -> {
                NativeWorkspaceView.RemoteAction localFakeRemote = (path, method, body, callback) ->
                        callback.complete(new JSONObject(), null);
                PrimeFriendlyArenaView arena = new PrimeFriendlyArenaView(activity, localFakeRemote, () -> { });
                activity.setContentView(arena);
                assertNotNull("Android Quick Match control should render",
                        findByDescription(arena, "Quick Match. Find the fastest available PRIME TRADE opponent for the selected game."));
                assertNotNull("Android Ranked Match control should render",
                        findByDescription(arena, "Ranked Match. Find a PRIME TRADE opponent with a closer skill rating."));
                assertNotNull("Android Tournament Hub control should render",
                        findByDescription(arena, "Open PRIME TRADE Tournament Hub to create tournaments, join events and manage round brackets."));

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

                String[] codes = {"merge", "memory", "sudoku", "tetris", "connect", "checkers"};
                String[] boardDescriptions = {
                        "2048 board. Swipe in any direction or use arrow controls to combine matching number tiles.",
                        "Memory Match card grid. Tap cards to reveal and match pairs.",
                        "Sudoku 9 by 9 grid. Select a cell, then use the number pad.",
                        "Tetris 10 by 20 falling block arena. Use move, rotate and drop controls.",
                        "Connect Four 7 by 6 board. Tap a column to drop your counter.",
                        "Checkers 8 by 8 board. Select a piece and tap a legal destination."
                };
                for (int i = 0; i < codes.length; i++) {
                    PrimeExpandedGamesView expanded = new PrimeExpandedGamesView(activity, codes[i]);
                    activity.setContentView(expanded);
                    View board = findByDescription(expanded, boardDescriptions[i]);
                    assertNotNull(codes[i] + " gameplay board should render", board);
                    assertTrue(codes[i] + " gameplay board should have a touch area",
                            board.getLayoutParams().height > 0);
                }

                String[] newCodes = {"tictactoe", "mines", "lights"};
                String[] newBoardDescriptions = {
                        "TIC-TAC-TOE ARENA playable touch board",
                        "MINESWEEPER PRO playable touch board",
                        "LIGHTS OUT playable touch board"
                };
                for (int i = 0; i < newCodes.length; i++) {
                    PrimeNewGamesView game = new PrimeNewGamesView(activity, newCodes[i]);
                    activity.setContentView(game);
                    View gameBoard = findByDescription(game, newBoardDescriptions[i]);
                    assertNotNull(newCodes[i] + " game board must render with real gameplay", gameBoard);
                    assertTrue(newCodes[i] + " board must have a visible touch area",
                            gameBoard.getLayoutParams().height > 0);
                }

                String[] sportsCodes = {"snooker", "racing"};
                String[] sportsDescriptions = {
                        "SNOOKER PRO interactive sports game board.",
                        "CAR RACING PRO interactive sports game board."
                };
                for (int i = 0; i < sportsCodes.length; i++) {
                    PrimeSportsGamesView sports = new PrimeSportsGamesView(
                            activity, sportsCodes[i], (gameCode, gameTitle, score, levelReached, unlockedTo, won) -> { },
                            localFakeRemote);
                    activity.setContentView(sports);
                    View sportsBoard = findByDescription(sports, sportsDescriptions[i]);
                    assertNotNull(sportsCodes[i] + " native sports board should render", sportsBoard);
                    assertTrue(sportsCodes[i] + " canvas should have a visible touch area",
                            sportsBoard.getLayoutParams().height > 0);
                }

                // Ludo regression path: construct the native arena, tap Offline Quick Play,
                // draw the 15x15 board, then tap Roll Dice without leaving the Activity.
                PrimeLudoArenaView ludo = new PrimeLudoArenaView(activity, localFakeRemote);
                activity.setContentView(ludo);
                android.widget.TextView offlineStart = findTextContaining(ludo, "PLAY OFFLINE");
                assertNotNull("Ludo must expose its offline start control", offlineStart);
                offlineStart.performClick();
                View ludoBoard = findByDescription(ludo,
                        "PRIME TRADE Ludo 15 by 15 board. Tap a highlighted pawn to move it.");
                assertNotNull("Ludo must create its native board after starting a match", ludoBoard);
                android.widget.TextView rollDice = findTextContaining(ludo, "ROLL DICE");
                assertNotNull("Ludo must expose its on-screen dice control", rollDice);
                rollDice.performClick();
                assertNotNull("Ludo must update its dice after a touch action",
                        findByDescriptionContaining(ludo, "Ludo dice result"));
            });
            scenario.onActivity(activity -> activity.setContentView(new View(activity)));
        }
    }

    private static android.widget.TextView findTextContaining(View view, String fragment) {
        if (view instanceof android.widget.TextView) {
            android.widget.TextView textView = (android.widget.TextView) view;
            if (textView.getText() != null && textView.getText().toString().contains(fragment)) return textView;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                android.widget.TextView found = findTextContaining(group.getChildAt(i), fragment);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static View findByDescriptionContaining(View view, String fragment) {
        if (String.valueOf(view.getContentDescription()).contains(fragment)) return view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findByDescriptionContaining(group.getChildAt(i), fragment);
                if (found != null) return found;
            }
        }
        return null;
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
