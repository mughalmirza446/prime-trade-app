package com.primetrade.official;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Six additional native Game Zone titles mirrored from PRIME TRADE Web Game Zone.
 *
 * All progress is stored in a dedicated game-only SharedPreferences file. No business
 * tables, invoices, customer records, finance records, or network permissions are used.
 */
final class PrimeExpandedGamesView extends LinearLayout {
    private static final String PREFS = "pt_expanded_game_progress_v1";
    private static final int MAX_LEVEL = 100;
    private static final int[][][] TETROMINOES = {
            {{1,1,1,1}},
            {{1,1},{1,1}},
            {{0,1,0},{1,1,1}},
            {{0,1,1},{1,1,0}},
            {{1,1,0},{0,1,1}},
            {{1,0,0},{1,1,1}},
            {{0,0,1},{1,1,1}}
    };
    private static final int[] TILE_COLOURS = {
            0xFF5CCBEA,0xFFFFD477,0xFF9E8CFF,0xFF43D4A5,
            0xFFFF8E9A,0xFF6EA8FF,0xFFFFA65B,0xFF7DE0D2,
            0xFFC49BFF,0xFFE8CF75,0xFF69B9D8,0xFFFF9B69
    };

    private final String gameCode;
    private final SharedPreferences preferences;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Random random;
    private final BoardView boardView;
    private PrimeGameViewport.Tracker viewportTracker;
    private final TextView levelValue;
    private final TextView scoreValue;
    private final TextView bestValue;
    private final TextView tierValue;
    private final TextView messageView;
    private final TextView nextButton;
    private int level;
    private int unlocked;
    private int score;
    private int best;
    private boolean finished;
    private boolean paused;
    private long seed;
    private MergeEngine merge;
    private MemoryState memory;
    private SudokuEngine sudoku;
    private TetrisEngine tetris;
    private ConnectEngine connect;
    private CheckersEngine checkers;
    private int selectedRow = -1;
    private int selectedCol = -1;
    private boolean versusComputer = true;
    private int firstMemoryCard = -1;
    private boolean memoryLocked;
    private Runnable memoryFlipBack;
    private Runnable gravityTick;

    PrimeExpandedGamesView(Context context, String code) {
        super(context);
        if (!Arrays.asList("merge","memory","sudoku","tetris","connect","checkers").contains(code)) {
            throw new IllegalArgumentException("Unknown PRIME TRADE extended game: " + code);
        }
        gameCode = code;
        preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        level = clamp(preferences.getInt(gameCode + "_level", 1), 1, MAX_LEVEL);
        unlocked = clamp(preferences.getInt(gameCode + "_unlocked", level), 1, MAX_LEVEL);
        // Resume at the highest unlocked stage, even if the app closed just after a win.
        level = Math.max(level, unlocked);
        best = Math.max(0, preferences.getInt(gameCode + "_best", 0));
        seed = System.currentTimeMillis() ^ (code.hashCode() * 7919L) ^ (level * 104729L);
        random = new Random(seed);
        setOrientation(VERTICAL);
        setPadding(PrimeGameUi.dp(context, 3), PrimeGameUi.dp(context, 4),
                PrimeGameUi.dp(context, 3), PrimeGameUi.dp(context, 10));
        setBackground(PrimeGameUi.gradient(context, 0xFFF4F8FC, 0xFFE7F0F7, 0xFFD3E0EA, 20));
        setContentDescription(gameTitle() + " native game screen with 100 progressive campaign levels.");

        LinearLayout hero = PrimeGameUi.panel(context, PrimeGameUi.NAVY2, PrimeGameUi.NAVY,
                0xFF477B9A, 18);
        hero.setPadding(PrimeGameUi.dp(context, 15), PrimeGameUi.dp(context, 14),
                PrimeGameUi.dp(context, 15), PrimeGameUi.dp(context, 13));
        TextView eyebrow = PrimeGameUi.text(context, "PRIME TRADE  /  ULTRA ARCADE", 8, 0xFF91DDF1, true);
        eyebrow.setLetterSpacing(.15f);
        hero.addView(eyebrow);
        TextView title = PrimeGameUi.text(context, gameTitle(), 20, Color.WHITE, true);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(-1, -2);
        titleLp.topMargin = PrimeGameUi.dp(context, 5);
        hero.addView(title, titleLp);
        TextView description = PrimeGameUi.text(context, gameDescription(), 10, 0xFFD6EAF5, false);
        LinearLayout.LayoutParams descriptionLp = new LinearLayout.LayoutParams(-1, -2);
        descriptionLp.topMargin = PrimeGameUi.dp(context, 5);
        hero.addView(description, descriptionLp);
        addView(hero, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout stats = new LinearLayout(context);
        stats.setOrientation(HORIZONTAL);
        stats.setWeightSum(3f);
        levelValue = PrimeGameUi.text(context, "", 19, Color.WHITE, true);
        scoreValue = PrimeGameUi.text(context, "", 19, Color.WHITE, true);
        bestValue = PrimeGameUi.text(context, "", 19, Color.WHITE, true);
        addStat(stats, "LEVEL", levelValue, PrimeGameUi.GOLD);
        addStat(stats, "SCORE", scoreValue, PrimeGameUi.SKY);
        addStat(stats, "BEST", bestValue, PrimeGameUi.GREEN);
        LinearLayout.LayoutParams statsLp = new LinearLayout.LayoutParams(-1, -2);
        statsLp.topMargin = PrimeGameUi.dp(context, 10);
        addView(stats, statsLp);

        tierValue = PrimeGameUi.text(context, "", 9, 0xFF24526B, true);
        tierValue.setGravity(android.view.Gravity.CENTER);
        tierValue.setPadding(PrimeGameUi.dp(context, 10), PrimeGameUi.dp(context, 9),
                PrimeGameUi.dp(context, 10), PrimeGameUi.dp(context, 9));
        tierValue.setBackground(PrimeGameUi.gradient(context, 0xFFE5F6FB, 0xFFD6EDF5, 0xFFB7DCE9, 12));
        LinearLayout.LayoutParams tierLp = new LinearLayout.LayoutParams(-1, -2);
        tierLp.topMargin = PrimeGameUi.dp(context, 8);
        addView(tierValue, tierLp);

        boardView = new BoardView(context);
        boardView.setFocusable(true);
        boardView.setMinimumHeight(PrimeGameUi.dp(context, "tetris".equals(code) ? 240 : 220));
        boardView.setContentDescription(boardDescription());
        boardView.setBackground(PrimeGameUi.gradient(context, 0xFF102B45, 0xFF07192B, 0xFF3C708E, 18));
        LinearLayout.LayoutParams boardLp = new LinearLayout.LayoutParams(-1,
                PrimeGameUi.dp(context, responsiveBoardHeightDp()));
        boardLp.topMargin = PrimeGameUi.dp(context, 10);
        addView(boardView, boardLp);

        messageView = PrimeGameUi.text(context, "", 11, 0xFF31556D, true);
        messageView.setGravity(android.view.Gravity.CENTER);
        messageView.setPadding(PrimeGameUi.dp(context, 8), PrimeGameUi.dp(context, 10),
                PrimeGameUi.dp(context, 8), PrimeGameUi.dp(context, 7));
        addView(messageView, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout controls = new LinearLayout(context);
        controls.setOrientation(VERTICAL);
        controls.setPadding(0, PrimeGameUi.dp(context, 2), 0, 0);
        addView(controls, new LinearLayout.LayoutParams(-1, -2));
        buildControls(controls);

        nextButton = PrimeGameUi.button(context, "NEXT LEVEL  →", 0xFF1EAF87,
                Color.WHITE, this::nextLevel);
        nextButton.setVisibility(View.GONE);
        LinearLayout.LayoutParams nextLp = new LinearLayout.LayoutParams(-1, PrimeGameUi.dp(context, 46));
        nextLp.topMargin = PrimeGameUi.dp(context, 8);
        addView(nextButton, nextLp);

        resetLevel(false);
        updateHud();
        viewportTracker = new PrimeGameViewport.Tracker(this, this::applyResponsiveLayout);
    }

    private int desiredBoardHeightDp() {
        return "tetris".equals(gameCode) ? 410 : "memory".equals(gameCode) ? 365 : 335;
    }

    private int responsiveBoardHeightDp() {
        return PrimeGameViewport.adaptiveSquareDp(
                PrimeGameViewport.widthDp(this), PrimeGameViewport.heightDp(this),
                220, desiredBoardHeightDp(), 390);
    }

    private void applyResponsiveLayout() {
        LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) boardView.getLayoutParams();
        int target = PrimeGameUi.dp(getContext(), responsiveBoardHeightDp());
        if (params.height != target) { params.height = target; boardView.setLayoutParams(params); }
    }

    static int campaignLevelCount() { return MAX_LEVEL; }

    static String tierName(int value) {
        int n = clamp(value, 1, MAX_LEVEL);
        if (n <= 10) return "BASIC  ·  LEVELS 01–10";
        if (n <= 25) return "INTERMEDIATE  ·  LEVELS 11–25";
        if (n <= 40) return "ADVANCED  ·  LEVELS 26–40";
        if (n <= 55) return "EXPERT  ·  LEVELS 41–55";
        if (n <= 75) return "HARD  ·  LEVELS 56–75";
        if (n <= 90) return "MASTER  ·  LEVELS 76–90";
        return "LEGENDARY  ·  LEVELS 91–100";
    }

    static int memoryPairsForLevel(int value) {
        int n = clamp(value, 1, MAX_LEVEL);
        if (n <= 10) return 6;
        if (n <= 25) return 8;
        if (n <= 40) return 10;
        if (n <= 55) return 12;
        if (n <= 75) return 15;
        if (n <= 90) return 18;
        return 20;
    }

    static int sudokuBlanksForLevel(int value) {
        int n = clamp(value, 1, MAX_LEVEL);
        if (n <= 10) return 34 + (n - 1);
        if (n <= 25) return 43 + (n - 11);
        if (n <= 40) return 50 + (n - 26) / 2;
        if (n <= 55) return 58 + (n - 41) / 3;
        if (n <= 75) return 63 + (n - 56) / 4;
        if (n <= 90) return 68 + (n - 76) / 5;
        return 72;
    }

    static int connectSearchDepth(int value) {
        int n = clamp(value, 1, MAX_LEVEL);
        if (n <= 10) return 1;
        if (n <= 25) return 2;
        if (n <= 40) return 3;
        if (n <= 55) return 4;
        if (n <= 75) return 5;
        return 6;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private String gameTitle() {
        switch (gameCode) {
            case "merge": return "2048 MERGE";
            case "memory": return "MEMORY MATCH";
            case "sudoku": return "SUDOKU PRO";
            case "tetris": return "TETRIS PRO";
            case "connect": return "CONNECT FOUR";
            default: return "CHECKERS PRO";
        }
    }

    private String gameDescription() {
        switch (gameCode) {
            case "merge": return "Combine matching tiles, reach the target and unlock the next campaign rank.";
            case "memory": return "Match every pair. More cards, tighter move targets and tougher stages as you advance.";
            case "sudoku": return "A generated 9×9 logic challenge with verified solution, hints and progressive difficulty.";
            case "tetris": return "Rotate crystal blocks, clear lines and survive increasingly fast arcade stages.";
            case "connect": return "Connect four counters against a smarter opponent, or switch to local two-player mode.";
            default: return "Full checkers rules: mandatory captures, multi-jumps, kings and a rising opponent challenge.";
        }
    }

    private String boardDescription() {
        switch (gameCode) {
            case "merge": return "2048 board. Swipe in any direction or use arrow controls to combine matching number tiles.";
            case "memory": return "Memory Match card grid. Tap cards to reveal and match pairs.";
            case "sudoku": return "Sudoku 9 by 9 grid. Select a cell, then use the number pad.";
            case "tetris": return "Tetris 10 by 20 falling block arena. Use move, rotate and drop controls.";
            case "connect": return "Connect Four 7 by 6 board. Tap a column to drop your counter.";
            default: return "Checkers 8 by 8 board. Select a piece and tap a legal destination.";
        }
    }

    private void addStat(LinearLayout parent, String caption, TextView value, int accent) {
        LinearLayout tile = PrimeGameUi.stat(getContext(), caption, value, accent);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                PrimeGameUi.dp(getContext(), 73), 1f);
        lp.setMargins(PrimeGameUi.dp(getContext(), 3), 0,
                PrimeGameUi.dp(getContext(), 3), 0);
        parent.addView(tile, lp);
    }

    private void buildControls(LinearLayout host) {
        if ("merge".equals(gameCode)) {
            addControlRow(host, new String[]{"←","↑","↓","→"}, new Runnable[]{
                    () -> moveMerge(2), () -> moveMerge(0), () -> moveMerge(1), () -> moveMerge(3)});
        } else if ("memory".equals(gameCode)) {
            addControlRow(host, new String[]{"SHUFFLE / RESTART","REVEAL ONE"}, new Runnable[]{
                    () -> resetLevel(false), this::hintMemory});
        } else if ("sudoku".equals(gameCode)) {
            for (int row = 0; row < 2; row++) {
                LinearLayout keypad = new LinearLayout(getContext());
                keypad.setOrientation(HORIZONTAL);
                for (int n = row == 0 ? 1 : 6; n <= (row == 0 ? 5 : 9); n++) {
                    final int digit = n;
                    addButton(keypad, String.valueOf(n), 0xFF1C496B, Color.WHITE,
                            () -> enterSudokuNumber(digit), 1f);
                }
                host.addView(keypad, new LinearLayout.LayoutParams(-1, PrimeGameUi.dp(getContext(), 43)));
            }
            addControlRow(host, new String[]{"ERASE","HINT","CHECK"}, new Runnable[]{
                    () -> enterSudokuNumber(0), this::hintSudoku, this::checkSudoku});
        } else if ("tetris".equals(gameCode)) {
            addControlRow(host, new String[]{"◀ LEFT","ROTATE","RIGHT ▶"}, new Runnable[]{
                    () -> tetrisMove(-1), this::tetrisRotate, () -> tetrisMove(1)});
            addControlRow(host, new String[]{"SOFT DROP","HARD DROP","PAUSE"}, new Runnable[]{
                    this::tetrisSoftDrop, this::tetrisHardDrop, this::togglePause});
        } else if ("connect".equals(gameCode)) {
            addControlRow(host, new String[]{"CHALLENGE MODE","TWO PLAYERS","RESTART"}, new Runnable[]{
                    () -> setVersusComputer(true), () -> setVersusComputer(false), () -> resetLevel(false)});
        } else {
            addControlRow(host, new String[]{"CHALLENGE MODE","TWO PLAYERS","RESTART"}, new Runnable[]{
                    () -> setVersusComputer(true), () -> setVersusComputer(false), () -> resetLevel(false)});
        }
        if (!"memory".equals(gameCode) && !"sudoku".equals(gameCode)
                && !"tetris".equals(gameCode) && !"connect".equals(gameCode)
                && !"checkers".equals(gameCode)) {
            addControlRow(host, new String[]{"RESTART"}, new Runnable[]{() -> resetLevel(false)});
        }
    }

    private void addControlRow(LinearLayout host, String[] labels, Runnable[] actions) {
        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(HORIZONTAL);
        for (int i = 0; i < labels.length; i++) {
            addButton(row, labels[i], (i == 1 && labels.length == 3)
                    ? 0xFF1BAA8E : 0xFF1E4565, Color.WHITE, actions[i], 1f);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, PrimeGameUi.dp(getContext(), 45));
        lp.topMargin = PrimeGameUi.dp(getContext(), 5);
        host.addView(row, lp);
    }

    private void addButton(LinearLayout row, String label, int bg, int fg,
            Runnable action, float weight) {
        TextView button = PrimeGameUi.button(getContext(), label, bg, fg, action);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, weight);
        lp.setMargins(PrimeGameUi.dp(getContext(), 3), 0,
                PrimeGameUi.dp(getContext(), 3), 0);
        row.addView(button, lp);
    }

    private void resetLevel(boolean next) {
        finished = false;
        paused = false;
        score = 0;
        selectedRow = -1;
        selectedCol = -1;
        firstMemoryCard = -1;
        memoryLocked = false;
        if (memoryFlipBack != null) handler.removeCallbacks(memoryFlipBack);
        memoryFlipBack = null;
        nextButton.setVisibility(View.GONE);
        seed = System.currentTimeMillis() ^ (gameCode.hashCode() * 7919L) ^ (level * 104729L);
        random.setSeed(seed);
        if ("merge".equals(gameCode)) {
            int target = level <= 10 ? 128 : level <= 25 ? 256 : level <= 40 ? 512
                    : level <= 55 ? 1024 : level <= 75 ? 2048 : level <= 90 ? 4096 : 8192;
            merge = new MergeEngine(target, seed);
            messageView.setText("Reach " + target + " to clear this level.");
        } else if ("memory".equals(gameCode)) {
            memory = new MemoryState(memoryPairsForLevel(level), random);
            messageView.setText(memory.pairs + " pairs · target " + memory.moveLimit + " moves. Match every pair.");
        } else if ("sudoku".equals(gameCode)) {
            sudoku = new SudokuEngine(level, seed);
            messageView.setText("Find every number. Hints available: " + sudoku.hints + ". Tap a cell and choose 1–9.");
        } else if ("tetris".equals(gameCode)) {
            stopGravity();
            tetris = new TetrisEngine(level, seed);
            messageView.setText("Clear " + tetris.lineGoal + " lines to unlock the next level.");
            startGravity();
        } else if ("connect".equals(gameCode)) {
            connect = new ConnectEngine();
            messageView.setText(versusComputer ? "You are red. Connect four before the PRIME TRADE AI." :
                    "Two-player match. Red starts; pass the device after each move.");
        } else if ("checkers".equals(gameCode)) {
            checkers = new CheckersEngine();
            messageView.setText(versusComputer ? "You are red. Captures are mandatory. Beat the PRIME TRADE opponent." :
                    "Two-player match. Red starts; captures are mandatory.");
        }
        boardView.invalidate();
        updateHud();
    }

    private void updateHud() {
        levelValue.setText(level + " / 100");
        scoreValue.setText(String.valueOf(score));
        bestValue.setText(String.valueOf(best));
        tierValue.setText(tierName(level) + "   ·   UNLOCKED " + unlocked + " / 100");
        boardView.invalidate();
    }

    private void setScore(int value) {
        score = Math.max(0, value);
        if (score > best) {
            best = score;
            preferences.edit().putInt(gameCode + "_best", best).apply();
        }
        scoreValue.setText(String.valueOf(score));
        bestValue.setText(String.valueOf(best));
    }

    private void completeLevel(String reason) {
        if (finished) return;
        finished = true;
        stopGravity();
        if (level < MAX_LEVEL) {
            unlocked = Math.max(unlocked, level + 1);
            preferences.edit().putInt(gameCode + "_unlocked", unlocked).apply();
            nextButton.setVisibility(View.VISIBLE);
            messageView.setText("LEVEL " + level + " CLEARED  ✦  " + reason + "  ·  LEVEL " + (level + 1) + " UNLOCKED");
        } else {
            messageView.setText("LEGENDARY CAMPAIGN COMPLETE  ✦  PRIME TRADE ARCADE ELITE!");
        }
        preferences.edit().putInt(gameCode + "_best", best).apply();
        updateHud();
    }

    private void nextLevel() {
        if (!finished || level >= unlocked || level >= MAX_LEVEL) return;
        level++;
        preferences.edit().putInt(gameCode + "_level", level).apply();
        resetLevel(true);
    }

    private void loseLevel(String reason) {
        if (finished) return;
        finished = true;
        stopGravity();
        nextButton.setVisibility(View.GONE);
        messageView.setText(reason + "  ·  RETRY THIS LEVEL OR TRY AGAIN.");
    }

    private void moveMerge(int direction) {
        if (finished || merge == null) return;
        if (!merge.move(direction)) return;
        setScore(merge.score);
        boardView.invalidate();
        if (merge.won) {
            completeLevel("Target tile " + merge.target + " reached");
        } else if (merge.over) {
            loseLevel("No more moves");
        }
    }

    private void handleBoardTap(float x, float y, float width, float height) {
        if (finished) return;
        if ("memory".equals(gameCode)) {
            int columns = memory.columns;
            int rows = memory.rows;
            float pad = PrimeGameUi.dp(getContext(), 13);
            float gap = PrimeGameUi.dp(getContext(), 7);
            float cellW = (width - 2 * pad - (columns - 1) * gap) / columns;
            float cellH = (height - 2 * pad - (rows - 1) * gap) / rows;
            int col = (int) ((x - pad) / (cellW + gap));
            int row = (int) ((y - pad) / (cellH + gap));
            if (row >= 0 && row < rows && col >= 0 && col < columns) flipMemory(row * columns + col);
        } else if ("sudoku".equals(gameCode)) {
            float side = Math.min(width - PrimeGameUi.dp(getContext(), 22), height - PrimeGameUi.dp(getContext(), 22));
            float left = (width - side) / 2f, top = (height - side) / 2f;
            if (x >= left && x <= left + side && y >= top && y <= top + side) {
                selectedCol = clamp((int) ((x - left) / (side / 9f)), 0, 8);
                selectedRow = clamp((int) ((y - top) / (side / 9f)), 0, 8);
                boardView.invalidate();
            }
        } else if ("connect".equals(gameCode)) {
            float pad = PrimeGameUi.dp(getContext(), 14);
            float boardW = width - 2 * pad;
            int col = clamp((int) ((x - pad) / (boardW / 7f)), 0, 6);
            playConnect(col, 1);
        } else if ("checkers".equals(gameCode)) {
            float side = Math.min(width - PrimeGameUi.dp(getContext(), 22), height - PrimeGameUi.dp(getContext(), 22));
            float left = (width - side) / 2f, top = (height - side) / 2f;
            if (x >= left && x <= left + side && y >= top && y <= top + side) {
                int col = clamp((int) ((x - left) / (side / 8f)), 0, 7);
                int row = clamp((int) ((y - top) / (side / 8f)), 0, 7);
                tapCheckers(row, col);
            }
        }
    }

    private void flipMemory(int index) {
        if (memoryLocked || finished || index < 0 || index >= memory.values.length
                || memory.matched[index] || memory.open[index]) return;
        memory.open[index] = true;
        if (firstMemoryCard < 0) {
            firstMemoryCard = index;
        } else {
            int first = firstMemoryCard;
            firstMemoryCard = -1;
            memory.moves++;
            if (memory.values[first] == memory.values[index]) {
                memory.matched[first] = true;
                memory.matched[index] = true;
                memory.matchedPairs++;
                setScore(memory.matchedPairs * 100 + Math.max(0, memory.moveLimit - memory.moves));
                if (memory.matchedPairs == memory.pairs) {
                    completeLevel("All " + memory.pairs + " pairs matched in " + memory.moves + " moves");
                } else {
                    messageView.setText("MATCH FOUND  ✦  " + memory.matchedPairs + " / " + memory.pairs + " pairs");
                }
            } else {
                memoryLocked = true;
                messageView.setText("Remember the positions. Try another pair.");
                memoryFlipBack = () -> {
                    if (!finished && memory != null) {
                        memory.open[first] = false;
                        memory.open[index] = false;
                        memoryLocked = false;
                        boardView.invalidate();
                    }
                };
                handler.postDelayed(memoryFlipBack, 680L);
            }
        }
        boardView.invalidate();
        updateHud();
    }

    private void hintMemory() {
        if (memory == null || finished) return;
        for (int i = 0; i < memory.values.length; i++) {
            if (!memory.matched[i]) {
                memory.open[i] = true;
                boardView.invalidate();
                messageView.setText("Study the cards. The reveal closes in one second.");
                final int card = i;
                handler.postDelayed(() -> {
                    if (!finished && memory != null && !memory.matched[card]) {
                        memory.open[card] = false;
                        boardView.invalidate();
                    }
                }, 950L);
                return;
            }
        }
    }

    private void enterSudokuNumber(int number) {
        if (sudoku == null || finished || selectedRow < 0 || selectedCol < 0) return;
        if (!sudoku.enter(selectedRow, selectedCol, number)) {
            messageView.setText("This is a fixed clue. Select an empty cell.");
            return;
        }
        setScore(sudoku.filledCount() * 10);
        boardView.invalidate();
        if (sudoku.isComplete()) {
            if (sudoku.isCorrect()) completeLevel("All 81 cells are correct");
            else messageView.setText("Some entries are incorrect. Review the highlighted logic and try again.");
        } else {
            messageView.setText("Filled " + sudoku.filledCount() + " / 81 cells. Hints remaining: " + sudoku.hints + ".");
        }
    }

    private void hintSudoku() {
        if (sudoku == null || finished) return;
        if (sudoku.hints <= 0) {
            messageView.setText("No hints remain at this difficulty rank.");
            return;
        }
        int[] cell = sudoku.revealHint();
        if (cell == null) return;
        selectedRow = cell[0];
        selectedCol = cell[1];
        setScore(Math.max(0, score - 25));
        messageView.setText("One verified cell revealed. Hints remaining: " + sudoku.hints + ".");
        boardView.invalidate();
    }

    private void checkSudoku() {
        if (sudoku == null || finished) return;
        if (sudoku.isComplete() && sudoku.isCorrect()) {
            completeLevel("Sudoku solved");
        } else {
            int errors = sudoku.errorCount();
            messageView.setText(errors == 0
                    ? "No mistakes detected yet. Keep filling the empty cells."
                    : errors + " incorrect entries found. Correct them to finish the level.");
        }
    }

    private void startGravity() {
        stopGravity();
        gravityTick = new Runnable() {
            @Override public void run() {
                if (finished || paused || tetris == null || !"tetris".equals(gameCode)) return;
                if (!tetris.step()) {
                    loseLevel("GAME OVER · " + tetris.lines + " lines cleared");
                } else if (tetris.lines >= tetris.lineGoal) {
                    setScore(tetris.score);
                    completeLevel(tetris.lines + " lines cleared");
                } else {
                    setScore(tetris.score);
                    boardView.invalidate();
                    handler.postDelayed(this, tetris.intervalMillis());
                }
            }
        };
        handler.postDelayed(gravityTick, tetris == null ? 500L : tetris.intervalMillis());
    }

    private void stopGravity() {
        if (gravityTick != null) handler.removeCallbacks(gravityTick);
        gravityTick = null;
    }

    private void tetrisMove(int dx) {
        if (finished || paused || tetris == null) return;
        tetris.move(dx, 0);
        boardView.invalidate();
    }

    private void tetrisRotate() {
        if (finished || paused || tetris == null) return;
        tetris.rotate();
        boardView.invalidate();
    }

    private void tetrisSoftDrop() {
        if (finished || paused || tetris == null) return;
        if (!tetris.step()) loseLevel("GAME OVER");
        else setScore(tetris.score);
        boardView.invalidate();
    }

    private void tetrisHardDrop() {
        if (finished || paused || tetris == null) return;
        tetris.hardDrop();
        if (tetris.gameOver) loseLevel("GAME OVER");
        else if (tetris.lines >= tetris.lineGoal) completeLevel("Line target reached");
        setScore(tetris.score);
        boardView.invalidate();
    }

    private void togglePause() {
        if (finished || tetris == null) return;
        paused = !paused;
        if (paused) stopGravity(); else startGravity();
        messageView.setText(paused ? "GAME PAUSED" : "GAME RESUMED");
        boardView.invalidate();
    }

    private void setVersusComputer(boolean enabled) {
        versusComputer = enabled;
        resetLevel(false);
    }

    private void playConnect(int column, int player) {
        if (finished || connect == null) return;
        if (versusComputer && player != 1) return;
        if (!connect.drop(column, player)) return;
        boardView.invalidate();
        if (connect.winner() == player) {
            if (versusComputer && player == 1) completeLevel("You beat the computer");
            else messageView.setText("PLAYER " + player + " CONNECTS FOUR!");
            return;
        }
        if (connect.isFull()) {
            loseLevel("MATCH DRAW");
            return;
        }
        if (versusComputer && player == 1) {
            messageView.setText("PRIME TRADE AI IS THINKING…");
            handler.postDelayed(() -> {
                if (finished || connect == null || connect.winner() != 0) return;
                int move = connect.bestMove(connectSearchDepth(level));
                if (move >= 0) {
                    connect.drop(move, 2);
                    boardView.invalidate();
                    if (connect.winner() == 2) loseLevel("THE COMPUTER CONNECTED FOUR");
                    else if (connect.isFull()) loseLevel("MATCH DRAW");
                    else messageView.setText("YOUR TURN  ·  RED");
                }
            }, 280L);
        } else {
            messageView.setText("PLAYER " + (player == 1 ? "2 / YELLOW" : "1 / RED") + " TO MOVE");
        }
    }

    private void tapCheckers(int row, int col) {
        if (finished || checkers == null) return;
        int player = checkers.turn;
        if (versusComputer && player != 1) return;
        if (selectedRow < 0) {
            if (checkers.board[row][col] != player && checkers.board[row][col] != player + 2) return;
            selectedRow = row;
            selectedCol = col;
            boardView.invalidate();
            return;
        }
        CheckersMove move = checkers.findMove(selectedRow, selectedCol, row, col);
        if (move == null) {
            if (checkers.board[row][col] == player || checkers.board[row][col] == player + 2) {
                selectedRow = row; selectedCol = col; boardView.invalidate(); return;
            }
            selectedRow = -1; selectedCol = -1; boardView.invalidate(); return;
        }
        checkers.apply(move);
        selectedRow = -1; selectedCol = -1;
        if (checkers.winner() == 1) {
            if (versusComputer) completeLevel("You won the checkers match");
            else messageView.setText("RED WINS!");
            boardView.invalidate();
            return;
        }
        if (checkers.winner() == 2) {
            loseLevel("BLACK WINS");
            boardView.invalidate();
            return;
        }
        if (versusComputer && checkers.turn == 2) {
            messageView.setText("PRIME TRADE OPPONENT IS THINKING…");
            boardView.invalidate();
            handler.postDelayed(this::computerCheckersTurn, 320L);
        } else {
            messageView.setText(checkers.turn == 1 ? "RED TO MOVE" : "BLACK TO MOVE");
            boardView.invalidate();
        }
    }

    private void computerCheckersTurn() {
        if (finished || checkers == null || checkers.turn != 2) return;
        int safety = 0;
        while (!finished && checkers.turn == 2 && safety++ < 12) {
            List<CheckersMove> moves = checkers.legalMoves(2);
            if (moves.isEmpty()) break;
            CheckersMove chosen = checkers.chooseComputerMove(level, random);
            checkers.apply(chosen);
            if (checkers.winner() != 0) break;
            if (!chosen.capture || !checkers.hasCaptureFrom(chosen.toRow, chosen.toCol, 2)) break;
        }
        if (checkers.winner() == 2) loseLevel("BLACK WINS · TRY A NEW STRATEGY");
        else if (checkers.winner() == 1) completeLevel("You won the checkers match");
        else messageView.setText(checkers.turn == 1 ? "YOUR TURN  ·  RED" : "BLACK CONTINUES");
        boardView.invalidate();
    }

    @Override protected void onDetachedFromWindow() {
        stopGravity();
        if (memoryFlipBack != null) handler.removeCallbacks(memoryFlipBack);
        super.onDetachedFromWindow();
    }

    private final class BoardView extends View {
        private final Path materialPath = new Path();
        private android.animation.ValueAnimator ambientAnimator;
        private float downX;
        private float downY;
        BoardView(Context context) { super(context); setLayerType(View.LAYER_TYPE_HARDWARE, null); }
        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (ambientAnimator == null) ambientAnimator = PrimeArcadeCanvas.startAmbient(this);
        }
        @Override protected void onDetachedFromWindow() {
            if (ambientAnimator != null) { ambientAnimator.cancel(); ambientAnimator = null; }
            super.onDetachedFromWindow();
        }
        private void rounded(Canvas canvas, float l, float t, float r, float b, float radius, int top, int bottom) {
            paint.setShader(new LinearGradient(l, t, r, b, top, bottom, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(l, t, r, b, radius, radius, paint);
            paint.setShader(null);
        }
        private void text(Canvas c, String value, float x, float y, float size, int color, boolean bold) {
            paint.setStyle(Paint.Style.FILL); paint.setColor(color);
            paint.setTextAlign(Paint.Align.CENTER); paint.setTextSize(size);
            paint.setTypeface(android.graphics.Typeface.create("sans-serif", bold
                    ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL));
            c.drawText(value, x, y, paint);
        }
        private void rim(Canvas c, RectF rect, int color, float width) {
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(width); paint.setColor(color);
            c.drawRoundRect(rect, PrimeGameUi.dp(getContext(), 8), PrimeGameUi.dp(getContext(), 8), paint);
            paint.setStyle(Paint.Style.FILL);
        }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            PrimeArcadeCanvas.backdrop(canvas, paint, w, h, 0xFF102F4B, 0xFF06182B,
                    0xFF2DABD1, 0xFFB28AFF, PrimeArcadeCanvas.phase());
            if ("merge".equals(gameCode)) drawMerge(canvas, w, h);
            else if ("memory".equals(gameCode)) drawMemory(canvas, w, h);
            else if ("sudoku".equals(gameCode)) drawSudoku(canvas, w, h);
            else if ("tetris".equals(gameCode)) drawTetris(canvas, w, h);
            else if ("connect".equals(gameCode)) drawConnect(canvas, w, h);
            else drawCheckers(canvas, w, h);
        }
        private void drawMerge(Canvas c, float w, float h) {
            float side = Math.min(w - 26f, h - 26f);
            float left = (w - side) / 2f, top = (h - side) / 2f;
            float gap = PrimeGameUi.dp(getContext(), 7), pad = PrimeGameUi.dp(getContext(), 10);
            PrimeArcadeCanvas.woodFrame(c,paint,new RectF(left,top,left+side,top+side),
                    PrimeGameUi.dp(getContext(),16),getResources().getDisplayMetrics().density,PrimeArcadeCanvas.phase());
            float cell = (side - pad * 2 - gap * 3) / 4f;
            for (int r = 0; r < 4; r++) for (int col = 0; col < 4; col++) {
                int value = merge == null ? 0 : merge.grid[r][col];
                float x = left + pad + col * (cell + gap), y = top + pad + r * (cell + gap);
                int hi = value == 0 ? 0xFF294762 : tileColour(value);
                int lo = value == 0 ? 0xFF1B344E : PrimeGameUi.blend(hi, 0xFF10253C, .32f);
                if (value > 0) {
                    RectF rct = new RectF(x, y, x + cell, y + cell);
                    PrimeArcadeCanvas.crystal(c, paint, rct, hi, PrimeArcadeCanvas.phase());
                    rim(c, new RectF(x + 2, y + 2, x + cell - 2, y + cell - 2),
                            0x99FFFFFF, PrimeGameUi.dp(getContext(), 1));
                    text(c, String.valueOf(value), x + cell / 2, y + cell / 2 + cell * .11f,
                            cell * (value >= 1024 ? .23f : .30f), 0xFF102B40, true);
                } else {
                    rounded(c, x, y, x + cell, y + cell, PrimeGameUi.dp(getContext(), 10), hi, lo);
                    text(c, "✦", x + cell / 2, y + cell / 2 + cell * .08f,
                            cell * .22f, 0x5578C0D5, true);
                }
            }
        }
        private int tileColour(int value) {
            if (value <= 4) return 0xFFB8E6F1;
            if (value <= 16) return 0xFF79D9D0;
            if (value <= 64) return 0xFFFFD17B;
            if (value <= 256) return 0xFFFFA96E;
            if (value <= 1024) return 0xFFC0A3FF;
            return 0xFFFF8C9B;
        }
        private void drawMemory(Canvas c, float w, float h) {
            if (memory == null) return;
            float pad = PrimeGameUi.dp(getContext(), 13), gap = PrimeGameUi.dp(getContext(), 7);
            float cellW = (w - pad * 2 - (memory.columns - 1) * gap) / memory.columns;
            float cellH = (h - pad * 2 - (memory.rows - 1) * gap) / memory.rows;
            for (int i = 0; i < memory.values.length; i++) {
                int row = i / memory.columns, col = i % memory.columns;
                float x = pad + col * (cellW + gap), y = pad + row * (cellH + gap);
                boolean open = memory.open[i] || memory.matched[i];
                int colour = TILE_COLOURS[memory.values[i] % TILE_COLOURS.length];
                RectF card = new RectF(x, y, x + cellW, y + cellH);
                PrimeArcadeCanvas.crystal(c, paint, card,
                        open ? colour : 0xFF34759B, PrimeArcadeCanvas.phase());
                rim(c, new RectF(x + 1, y + 1, x + cellW - 1, y + cellH - 1),
                        open ? 0xCCFFFFFF : 0x88B8E9FF, PrimeGameUi.dp(getContext(), 1));
                if (open) drawMemoryGlyph(c, memory.values[i], x + cellW / 2, y + cellH / 2, Math.min(cellW, cellH) * .25f, colour);
                else text(c, "✦", x + cellW / 2, y + cellH / 2 + cellH * .10f,
                        Math.min(cellW, cellH) * .34f, 0xFFD6F6FF, true);
            }
        }
        private void drawMemoryGlyph(Canvas c, int index, float x, float y, float radius, int colour) {
            paint.setShader(new RadialGradient(x - radius * .25f, y - radius * .25f,
                    radius * 1.9f, new int[]{0xFFFFFFFF, colour, PrimeGameUi.blend(colour, 0xFF071A2B, .45f)},
                    null, Shader.TileMode.CLAMP));
            int shape = index % 4;
            if (shape == 0) c.drawCircle(x, y, radius, paint);
            else if (shape == 1) {
                Path path = new Path(); path.moveTo(x, y-radius); path.lineTo(x+radius, y);
                path.lineTo(x, y+radius); path.lineTo(x-radius, y); path.close(); c.drawPath(path, paint);
            } else if (shape == 2) {
                Path path = new Path(); path.moveTo(x, y-radius); path.lineTo(x+radius, y+radius);
                path.lineTo(x-radius, y+radius); path.close(); c.drawPath(path, paint);
            } else c.drawRoundRect(x-radius, y-radius, x+radius, y+radius, radius*.25f, radius*.25f, paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(PrimeGameUi.dp(getContext(), 1));
            paint.setColor(0x99FFFFFF);
            c.drawCircle(x, y, radius, paint);
            paint.setStyle(Paint.Style.FILL);
        }
        private void drawSudoku(Canvas c, float w, float h) {
            if (sudoku == null) return;
            float side = Math.min(w - PrimeGameUi.dp(getContext(), 22), h - PrimeGameUi.dp(getContext(), 22));
            float left = (w - side) / 2f, top = (h - side) / 2f, cell = side / 9f;
            RectF sudokuFrame=new RectF(left-5,top-5,left+side+5,top+side+5);
            PrimeArcadeCanvas.woodFrame(c,paint,sudokuFrame,PrimeGameUi.dp(getContext(),12),
                    getResources().getDisplayMetrics().density,PrimeArcadeCanvas.phase());
            rim(c, new RectF(left - 3, top - 3, left + side + 3, top + side + 3),
                    0xE6FFF3D1, PrimeGameUi.dp(getContext(), 1.3f));
            for (int r = 0; r < 9; r++) for (int col = 0; col < 9; col++) {
                float x = left + col * cell, y = top + r * cell;
                boolean selected = selectedRow == r || selectedCol == col
                        || (selectedRow / 3 == r / 3 && selectedCol / 3 == col / 3);
                paint.setShader(new LinearGradient(x,y,x+cell,y+cell,
                        selected?new int[]{0xFFFFF4D8,0xFFE9D1A2,0xFFD4B27B}
                                :new int[]{0xFFFFFDF5,0xFFF0E6D3,0xFFD6C7AC},
                        null,Shader.TileMode.CLAMP));
                c.drawRect(x, y, x + cell, y + cell, paint);
                paint.setShader(null);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Math.max(.65f, PrimeGameUi.dp(getContext(),.55f)));
                paint.setColor(selected ? 0xA6B8874C : 0x33866E4C);
                c.drawRect(x + 1, y + 1, x + cell - 1, y + cell - 1, paint);
                paint.setStyle(Paint.Style.FILL);
                int value = sudoku.values[r][col];
                if (value != 0) {
                    boolean fixed = sudoku.fixed[r][col];
                    text(c, String.valueOf(value), x + cell / 2, y + cell * .69f,
                            cell * .55f, fixed ? 0xFF34404A : 0xFF93652C, true);
                }
            }
            for (int i = 0; i <= 9; i++) {
                paint.setColor(i % 3 == 0 ? 0xFFFFD477 : 0x557FC2D8);
                paint.setStrokeWidth(PrimeGameUi.dp(getContext(), i % 3 == 0 ? 2f : .7f));
                c.drawLine(left + i * cell, top, left + i * cell, top + side, paint);
                c.drawLine(left, top + i * cell, left + side, top + i * cell, paint);
            }
            if (selectedRow >= 0 && selectedCol >= 0) {
                paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(PrimeGameUi.dp(getContext(), 2.2f));
                paint.setColor(0xFF72F2D1);
                c.drawRect(left + selectedCol * cell + 1, top + selectedRow * cell + 1,
                        left + (selectedCol + 1) * cell - 1, top + (selectedRow + 1) * cell - 1, paint);
                paint.setStyle(Paint.Style.FILL);
            }
        }
        private void drawTetris(Canvas c, float w, float h) {
            if (tetris == null) return;
            float cell = Math.min((w - PrimeGameUi.dp(getContext(), 24)) / 10f,
                    (h - PrimeGameUi.dp(getContext(), 24)) / 20f);
            float left = (w - cell * 10f) / 2f, top = (h - cell * 20f) / 2f;
            PrimeArcadeCanvas.woodFrame(c,paint,new RectF(left-5,top-5,left+cell*10+5,top+cell*20+5),
                    PrimeGameUi.dp(getContext(),10),getResources().getDisplayMetrics().density,PrimeArcadeCanvas.phase());
            for (int r = 0; r < 20; r++) for (int col = 0; col < 10; col++) {
                int value = tetris.grid[r][col];
                drawTetrisCell(c, left + col * cell, top + r * cell, cell,
                        value == 0 ? 0xFF18334E : TILE_COLOURS[(value - 1) % TILE_COLOURS.length], value != 0);
            }
            if (!tetris.gameOver) {
                for (int r = 0; r < tetris.piece.length; r++) for (int col = 0; col < tetris.piece[r].length; col++) {
                    if (tetris.piece[r][col] != 0) {
                        int gy = tetris.y + r;
                        int gx = tetris.x + col;
                        if (gy >= 0 && gy < 20 && gx >= 0 && gx < 10)
                            drawTetrisCell(c, left + gx * cell, top + gy * cell, cell,
                                    TILE_COLOURS[tetris.type], true);
                    }
                }
            }
        }
        private void drawTetrisCell(Canvas c, float x, float y, float cell, int colour, boolean filled) {
            float inset = Math.max(1f, cell * .07f);
            RectF tile = new RectF(x + inset, y + inset, x + cell - inset, y + cell - inset);
            if (filled) {
                PrimeArcadeCanvas.crystal(c, paint, tile, colour, PrimeArcadeCanvas.phase());
                rim(c, new RectF(tile.left + 1, tile.top + 1, tile.right - 1, tile.bottom - 1),
                        0xCCFFFFFF, Math.max(1f, cell * .045f));
            } else {
                rounded(c, tile.left, tile.top, tile.right, tile.bottom,
                        PrimeGameUi.dp(getContext(), 3), 0xFF284966, 0xFF10283F);
            }
        }
        private void drawConnect(Canvas c, float w, float h) {
            float side = Math.min(w - PrimeGameUi.dp(getContext(), 24), h - PrimeGameUi.dp(getContext(), 24));
            float left = (w - side) / 2f, top = (h - side * .86f) / 2f;
            float gap = side * .012f, cell = (side - gap * 8) / 7f;
            rounded(c, left, top, left + side, top + cell * 6 + gap * 7,
                    PrimeGameUi.dp(getContext(), 15), 0xFF2466A2, 0xFF103E75);
            for (int r = 0; r < 6; r++) for (int col = 0; col < 7; col++) {
                float x = left + gap + col * (cell + gap) + cell / 2f;
                float y = top + gap + r * (cell + gap) + cell / 2f;
                // Recessed well with a bevel, followed by a raised enamel counter when occupied.
                paint.setShader(new RadialGradient(x-cell*.14f,y-cell*.18f,cell*.72f,
                        new int[]{0xFF1B3D59,0xFF071A2D,0xFF020B16},
                        new float[]{0f,.66f,1f},Shader.TileMode.CLAMP));
                c.drawCircle(x,y,cell*.445f,paint);paint.setShader(null);
                paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(PrimeGameUi.dp(getContext(),.8f));
                paint.setColor(0x777FA2B8);c.drawCircle(x,y,cell*.445f,paint);paint.setStyle(Paint.Style.FILL);
                int value=connect==null?0:connect.grid[r][col];
                if(value==1)PrimeArcadeCanvas.polishedDisc(c,paint,x,y,cell*.425f,
                        0xFFFFD9C8,0xFFE84B45,0xFF691A22,0xFFFFC5A6,
                        getResources().getDisplayMetrics().density,PrimeArcadeCanvas.phase());
                else if(value==2)PrimeArcadeCanvas.polishedDisc(c,paint,x,y,cell*.425f,
                        0xFFFFF5D6,0xFFE7B948,0xFF6F430E,0xFFFFE3A0,
                        getResources().getDisplayMetrics().density,PrimeArcadeCanvas.phase());
            }
            text(c, versusComputer ? "YOU  ●  VS  ●  PRIME TRADE AI" : "PLAYER 1  ●  VS  ●  PLAYER 2",
                    w / 2f, Math.min(h - 3, top + cell * 6 + gap * 8 + PrimeGameUi.dp(getContext(), 14)),
                    PrimeGameUi.dp(getContext(), 9), 0xFFD9F2FF, true);
        }
        private void drawCheckers(Canvas c, float w, float h) {
            if (checkers == null) return;
            float side = Math.min(w - PrimeGameUi.dp(getContext(), 22), h - PrimeGameUi.dp(getContext(), 22));
            float left = (w - side) / 2f, top = (h - side) / 2f, cell = side / 8f;
            rounded(c, left - 5, top - 5, left + side + 5, top + side + 5,
                    PrimeGameUi.dp(getContext(), 14), 0xFFFFE9C2, 0xFF39251C);
            rim(c, new RectF(left - 3, top - 3, left + side + 3, top + side + 3),
                    0xFFFFF1D1, PrimeGameUi.dp(getContext(), 1.35f));
            for (int r = 0; r < 8; r++) for (int col = 0; col < 8; col++) {
                float x = left + col * cell, y = top + r * cell;
                boolean light=((r+col)&1)==0;
                RectF tile=new RectF(x,y,x+cell,y+cell);
                materialPath.reset();materialPath.addRect(tile,Path.Direction.CW);
                PrimeArcadeCanvas.inlaySurface(c,paint,materialPath,tile,!light,
                        PrimeGameUi.dp(getContext(),.55f),PrimeArcadeCanvas.phase());
                paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(Math.max(.5f,PrimeGameUi.dp(getContext(),.55f)));
                paint.setColor(light?0x88FFFFFF:0x99D6AC79);c.drawRect(x+.5f,y+.5f,x+cell-.5f,y+cell-.5f,paint);
                paint.setStyle(Paint.Style.FILL);
                int piece = checkers.board[r][col];
                if (piece != 0) {
                    float radius = cell * .38f, cx = x + cell / 2f, cy = y + cell / 2f;
                    boolean red=piece==1||piece==3;
                    PrimeArcadeCanvas.polishedDisc(c,paint,cx,cy,radius,
                            red?0xFFFFE2D8:0xFFF7FAFF,
                            red?0xFFCB514B:0xFF7F8D9A,
                            red?0xFF601D25:0xFF172333,
                            red?0xFFFFC2A8:0xFFE7D4B1,
                            getResources().getDisplayMetrics().density,PrimeArcadeCanvas.phase());
                    if (piece >= 3) text(c, "♛", cx, cy + cell * .16f, cell * .43f, 0xFFFFE9A6, true);
                }
            }
            if (selectedRow >= 0 && selectedCol >= 0) {
                paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(PrimeGameUi.dp(getContext(), 2.5f));
                paint.setColor(0xFFFFD477);
                c.drawRect(left + selectedCol*cell+2,top+selectedRow*cell+2,
                        left+(selectedCol+1)*cell-2,top+(selectedRow+1)*cell-2,paint);
                paint.setStyle(Paint.Style.FILL);
            }
        }
        @Override public boolean onTouchEvent(MotionEvent event) {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                downX = event.getX(); downY = event.getY(); return true;
            }
            if (event.getAction() == MotionEvent.ACTION_UP) {
                float dx = event.getX() - downX, dy = event.getY() - downY;
                if ("merge".equals(gameCode) && Math.max(Math.abs(dx), Math.abs(dy)) > PrimeGameUi.dp(getContext(), 24)) {
                    if (Math.abs(dx) > Math.abs(dy)) moveMerge(dx > 0 ? 3 : 2);
                    else moveMerge(dy > 0 ? 1 : 0);
                } else handleBoardTap(event.getX(), event.getY(), getWidth(), getHeight());
                performClick();
                return true;
            }
            return true;
        }
        @Override public boolean performClick() { super.performClick(); return true; }
    }

    static final class MergeEngine {
        final int[][] grid = new int[4][4];
        final int target;
        int score;
        boolean won;
        boolean over;
        final Random random;
        MergeEngine(int target, long seed) {
            this.target = target;
            random = new Random(seed);
            spawn(); spawn();
        }
        boolean move(int direction) {
            int[][] before = copy(grid);
            for (int line = 0; line < 4; line++) {
                int[] values = new int[4];
                for (int i = 0; i < 4; i++) {
                    int r = direction == 0 ? i : direction == 1 ? 3-i : line;
                    int c = direction == 2 ? i : direction == 3 ? 3-i : line;
                    values[i] = grid[r][c];
                }
                int[] compact = new int[4]; int k = 0;
                for (int value : values) if (value != 0) compact[k++] = value;
                for (int i = 0; i < 3; i++) {
                    if (compact[i] != 0 && compact[i] == compact[i+1]) {
                        compact[i] *= 2; score += compact[i]; compact[i+1] = 0;
                    }
                }
                int[] output = new int[4]; k = 0;
                for (int value : compact) if (value != 0) output[k++] = value;
                for (int i = 0; i < 4; i++) {
                    int r = direction == 0 ? i : direction == 1 ? 3-i : line;
                    int c = direction == 2 ? i : direction == 3 ? 3-i : line;
                    grid[r][c] = output[i];
                }
            }
            boolean changed = !Arrays.deepEquals(before, grid);
            if (changed) spawn();
            won = maxTile() >= target;
            over = !won && !hasMove();
            return changed;
        }
        void spawn() {
            List<Integer> empty = new ArrayList<>();
            for (int r=0;r<4;r++) for(int c=0;c<4;c++) if(grid[r][c]==0) empty.add(r*4+c);
            if (empty.isEmpty()) return;
            int p = empty.get(random.nextInt(empty.size()));
            grid[p/4][p%4] = random.nextDouble() < .9 ? 2 : 4;
        }
        int maxTile() { int max=0;for(int[] row:grid)for(int v:row)max=Math.max(max,v);return max; }
        boolean hasMove() {
            for(int r=0;r<4;r++)for(int c=0;c<4;c++){
                if(grid[r][c]==0)return true;
                if(r<3&&grid[r][c]==grid[r+1][c])return true;
                if(c<3&&grid[r][c]==grid[r][c+1])return true;
            }return false;
        }
        private static int[][] copy(int[][] source) {
            int[][] out=new int[source.length][];
            for(int i=0;i<source.length;i++)out[i]=source[i].clone();
            return out;
        }
    }

    private static final class MemoryState {
        final int pairs, columns, rows, moveLimit;
        final int[] values;
        final boolean[] open, matched;
        int moves, matchedPairs;
        MemoryState(int pairs, Random random) {
            this.pairs=pairs;
            columns=pairs<=10?4:5;
            rows=(pairs*2+columns-1)/columns;
            moveLimit=pairs*3+(pairs<=8?5:pairs<=12?8:12);
            values=new int[pairs*2];open=new boolean[values.length];matched=new boolean[values.length];
            for(int i=0;i<values.length;i++)values[i]=i/2;
            for(int i=values.length-1;i>0;i--){int j=random.nextInt(i+1);int t=values[i];values[i]=values[j];values[j]=t;}
        }
    }

    static final class SudokuEngine {
        final int[][] values=new int[9][9];
        final int[][] solution=new int[9][9];
        final boolean[][] fixed=new boolean[9][9];
        int hints;
        private final Random random;
        SudokuEngine(int level,long seed) {
            random=new Random(seed);
            buildSolution();
            for(int r=0;r<9;r++)for(int c=0;c<9;c++){values[r][c]=solution[r][c];fixed[r][c]=true;}
            List<Integer> positions=new ArrayList<>();
            for(int i=0;i<81;i++)positions.add(i);
            Collections.shuffle(positions,random);
            int blanks=sudokuBlanksForLevel(level),removed=0;
            for(int position:positions){
                if(removed>=blanks)break;
                int r=position/9,c=position%9,old=values[r][c];
                values[r][c]=0;fixed[r][c]=false;
                if(countSolutions(values,2)==1)removed++;
                else {values[r][c]=old;fixed[r][c]=true;}
            }
            hints=level<=10?3:level<=25?2:level<=40?2:level<=55?1:level<=75?1:0;
        }
        private void buildSolution() {
            int[] digits={1,2,3,4,5,6,7,8,9};
            for(int i=8;i>0;i--){int j=random.nextInt(i+1);int t=digits[i];digits[i]=digits[j];digits[j]=t;}
            int[] rows={0,1,2,3,4,5,6,7,8},cols={0,1,2,3,4,5,6,7,8};
            shuffleGroup(rows);shuffleGroup(cols);
            for(int r=0;r<9;r++)for(int c=0;c<9;c++){
                int base=(rows[r]*3+rows[r]/3+cols[c])%9;
                solution[r][c]=digits[base];
            }
        }
        private void shuffleGroup(int[] values) {
            for(int band=0;band<3;band++){
                for(int i=2;i>0;i--){int j=random.nextInt(i+1);int a=band*3+i,b=band*3+j,t=values[a];values[a]=values[b];values[b]=t;}
            }
            for(int i=2;i>0;i--){int j=random.nextInt(i+1);for(int x=0;x<3;x++){int a=i*3+x,b=j*3+x,t=values[a];values[a]=values[b];values[b]=t;}}
        }
        boolean enter(int row,int col,int value) {
            if(row<0||row>8||col<0||col>8||fixed[row][col])return false;
            values[row][col]=value;return true;
        }
        int filledCount(){int count=0;for(int[] row:values)for(int v:row)if(v!=0)count++;return count;}
        boolean isComplete(){return filledCount()==81;}
        boolean isCorrect(){for(int r=0;r<9;r++)for(int c=0;c<9;c++)if(values[r][c]!=solution[r][c])return false;return true;}
        int errorCount(){int count=0;for(int r=0;r<9;r++)for(int c=0;c<9;c++)if(values[r][c]!=0&&values[r][c]!=solution[r][c])count++;return count;}
        int[] revealHint(){
            if(hints<=0)return null;
            List<Integer> empty=new ArrayList<>();
            for(int r=0;r<9;r++)for(int c=0;c<9;c++)if(values[r][c]==0)empty.add(r*9+c);
            if(empty.isEmpty())return null;
            int p=empty.get(random.nextInt(empty.size()));
            values[p/9][p%9]=solution[p/9][p%9];hints--;
            return new int[]{p/9,p%9};
        }
        boolean hasUniqueSolutionForTest() {
            return countSolutions(values, 2) == 1;
        }
        private static int countSolutions(int[][] board,int limit) {
            int[][] copy=new int[9][9];for(int i=0;i<9;i++)copy[i]=board[i].clone();
            return solveCount(copy,limit);
        }
        private static int solveCount(int[][] board,int limit) {
            int bestR=-1,bestC=-1,bestMask=0,bestCount=10;
            for(int r=0;r<9;r++)for(int c=0;c<9;c++)if(board[r][c]==0){
                int mask=0;
                for(int n=1;n<=9;n++)if(valid(board,r,c,n))mask|=1<<n;
                int count=Integer.bitCount(mask);
                if(count==0)return 0;
                if(count<bestCount){bestCount=count;bestR=r;bestC=c;bestMask=mask;if(count==1)break;}
            }
            if(bestR<0)return 1;
            int total=0;
            for(int n=1;n<=9;n++)if((bestMask&(1<<n))!=0){
                board[bestR][bestC]=n;
                total+=solveCount(board,limit-total);
                board[bestR][bestC]=0;
                if(total>=limit)return total;
            }
            return total;
        }
        private static boolean valid(int[][] board,int row,int col,int value) {
            for(int i=0;i<9;i++)if(board[row][i]==value||board[i][col]==value)return false;
            int sr=(row/3)*3,sc=(col/3)*3;
            for(int r=sr;r<sr+3;r++)for(int c=sc;c<sc+3;c++)if(board[r][c]==value)return false;
            return true;
        }
    }

    private static final class TetrisEngine {
        final int[][] grid=new int[20][10];
        int[][] piece;
        int type,x,y,score,lines;
        final int lineGoal;
        boolean gameOver;
        final int level;
        final Random random;
        TetrisEngine(int level,long seed) {
            this.level=level;random=new Random(seed);
            lineGoal=5+level/8;
            spawn();
        }
        int intervalMillis(){return Math.max(95,690-(level-1)*6);}
        void spawn(){
            type=random.nextInt(TETROMINOES.length);
            piece=copy(TETROMINOES[type]);x=3;y=0;
            if(collides(piece,x,y))gameOver=true;
        }
        boolean collides(int[][] shape,int px,int py){
            for(int r=0;r<shape.length;r++)for(int c=0;c<shape[r].length;c++)if(shape[r][c]!=0){
                int gx=px+c,gy=py+r;
                if(gx<0||gx>=10||gy>=20||(gy>=0&&grid[gy][gx]!=0))return true;
            }return false;
        }
        void move(int dx,int dy){if(!gameOver&&!collides(piece,x+dx,y+dy)){x+=dx;y+=dy;}}
        void rotate(){
            int[][] rotated=new int[piece[0].length][piece.length];
            for(int r=0;r<piece.length;r++)for(int c=0;c<piece[0].length;c++)rotated[c][piece.length-1-r]=piece[r][c];
            if(!collides(rotated,x,y))piece=rotated;
            else if(!collides(rotated,x-1,y)){x--;piece=rotated;}
            else if(!collides(rotated,x+1,y)){x++;piece=rotated;}
        }
        boolean step(){
            if(gameOver)return false;
            if(!collides(piece,x,y+1)){y++;return true;}
            lockPiece();
            clearLines();
            spawn();
            return !gameOver;
        }
        void hardDrop(){
            while(!collides(piece,x,y+1))y++;
            lockPiece();clearLines();spawn();
        }
        void lockPiece(){
            for(int r=0;r<piece.length;r++)for(int c=0;c<piece[r].length;c++)if(piece[r][c]!=0){
                int gy=y+r,gx=x+c;if(gy>=0&&gy<20&&gx>=0&&gx<10)grid[gy][gx]=type+1;
            }
        }
        void clearLines(){
            int cleared=0;
            for(int r=19;r>=0;r--){
                boolean full=true;for(int c=0;c<10;c++)if(grid[r][c]==0){full=false;break;}
                if(full){cleared++;for(int rr=r;rr>0;rr--)grid[rr]=grid[rr-1].clone();grid[0]=new int[10];r++;}
            }
            if(cleared>0){lines+=cleared;score+=new int[]{0,100,300,500,800}[Math.min(4,cleared)];}
        }
        private static int[][] copy(int[][] src){int[][] out=new int[src.length][];for(int i=0;i<src.length;i++)out[i]=src[i].clone();return out;}
    }

    static final class ConnectEngine {
        final int[][] grid=new int[6][7];
        boolean drop(int col,int player){
            if(col<0||col>=7)return false;
            for(int row=5;row>=0;row--)if(grid[row][col]==0){grid[row][col]=player;return true;}
            return false;
        }
        int winner(){return winner(grid);}
        boolean isFull(){for(int c=0;c<7;c++)if(grid[0][c]==0)return false;return true;}
        int bestMove(int depth){
            int bestColumn=-1,bestValue=Integer.MIN_VALUE;
            int[] order={3,2,4,1,5,0,6};
            for(int c:order)if(grid[0][c]==0){
                int[][] next=copy(grid);dropOn(next,c,2);
                int value=minimax(next,depth-1,false,Integer.MIN_VALUE+1,Integer.MAX_VALUE-1);
                if(value>bestValue){bestValue=value;bestColumn=c;}
            }return bestColumn;
        }
        private static int minimax(int[][] board,int depth,boolean maximizing,int alpha,int beta){
            if(winner(board)==2)return 100000+depth;
            if(winner(board)==1)return -100000-depth;
            if(depth<=0||full(board))return evaluate(board);
            int[] order={3,2,4,1,5,0,6};
            if(maximizing){
                int value=Integer.MIN_VALUE;
                for(int c:order)if(board[0][c]==0){int[][] next=copy(board);dropOn(next,c,2);value=Math.max(value,minimax(next,depth-1,false,alpha,beta));alpha=Math.max(alpha,value);if(alpha>=beta)break;}
                return value;
            }else{
                int value=Integer.MAX_VALUE;
                for(int c:order)if(board[0][c]==0){int[][] next=copy(board);dropOn(next,c,1);value=Math.min(value,minimax(next,depth-1,true,alpha,beta));beta=Math.min(beta,value);if(alpha>=beta)break;}
                return value;
            }
        }
        private static int evaluate(int[][] b){
            int score=0;
            for(int r=0;r<6;r++)if(b[r][3]==2)score+=7;else if(b[r][3]==1)score-=7;
            for(int r=0;r<6;r++)for(int c=0;c<7;c++){
                if(c<=3)score+=window(b,r,c,0,1);
                if(r<=2)score+=window(b,r,c,1,0);
                if(r<=2&&c<=3)score+=window(b,r,c,1,1);
                if(r<=2&&c>=3)score+=window(b,r,c,1,-1);
            }return score;
        }
        private static int window(int[][] b,int r,int c,int dr,int dc){
            int ai=0,op=0,empty=0;
            for(int i=0;i<4;i++){int v=b[r+i*dr][c+i*dc];if(v==2)ai++;else if(v==1)op++;else empty++;}
            if(ai==4)return 100000;if(op==4)return -100000;
            if(ai>0&&op>0)return 0;
            return ai==3?120:ai==2?18:ai==1?3:op==3?-140:op==2?-20:0;
        }
        private static int winner(int[][] b){
            for(int r=0;r<6;r++)for(int c=0;c<7;c++){int p=b[r][c];if(p==0)continue;
                if(c<=3&&p==b[r][c+1]&&p==b[r][c+2]&&p==b[r][c+3])return p;
                if(r<=2&&p==b[r+1][c]&&p==b[r+2][c]&&p==b[r+3][c])return p;
                if(r<=2&&c<=3&&p==b[r+1][c+1]&&p==b[r+2][c+2]&&p==b[r+3][c+3])return p;
                if(r<=2&&c>=3&&p==b[r+1][c-1]&&p==b[r+2][c-2]&&p==b[r+3][c-3])return p;
            }return 0;
        }
        private static boolean full(int[][] b){for(int c=0;c<7;c++)if(b[0][c]==0)return false;return true;}
        private static int[][] copy(int[][] src){int[][] o=new int[6][7];for(int r=0;r<6;r++)o[r]=src[r].clone();return o;}
        private static void dropOn(int[][] b,int col,int player){for(int r=5;r>=0;r--)if(b[r][col]==0){b[r][col]=player;return;}}
    }

    private static final class CheckersMove {
        final int fromRow,fromCol,toRow,toCol,captureRow,captureCol;
        final boolean capture;
        CheckersMove(int fr,int fc,int tr,int tc,int cr,int cc,boolean takes){
            fromRow=fr;fromCol=fc;toRow=tr;toCol=tc;captureRow=cr;captureCol=cc;capture=takes;
        }
    }

    private static final class CheckersEngine {
        final int[][] board=new int[8][8];
        int turn=1;
        CheckersEngine(){
            for(int r=0;r<3;r++)for(int c=0;c<8;c++)if((r+c)%2==1)board[r][c]=2;
            for(int r=5;r<8;r++)for(int c=0;c<8;c++)if((r+c)%2==1)board[r][c]=1;
        }
        List<CheckersMove> legalMoves(int player){
            List<CheckersMove> captures=new ArrayList<>(),normal=new ArrayList<>();
            for(int r=0;r<8;r++)for(int c=0;c<8;c++){
                int piece=board[r][c];if(!belongs(piece,player))continue;
                for(int[] d:directions(piece)){
                    int nr=r+d[0],nc=c+d[1];
                    if(in(nr,nc)&&board[nr][nc]==0)normal.add(new CheckersMove(r,c,nr,nc,-1,-1,false));
                    int jr=r+d[0]*2,jc=c+d[1]*2;
                    if(in(jr,jc)&&board[nr][nc]!=0&&!belongs(board[nr][nc],player)&&board[jr][jc]==0)
                        captures.add(new CheckersMove(r,c,jr,jc,nr,nc,true));
                }
            }
            return captures.isEmpty()?normal:captures;
        }
        List<CheckersMove> legalMovesFrom(int row,int col,int player){
            List<CheckersMove> all=legalMoves(player),out=new ArrayList<>();
            for(CheckersMove move:all)if(move.fromRow==row&&move.fromCol==col)out.add(move);
            return out;
        }
        CheckersMove findMove(int fr,int fc,int tr,int tc){
            for(CheckersMove move:legalMoves(turn))if(move.fromRow==fr&&move.fromCol==fc&&move.toRow==tr&&move.toCol==tc)return move;
            return null;
        }
        void apply(CheckersMove move){
            int piece=board[move.fromRow][move.fromCol];
            board[move.fromRow][move.fromCol]=0;
            if(move.capture)board[move.captureRow][move.captureCol]=0;
            if((piece==1&&move.toRow==0)||(piece==2&&move.toRow==7))piece+=2;
            board[move.toRow][move.toCol]=piece;
            boolean continues=move.capture&&!legalMovesFrom(move.toRow,move.toCol,turn).isEmpty();
            if(!continues)turn=turn==1?2:1;
        }
        boolean hasCaptureFrom(int r,int c,int player){
            for(CheckersMove m:legalMovesFrom(r,c,player))if(m.capture)return true;
            return false;
        }
        int winner(){
            boolean red=false,black=false;
            for(int[] row:board)for(int v:row){if(v==1||v==3)red=true;if(v==2||v==4)black=true;}
            if(!red||legalMoves(1).isEmpty())return 2;
            if(!black||legalMoves(2).isEmpty())return 1;
            return 0;
        }
        CheckersMove chooseComputerMove(int level,Random random){
            List<CheckersMove> moves=legalMoves(2);
            if(moves.isEmpty())return null;
            int best=Integer.MIN_VALUE;List<CheckersMove> choices=new ArrayList<>();
            for(CheckersMove move:moves){
                int value=move.capture?100:0;
                int piece=board[move.fromRow][move.fromCol];
                if(piece==2&&move.toRow==7)value+=75;
                value+=move.toRow*2;
                value+=Math.abs(3-move.toCol);
                if(piece==4)value+=12;
                // Higher campaign tiers make blunders less frequent.
                if(level<=10)value+=random.nextInt(50);
                else if(level<=25)value+=random.nextInt(28);
                else if(level<=40)value+=random.nextInt(16);
                else if(level<=55)value+=random.nextInt(8);
                if(value>best){best=value;choices.clear();choices.add(move);}
                else if(value==best)choices.add(move);
            }
            return choices.get(random.nextInt(choices.size()));
        }
        private static boolean belongs(int piece,int player){return player==1?(piece==1||piece==3):(piece==2||piece==4);}
        private static int[][] directions(int piece){
            if(piece==3||piece==4)return new int[][]{{-1,-1},{-1,1},{1,-1},{1,1}};
            return piece==1?new int[][]{{-1,-1},{-1,1}}:new int[][]{{1,-1},{1,1}};
        }
        private static boolean in(int r,int c){return r>=0&&r<8&&c>=0&&c<8;}
    }
}
