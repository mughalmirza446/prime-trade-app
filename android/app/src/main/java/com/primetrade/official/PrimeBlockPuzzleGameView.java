package com.primetrade.official;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/** Native canvas-driven 10x10 block puzzle. All state is local to Game Zone. */
public final class PrimeBlockPuzzleGameView extends LinearLayout {
    private static final int SIZE = 10;
    private static final int MAX_LEVEL = 20;
    private static final String PREFS = "prime_block_puzzle_v1";
    private static final int[] BLOCK_COLORS = {
            0xFF38D9FF, 0xFF9C7BFF, 0xFFFFA64D, 0xFF31D7A1,
            0xFFFF628B, 0xFFFFD45C, 0xFF548EFF, 0xFF3AD6CC
    };

    private static final int[][][] SHAPES = {
            {{0,0}},
            {{0,0},{0,1}},
            {{0,0},{1,0}},
            {{0,0},{0,1},{0,2}},
            {{0,0},{1,0},{2,0}},
            {{0,0},{0,1},{1,0}},
            {{0,0},{0,1},{1,1}},
            {{0,0},{1,0},{1,1}},
            {{0,1},{1,0},{1,1}},
            {{0,0},{0,1},{0,2},{1,0}},
            {{0,0},{1,0},{2,0},{2,1}},
            {{0,0},{0,1},{0,2},{1,1}},
            {{0,1},{1,0},{1,1},{1,2}},
            {{0,0},{0,1},{1,0},{1,1}},
            {{0,0},{1,0},{2,0},{3,0}},
            {{0,0},{0,1},{0,2},{0,3}},
            {{0,0},{1,0},{2,0},{2,1},{2,2}},
            {{0,2},{1,0},{1,1},{1,2},{2,0}},
            {{0,0},{0,1},{1,1},{1,2}},
            {{0,1},{0,2},{1,0},{1,1}}
    };

    static final class Hint {
        final int trayIndex;
        final int row;
        final int col;
        Hint(int trayIndex, int row, int col) {
            this.trayIndex = trayIndex;
            this.row = row;
            this.col = col;
        }
    }

    /** Deterministic model so placement, line clears and undo can be unit-tested. */
    static final class Engine {
        final int[][] cells = new int[SIZE][SIZE];
        final int[] pieceIds = new int[3];
        final int[] pieceColors = new int[3];
        private final Random random;
        private Snapshot previous;
        final int level;
        final int targetLines;
        int score;
        int lines;
        int combo;
        boolean gameOver;
        boolean won;

        Engine(long seed) {
            this(1, 1, seed);
        }

        Engine(int level, int targetLines, long seed) {
            this.level = Math.max(1, Math.min(MAX_LEVEL, level));
            this.targetLines = Math.max(1, targetLines);
            random = new Random(seed);
            reset();
        }

        static int levelCount() { return MAX_LEVEL; }

        void reset() {
            for (int[] row : cells) Arrays.fill(row, 0);
            score = 0;
            lines = 0;
            combo = 0;
            gameOver = false;
            won = false;
            previous = null;
            newPieceSet();
        }

        private void newPieceSet() {
            gameOver = false;
            won = false;
            for (int i = 0; i < 3; i++) {
                pieceIds[i] = random.nextInt(SHAPES.length);
                pieceColors[i] = random.nextInt(BLOCK_COLORS.length);
            }
            gameOver = !hasAnyMove();
        }

        int activeBlocks(int trayIndex) {
            if (trayIndex < 0 || trayIndex >= 3 || pieceIds[trayIndex] < 0) return 0;
            return SHAPES[pieceIds[trayIndex]].length;
        }

        boolean isUsed(int trayIndex) {
            return trayIndex < 0 || trayIndex >= 3 || pieceIds[trayIndex] < 0;
        }

        int shapeId(int trayIndex) {
            return isUsed(trayIndex) ? -1 : pieceIds[trayIndex];
        }

        int color(int trayIndex) {
            return isUsed(trayIndex) ? 0 : BLOCK_COLORS[pieceColors[trayIndex]];
        }

        int cellColor(int row, int col) {
            if (row < 0 || row >= SIZE || col < 0 || col >= SIZE) return 0;
            int value = cells[row][col];
            return value == 0 ? 0 : BLOCK_COLORS[(value - 1) % BLOCK_COLORS.length];
        }

        boolean canPlace(int trayIndex, int row, int col) {
            if (trayIndex < 0 || trayIndex >= 3 || isUsed(trayIndex) || gameOver || won) return false;
            int[][] shape = SHAPES[pieceIds[trayIndex]];
            for (int[] offset : shape) {
                int r = row + offset[0];
                int c = col + offset[1];
                if (r < 0 || r >= SIZE || c < 0 || c >= SIZE || cells[r][c] != 0) return false;
            }
            return true;
        }

        boolean place(int trayIndex, int row, int col) {
            if (!canPlace(trayIndex, row, col)) return false;
            previous = snapshot();
            int shapeId = pieceIds[trayIndex];
            int colorValue = pieceColors[trayIndex] + 1;
            int[][] shape = SHAPES[shapeId];
            for (int[] offset : shape) cells[row + offset[0]][col + offset[1]] = colorValue;
            score += shape.length * 10;
            pieceIds[trayIndex] = -1;
            combo = 0;
            clearCompletedLines();
            if (lines >= targetLines) {
                won = true;
                gameOver = false;
            } else if (pieceIds[0] < 0 && pieceIds[1] < 0 && pieceIds[2] < 0) {
                newPieceSet();
            } else {
                gameOver = !hasAnyMove();
            }
            return true;
        }

        private void clearCompletedLines() {
            boolean[] fullRows = new boolean[SIZE];
            boolean[] fullCols = new boolean[SIZE];
            int rowCount = 0;
            int colCount = 0;
            for (int r = 0; r < SIZE; r++) {
                boolean full = true;
                for (int c = 0; c < SIZE; c++) if (cells[r][c] == 0) { full = false; break; }
                fullRows[r] = full;
                if (full) rowCount++;
            }
            for (int c = 0; c < SIZE; c++) {
                boolean full = true;
                for (int r = 0; r < SIZE; r++) if (cells[r][c] == 0) { full = false; break; }
                fullCols[c] = full;
                if (full) colCount++;
            }
            int cleared = rowCount + colCount;
            if (cleared == 0) return;
            for (int r = 0; r < SIZE; r++) {
                for (int c = 0; c < SIZE; c++) {
                    if (fullRows[r] || fullCols[c]) cells[r][c] = 0;
                }
            }
            lines += cleared;
            combo = cleared;
            score += cleared * 100 + Math.max(0, cleared - 1) * 75;
        }

        boolean undo() {
            if (previous == null) return false;
            restore(previous);
            previous = null;
            return true;
        }

        boolean canUndo() {
            return previous != null;
        }

        Hint findHint() {
            return findBestHint();
        }

        /** Prioritises an immediate line clear, then a compact central placement. */
        Hint findBestHint() {
            Hint best = null;
            int bestScore = Integer.MIN_VALUE;
            for (int i = 0; i < 3; i++) {
                if (isUsed(i)) continue;
                int[][] shape = SHAPES[pieceIds[i]];
                int maxRow = 0, maxCol = 0;
                for (int[] offset : shape) {
                    maxRow = Math.max(maxRow, offset[0]);
                    maxCol = Math.max(maxCol, offset[1]);
                }
                for (int r = 0; r <= SIZE - 1 - maxRow; r++) {
                    for (int c = 0; c <= SIZE - 1 - maxCol; c++) {
                        if (!canPlace(i, r, c)) continue;
                        int clears = completedLinesIfPlaced(shape, r, c);
                        int centrePenalty = Math.abs((r * 2 + maxRow) - (SIZE - 1))
                                + Math.abs((c * 2 + maxCol) - (SIZE - 1));
                        int score = clears * 10000 + shape.length * 20 - centrePenalty;
                        if (score > bestScore) {
                            bestScore = score;
                            best = new Hint(i, r, c);
                        }
                    }
                }
            }
            return best;
        }

        int completedLinesForTest(Hint hint) {
            if (hint == null || !canPlace(hint.trayIndex, hint.row, hint.col)) return 0;
            return completedLinesIfPlaced(SHAPES[pieceIds[hint.trayIndex]], hint.row, hint.col);
        }

        private int completedLinesIfPlaced(int[][] shape, int row, int col) {
            int completed = 0;
            for (int r = 0; r < SIZE; r++) {
                boolean full = true;
                for (int c = 0; c < SIZE; c++) {
                    if (cells[r][c] == 0 && !shapeCovers(shape, row, col, r, c)) {
                        full = false;
                        break;
                    }
                }
                if (full) completed++;
            }
            for (int c = 0; c < SIZE; c++) {
                boolean full = true;
                for (int r = 0; r < SIZE; r++) {
                    if (cells[r][c] == 0 && !shapeCovers(shape, row, col, r, c)) {
                        full = false;
                        break;
                    }
                }
                if (full) completed++;
            }
            return completed;
        }

        private boolean shapeCovers(int[][] shape, int row, int col, int targetRow, int targetCol) {
            for (int[] offset : shape) {
                if (row + offset[0] == targetRow && col + offset[1] == targetCol) return true;
            }
            return false;
        }

        boolean hasAnyMove() {
            for (int i = 0; i < 3; i++) {
                if (isUsed(i)) continue;
                int[][] shape = SHAPES[pieceIds[i]];
                int maxRow = 0, maxCol = 0;
                for (int[] p : shape) {
                    maxRow = Math.max(maxRow, p[0]);
                    maxCol = Math.max(maxCol, p[1]);
                }
                for (int r = 0; r <= SIZE - 1 - maxRow; r++) {
                    for (int c = 0; c <= SIZE - 1 - maxCol; c++) {
                        if (canPlace(i, r, c)) return true;
                    }
                }
            }
            return false;
        }

        private Snapshot snapshot() {
            int[][] copy = new int[SIZE][SIZE];
            for (int r = 0; r < SIZE; r++) copy[r] = cells[r].clone();
            return new Snapshot(copy, pieceIds.clone(), pieceColors.clone(), score, lines, combo, gameOver, won);
        }

        private void restore(Snapshot state) {
            for (int r = 0; r < SIZE; r++) System.arraycopy(state.cells[r], 0, cells[r], 0, SIZE);
            System.arraycopy(state.ids, 0, pieceIds, 0, 3);
            System.arraycopy(state.colors, 0, pieceColors, 0, 3);
            score = state.score;
            lines = state.lines;
            combo = state.combo;
            gameOver = state.gameOver;
            won = state.won;
        }

        private static final class Snapshot {
            final int[][] cells;
            final int[] ids, colors;
            final int score, lines, combo;
            final boolean gameOver, won;
            Snapshot(int[][] cells, int[] ids, int[] colors, int score, int lines, int combo,
                    boolean gameOver, boolean won) {
                this.cells = cells; this.ids = ids; this.colors = colors;
                this.score = score; this.lines = lines; this.combo = combo;
                this.gameOver = gameOver; this.won = won;
            }
        }
    }

    private final SharedPreferences preferences;
    private Engine engine;
    private final BoardView board;
    private final TrayView tray;
    private final TextView scoreValue;
    private final TextView bestValue;
    private final TextView linesValue;
    private final TextView status;
    private final TextView goalLabel;
    private final TextView hintButton;
    private final TextView nextButton;
    private TextView autoPlaceButton;
    private final PrimeGameViewport.Tracker viewportTracker;
    private int selectedPiece = -1;
    private int loggedCompletionLevel = -1;
    private Hint shownHint;

    public PrimeBlockPuzzleGameView(Context context) {
        super(context);
        preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        int startLevel = Math.max(1, Math.min(MAX_LEVEL, preferences.getInt("unlocked_level", 1)));
        engine = new Engine(startLevel, linesTargetForLevel(startLevel), System.nanoTime());
        setOrientation(VERTICAL);
        setPadding(PrimeGameUi.dp(context, 8), PrimeGameUi.dp(context, 8),
                PrimeGameUi.dp(context, 8), PrimeGameUi.dp(context, 16));
        setBackground(PrimeGameUi.gradient(context, 0xFF061729, 0xFF12344D, 0x3359CBE8, 18));

        addHero();
        LinearLayout stats = new LinearLayout(context);
        stats.setOrientation(HORIZONTAL);
        stats.setGravity(Gravity.CENTER);
        scoreValue = PrimeGameUi.text(context, "0", 19, Color.WHITE, true);
        bestValue = PrimeGameUi.text(context, "0", 19, Color.WHITE, true);
        linesValue = PrimeGameUi.text(context, "0", 19, Color.WHITE, true);
        addStat(stats, "SCORE", scoreValue, 0xFF4AC7F4);
        addStat(stats, "BEST", bestValue, PrimeGameUi.GOLD);
        addStat(stats, "LINES", linesValue, 0xFF45D7A4);
        LayoutParams statsLp = new LayoutParams(-1, PrimeGameUi.dp(context, 74));
        statsLp.topMargin = PrimeGameUi.dp(context, 10);
        addView(stats, statsLp);

        status = PrimeGameUi.text(context, "PICK A SHAPE BELOW · TAP A VALID START CELL", 9,
                0xFFD6E8F2, true);
        status.setGravity(Gravity.CENTER);
        status.setPadding(PrimeGameUi.dp(context, 8), PrimeGameUi.dp(context, 7),
                PrimeGameUi.dp(context, 8), PrimeGameUi.dp(context, 7));
        status.setBackground(PrimeGameUi.gradient(context, 0xFF174A64, 0xFF0C2E48, 0x8845DDF5, 12));
        status.setElevation(PrimeGameUi.dp(context, 2));
        LayoutParams statusLp = new LayoutParams(-1, -2);
        statusLp.topMargin = PrimeGameUi.dp(context, 11);
        addView(status, statusLp);

        goalLabel = PrimeGameUi.text(context, "", 9, PrimeGameUi.GOLD, true);
        goalLabel.setGravity(Gravity.CENTER);
        goalLabel.setLetterSpacing(.08f);
        goalLabel.setPadding(PrimeGameUi.dp(context, 8), PrimeGameUi.dp(context, 7),
                PrimeGameUi.dp(context, 8), PrimeGameUi.dp(context, 6));
        goalLabel.setBackground(PrimeGameUi.solid(context, 0xFF102D45, 0x6658D9F1, 10));
        addView(goalLabel, new LayoutParams(-1, -2));

        board = new BoardView(context);
        board.setContentDescription("Block Puzzle 10 by 10 board. Select a piece, then tap its top-left placement cell.");
        LayoutParams boardLp = new LayoutParams(-1, PrimeGameUi.dp(context, 346));
        boardLp.topMargin = PrimeGameUi.dp(context, 8);
        addView(board, boardLp);

        TextView trayLabel = PrimeGameUi.text(context, "YOUR THREE NEXT SHAPES", 9, 0xFFD9EAF3, true);
        trayLabel.setGravity(Gravity.CENTER);
        LayoutParams trayTitleLp = new LayoutParams(-1, PrimeGameUi.dp(context, 20));
        trayTitleLp.topMargin = PrimeGameUi.dp(context, 3);
        addView(trayLabel, trayTitleLp);

        tray = new TrayView(context);
        tray.setContentDescription("Three available block shapes. Tap to select a shape or drag it onto the board to place it.");
        LayoutParams trayLp = new LayoutParams(-1, PrimeGameUi.dp(context, 96));
        trayLp.topMargin = PrimeGameUi.dp(context, 4);
        addView(tray, trayLp);

        autoPlaceButton = PrimeGameUi.button(context, "⚡  SMART AUTO-PLACE",
                0xFF2BC9A8, 0xFF062E35, this::autoPlace);
        autoPlaceButton.setContentDescription("Smart auto-place the available block in the best valid position to clear a line when possible.");
        LayoutParams autoPlaceLp = new LayoutParams(-1, PrimeGameUi.dp(context, 40));
        autoPlaceLp.topMargin = PrimeGameUi.dp(context, 5);
        addView(autoPlaceButton, autoPlaceLp);

        LinearLayout controls = new LinearLayout(context);
        controls.setOrientation(HORIZONTAL);
        TextView undo = PrimeGameUi.button(context, "↶  UNDO", 0xFFEEF5FA, 0xFF1B405A, () -> {
            if (engine.undo()) {
                selectedPiece = -1;
                shownHint = null;
                updateUi("LAST MOVE RESTORED");
            } else updateUi("NO MOVE TO UNDO");
        });
        TextView restart = PrimeGameUi.button(context, "⟲  NEW GAME", 0xFFFFD477, 0xFF4D3816, this::restart);
        hintButton = PrimeGameUi.button(context, "✦  HINT", 0xFF20C9AA, Color.WHITE, this::showHint);
        nextButton = PrimeGameUi.button(context, "NEXT →", 0xFF5C79FF, Color.WHITE, this::nextLevel);
        addControl(controls, undo);
        addControl(controls, restart);
        addControl(controls, hintButton);
        addControl(controls, nextButton);
        LayoutParams controlsLp = new LayoutParams(-1, -2);
        controlsLp.topMargin = PrimeGameUi.dp(context, 9);
        addView(controls, controlsLp);

        TextView foot = PrimeGameUi.text(context,
                "20 LEVEL CAMPAIGN  ·  CRYSTAL BLOCKS  ·  COMBO LINE CLEARS",
                8, 0xFFBBD0DD, true);
        foot.setGravity(Gravity.CENTER);
        LayoutParams footLp = new LayoutParams(-1, -2);
        footLp.topMargin = PrimeGameUi.dp(context, 11);
        addView(foot, footLp);
        updateUi("READY · SELECT OR DRAG A SHAPE");
        viewportTracker = new PrimeGameViewport.Tracker(this, this::applyResponsiveLayout);
    }

    private void applyResponsiveLayout() {
        int widthDp = PrimeGameViewport.widthDp(this);
        int heightDp = PrimeGameViewport.heightDp(this);
        boolean compact = heightDp < 740 || widthDp < 360;
        int boardSide = PrimeGameViewport.adaptiveSquareDp(widthDp, heightDp, 210, 346, 430);
        LayoutParams boardLp = (LayoutParams) board.getLayoutParams();
        boardLp.height = PrimeGameUi.dp(getContext(), boardSide + 12);
        boardLp.topMargin = PrimeGameUi.dp(getContext(), compact ? 4 : 8);
        board.setLayoutParams(boardLp);

        LayoutParams trayLp = (LayoutParams) tray.getLayoutParams();
        trayLp.height = PrimeGameUi.dp(getContext(), PrimeGameViewport.clamp(
                Math.round(boardSide * .30f), 76, 108));
        tray.setLayoutParams(trayLp);

        View statRow = getChildAt(1);
        if (statRow != null && statRow.getLayoutParams() instanceof LayoutParams) {
            LayoutParams statsLp = (LayoutParams) statRow.getLayoutParams();
            statsLp.height = PrimeGameUi.dp(getContext(), compact ? 62 : 74);
            statRow.setLayoutParams(statsLp);
        }
        LayoutParams autoLp = (LayoutParams) autoPlaceButton.getLayoutParams();
        autoLp.height = PrimeGameUi.dp(getContext(), compact ? 38 : 42);
        autoPlaceButton.setLayoutParams(autoLp);

        View footer = getChildAt(getChildCount() - 1);
        if (footer != null) footer.setVisibility(heightDp < 760 ? View.GONE : View.VISIBLE);
        setPadding(PrimeGameUi.dp(getContext(), 7), PrimeGameUi.dp(getContext(), compact ? 5 : 8),
                PrimeGameUi.dp(getContext(), 7), PrimeGameUi.dp(getContext(), compact ? 8 : 14));
        LinearLayout hero = (LinearLayout) getChildAt(0);
        if (hero != null && hero.getChildCount() > 0) {
            View art = hero.getChildAt(0);
            LayoutParams artLp = (LayoutParams) art.getLayoutParams();
            int artSide = PrimeGameUi.dp(getContext(), compact ? 62 : 78);
            artLp.width = artSide;
            artLp.height = artSide;
            art.setLayoutParams(artLp);
        }
    }

    private void addHero() {
        Context context = getContext();
        LinearLayout hero = PrimeGameUi.panel(context, 0xFF174B67, 0xFF0A2037, 0x9951D8F3, 18);
        hero.setOrientation(HORIZONTAL);
        hero.setGravity(Gravity.CENTER_VERTICAL);
        PrimeGameHeroArt art = new PrimeGameHeroArt(context, "block", 0xFF42E6F4, 0xFF9C7BFF);
        LayoutParams artLp = new LayoutParams(PrimeGameUi.dp(context, 78), PrimeGameUi.dp(context, 78));
        artLp.rightMargin = PrimeGameUi.dp(context, 12);
        hero.addView(art, artLp);
        LinearLayout copy = new LinearLayout(context);
        copy.setOrientation(VERTICAL);
        TextView kicker = PrimeGameUi.text(context, "PRIME ARCADE  /  01 · CRYSTAL LAB", 8,
                0xFF9DEFFF, true);
        kicker.setLetterSpacing(.10f);
        TextView title = PrimeGameUi.text(context, "BLOCK PUZZLE", 23, Color.WHITE, true);
        title.setTypeface(android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD));
        TextView sub = PrimeGameUi.text(context, "Build combos. Clear lines. Beat 20 stages.",
                9, 0xFFD4EAF4, false);
        copy.addView(kicker);
        LayoutParams titleLp = new LayoutParams(-1, -2);
        titleLp.topMargin = PrimeGameUi.dp(context, 5);
        copy.addView(title, titleLp);
        LayoutParams subLp = new LayoutParams(-1, -2);
        subLp.topMargin = PrimeGameUi.dp(context, 5);
        copy.addView(sub, subLp);
        hero.addView(copy, new LayoutParams(0, -2, 1));
        addView(hero, new LayoutParams(-1, -2));
    }

    private void addStat(LinearLayout row, String caption, TextView value, int accent) {
        LinearLayout tile = PrimeGameUi.stat(getContext(), caption, value, accent);
        LayoutParams lp = new LayoutParams(0, -1, 1);
        if (row.getChildCount() > 0) lp.leftMargin = PrimeGameUi.dp(getContext(), 7);
        row.addView(tile, lp);
    }

    private void addControl(LinearLayout row, TextView button) {
        LayoutParams lp = new LayoutParams(0, PrimeGameUi.dp(getContext(), 44), 1);
        if (row.getChildCount() > 0) lp.leftMargin = PrimeGameUi.dp(getContext(), 6);
        row.addView(button, lp);
    }

    private int linesTargetForLevel(int level) {
        return 1 + (Math.max(1, level) - 1) / 2;
    }

    private void restart() {
        engine.reset();
        selectedPiece = -1;
        shownHint = null;
        updateUi("LEVEL " + engine.level + " RESET · BUILD YOUR LINE CLEAR");
    }

    private void nextLevel() {
        if (!engine.won) return;
        if (engine.level >= MAX_LEVEL) {
            restart();
            updateUi("20-LEVEL CAMPAIGN COMPLETE · REPLAY LEVEL 20");
            return;
        }
        Runnable advance = () -> {
            int next = engine.level + 1;
            preferences.edit().putInt("unlocked_level", Math.max(next,
                    preferences.getInt("unlocked_level", 1))).apply();
            engine = new Engine(next, linesTargetForLevel(next), System.nanoTime());
            selectedPiece = -1;
            shownHint = null;
            updateUi("LEVEL " + next + " · NEW MISSION UNLOCKED");
        };
        if (getContext() instanceof android.app.Activity
                && PrimeTradeAds.showGameInterstitial((android.app.Activity) getContext(), advance)) return;
        advance.run();
    }

    private void autoPlace() {
        if (engine.gameOver || engine.won) return;
        Hint best = engine.findBestHint();
        if (best == null) {
            updateUi("NO VALID FIT · RESTART THIS LEVEL");
            return;
        }
        selectedPiece = best.trayIndex;
        shownHint = best;
        board.invalidate();
        PrimeGameUi.haptic(this, android.view.HapticFeedbackConstants.CONFIRM);
        placeAt(best.row, best.col);
    }

    private void showHint() {
        shownHint = engine.findBestHint();
        if (shownHint == null) updateUi("NO VALID MOVE · START A NEW GAME");
        else {
            selectedPiece = shownHint.trayIndex;
            updateUi("HINT · TRY THE GLOWING POSITION");
        }
    }

    private void updateUi(String message) {
        String bestKey = "best_score_" + engine.level;
        int best = preferences.getInt(bestKey, 0);
        if (engine.score > best) {
            best = engine.score;
            preferences.edit().putInt(bestKey, best).apply();
        }
        if (engine.won) {
            if(loggedCompletionLevel!=engine.level){
                loggedCompletionLevel=engine.level;
                PrimeGameActivityLog.record(getContext(),"BLOCK PUZZLE","Level "+engine.level+" completed",
                        "Score: "+engine.score+" · "+(engine.level>=MAX_LEVEL?"20-level campaign complete":"Next stage unlocked"));
            }
            int unlocked = Math.min(MAX_LEVEL, Math.max(engine.level,
                    preferences.getInt("unlocked_level", 1)));
            if (engine.level < MAX_LEVEL) unlocked = Math.max(unlocked, engine.level + 1);
            preferences.edit().putInt("unlocked_level", unlocked).apply();
        }
        scoreValue.setText(String.valueOf(engine.score));
        bestValue.setText(String.valueOf(best));
        linesValue.setText(engine.lines + " / " + engine.targetLines);
        goalLabel.setText("LEVEL " + engine.level + " / " + MAX_LEVEL
                + "   ·   CLEAR " + engine.targetLines + " LINES TO WIN");
        if (engine.won) message = engine.level >= MAX_LEVEL
                ? "CAMPAIGN COMPLETE · ALL 20 STAGES CLEARED!"
                : "LEVEL COMPLETE · NEXT STAGE UNLOCKED!";
        else if (engine.gameOver) message = "NO VALID MOVES · RESTART THIS LEVEL";
        status.setText(message);
        nextButton.setEnabled(engine.won);
        nextButton.setAlpha(engine.won ? 1f : .42f);
        nextButton.setText(engine.level >= MAX_LEVEL ? "REPLAY ↻" : "NEXT →");
        boolean hasFit = !engine.gameOver && !engine.won && engine.findBestHint() != null;
        autoPlaceButton.setEnabled(hasFit);
        autoPlaceButton.setAlpha(hasFit ? 1f : .42f);
        tray.invalidate();
        board.invalidate();
    }

    private void choosePiece(int index) {
        if (engine.isUsed(index)) {
            updateUi("THAT SHAPE HAS ALREADY BEEN USED");
            return;
        }
        selectedPiece = selectedPiece == index ? -1 : index;
        shownHint = null;
        updateUi(selectedPiece < 0 ? "SHAPE DESELECTED" : "SHAPE SELECTED · TAP ITS TOP-LEFT CELL");
    }

    private void placeAt(int row, int col) {
        if (selectedPiece < 0) {
            updateUi("PICK ONE OF THE THREE SHAPES FIRST");
            return;
        }
        if (!engine.place(selectedPiece, row, col)) {
            updateUi("NOT A VALID SPOT · TRY AN EMPTY AREA");
            return;
        }
        PrimeGameUi.haptic(this, android.view.HapticFeedbackConstants.CONFIRM);
        board.playPlacementPulse();
        selectedPiece = -1;
        shownHint = null;
        updateUi(engine.gameOver ? "GAME OVER · YOUR RECORD IS SAVED"
                : engine.combo > 1 ? "COMBO ×" + engine.combo + " · BEAUTIFUL CLEAR!"
                : engine.combo == 1 ? "LINE CLEARED · KEEP THE BOARD OPEN"
                : "NICE MOVE · KEEP BUILDING");
    }

    private final class BoardView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private float cell;
        private float left, top;
        private float pulseAlpha;
        private ValueAnimator pulseAnimator;
        private ValueAnimator ambientAnimator;
        private int previewRow = -1, previewCol = -1;

        void playPlacementPulse() {
            if (pulseAnimator != null) pulseAnimator.cancel();
            pulseAnimator = ValueAnimator.ofFloat(.13f, 0f);
            pulseAnimator.setDuration(220L);
            pulseAnimator.addUpdateListener(value -> {
                pulseAlpha = (float) value.getAnimatedValue();
                invalidate();
            });
            pulseAnimator.start();
        }

        BoardView(Context context) {
            super(context);
            // Keep drawing on Android's hardware-accelerated Canvas path.
            setFocusable(true);
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (ambientAnimator == null) ambientAnimator = PrimeArcadeCanvas.startAmbient(this);
        }

        @Override protected void onDetachedFromWindow() {
            if (ambientAnimator != null) { ambientAnimator.cancel(); ambientAnimator = null; }
            if (pulseAnimator != null) { pulseAnimator.cancel(); pulseAnimator = null; }
            super.onDetachedFromWindow();
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float phase = PrimeArcadeCanvas.phase();
            PrimeArcadeCanvas.backdrop(canvas, paint, getWidth(), getHeight(),
                    0xFF071626, 0xFF102D47, 0xFF30DDF5, 0xFF9A78FF, phase);
            float side = Math.min(getWidth() - PrimeGameUi.dp(getContext(), 18),
                    getHeight() - PrimeGameUi.dp(getContext(), 12));
            cell = side / SIZE;
            left = (getWidth() - side) / 2f;
            top = (getHeight() - side) / 2f;
            rect.set(left - cell * .12f, top - cell * .12f,
                    left + side + cell * .12f, top + side + cell * .12f);
            paint.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
                    0xFF173D58, 0xFF07192C, Shader.TileMode.CLAMP));
            paint.setStyle(Paint.Style.FILL);
            canvas.drawRoundRect(rect, cell * .28f, cell * .28f, paint);
            paint.setShader(null);

            for (int r = 0; r < SIZE; r++) {
                for (int c = 0; c < SIZE; c++) {
                    float x = left + c * cell;
                    float y = top + r * cell;
                    int color = engine.cellColor(r, c);
                    if (color == 0) {
                        paint.setColor(((r + c) & 1) == 0 ? 0xFF183B55 : 0xFF14344D);
                        paint.setStyle(Paint.Style.FILL);
                        rect.set(x + cell * .075f, y + cell * .075f,
                                x + cell * .925f, y + cell * .925f);
                        canvas.drawRoundRect(rect, cell * .13f, cell * .13f, paint);
                    } else {
                        drawBlock(canvas, x, y, cell, color);
                    }
                }
            }

            if (pulseAlpha > 0f) {
                int alpha = Math.max(0, Math.min(255, (int) (pulseAlpha * 255)));
                paint.setColor((alpha << 24) | 0x00B8F4DB);
                rect.set(left, top, left + side, top + side);
                canvas.drawRoundRect(rect, cell * .18f, cell * .18f, paint);
            }

            if (selectedPiece >= 0 && !engine.isUsed(selectedPiece)) {
                int[][] shape = SHAPES[engine.shapeId(selectedPiece)];
                int hintRow = shownHint == null ? previewRow : shownHint.row;
                int hintCol = shownHint == null ? previewCol : shownHint.col;
                boolean valid = hintRow >= 0 && engine.canPlace(selectedPiece, hintRow, hintCol);
                int color = valid ? engine.color(selectedPiece) : 0xFFFF6577;
                for (int[] p : shape) {
                    int r = hintRow + p[0], c = hintCol + p[1];
                    if (r < 0 || r >= SIZE || c < 0 || c >= SIZE) continue;
                    float x = left + c * cell, y = top + r * cell;
                    paint.setColor(valid ? (color & 0x66FFFFFF) | 0x66000000 : 0x44FF4455);
                    rect.set(x + cell * .06f, y + cell * .06f,
                            x + cell * .94f, y + cell * .94f);
                    canvas.drawRoundRect(rect, cell * .15f, cell * .15f, paint);
                }
            }

            rect.set(left - cell * .12f, top - cell * .12f,
                    left + side + cell * .12f, top + side + cell * .12f);
            PrimeArcadeCanvas.neonFrame(canvas, paint, rect, cell * .28f,
                    0xFF42E6F4, 0xFFB58BFF, phase);

            if (engine.gameOver || engine.won) {
                paint.setColor(0xB8071728);
                rect.set(left, top, left + side, top + side);
                canvas.drawRoundRect(rect, cell * .2f, cell * .2f, paint);
                paint.setColor(Color.WHITE);
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD));
                paint.setTextSize(cell * .65f);
                canvas.drawText(engine.won ? "LEVEL CLEAR!" : "NO MOVES",
                        left + side / 2, top + side / 2, paint);
            }
        }

        boolean isRawPointInside(float rawX, float rawY) {
            if (cell <= 0) return false;
            int[] location = new int[2];
            getLocationOnScreen(location);
            return rawX >= location[0] + left && rawX <= location[0] + left + cell * SIZE
                    && rawY >= location[1] + top && rawY <= location[1] + top + cell * SIZE;
        }

        void updateDragPreview(float rawX, float rawY) {
            if (cell <= 0) return;
            int[] location = new int[2];
            getLocationOnScreen(location);
            float x = rawX - location[0];
            float y = rawY - location[1];
            previewCol = (int) ((x - left) / cell);
            previewRow = (int) ((y - top) / cell);
            if (previewRow < 0 || previewRow >= SIZE || previewCol < 0 || previewCol >= SIZE) {
                previewRow = previewCol = -1;
            }
            invalidate();
        }

        boolean dropFromRaw(float rawX, float rawY, int pieceIndex) {
            if (!isRawPointInside(rawX, rawY) || cell <= 0) return false;
            int[] location = new int[2];
            getLocationOnScreen(location);
            int col = (int) (((rawX - location[0]) - left) / cell);
            int row = (int) (((rawY - location[1]) - top) / cell);
            if (row < 0 || row >= SIZE || col < 0 || col >= SIZE
                    || !engine.canPlace(pieceIndex, row, col)) return false;
            selectedPiece = pieceIndex;
            shownHint = null;
            placeAt(row, col);
            return true;
        }

        void clearDragPreview() {
            previewRow = previewCol = -1;
            invalidate();
        }

        private void drawBlock(Canvas canvas, float x, float y, float size, int color) {
            rect.set(x + size * .065f, y + size * .065f,
                    x + size * .935f, y + size * .935f);
            PrimeArcadeCanvas.crystal(canvas, paint, rect, color, PrimeArcadeCanvas.phase());
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (engine.gameOver || engine.won) return true;
            float x = event.getX(), y = event.getY();
            if (cell <= 0) return true;
            int c = (int) ((x - left) / cell);
            int r = (int) ((y - top) / cell);
            if (event.getAction() == MotionEvent.ACTION_DOWN || event.getAction() == MotionEvent.ACTION_MOVE) {
                previewRow = r; previewCol = c; invalidate();
                return true;
            }
            if (event.getAction() == MotionEvent.ACTION_UP) {
                previewRow = -1; previewCol = -1;
                if (r >= 0 && r < SIZE && c >= 0 && c < SIZE) placeAt(r, c);
                invalidate();
                return true;
            }
            if (event.getAction() == MotionEvent.ACTION_CANCEL) {
                previewRow = -1;
                previewCol = -1;
                invalidate();
                return true;
            }
            return true;
        }
    }

    private final class TrayView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private int dragIndex = -1;
        private int selectionBeforeDown = -1;
        private float downRawX, downRawY;
        private boolean dragging;

        TrayView(Context context) { super(context); setClickable(true); }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float width = getWidth() / 3f;
            for (int i = 0; i < 3; i++) {
                float x = i * width + PrimeGameUi.dp(getContext(), 3);
                rect.set(x, PrimeGameUi.dp(getContext(), 4), (i + 1) * width - PrimeGameUi.dp(getContext(), 3),
                        getHeight() - PrimeGameUi.dp(getContext(), 4));
                paint.setColor(i == selectedPiece ? 0xFF285D77 : 0xFF173A54);
                canvas.drawRoundRect(rect, PrimeGameUi.dp(getContext(), 12), PrimeGameUi.dp(getContext(), 12), paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(PrimeGameUi.dp(getContext(), i == selectedPiece ? 2 : 1));
                paint.setColor(i == selectedPiece ? PrimeGameUi.GOLD : 0x55799DB5);
                canvas.drawRoundRect(rect, PrimeGameUi.dp(getContext(), 12), PrimeGameUi.dp(getContext(), 12), paint);
                paint.setStyle(Paint.Style.FILL);
                if (engine.isUsed(i)) {
                    paint.setColor(0xFF8BA0B0);
                    paint.setTextSize(PrimeGameUi.dp(getContext(), 9));
                    paint.setTextAlign(Paint.Align.CENTER);
                    canvas.drawText("USED", x + width / 2, getHeight() * .57f, paint);
                    continue;
                }
                int[][] shape = SHAPES[engine.shapeId(i)];
                int maxR = 0, maxC = 0;
                for (int[] p : shape) { maxR = Math.max(maxR, p[0]); maxC = Math.max(maxC, p[1]); }
                float block = Math.min(PrimeGameUi.dp(getContext(), 18),
                        Math.min((width - PrimeGameUi.dp(getContext(), 25)) / (maxC + 1),
                                (getHeight() - PrimeGameUi.dp(getContext(), 40)) / (maxR + 1)));
                float shapeW = (maxC + 1) * block;
                float shapeH = (maxR + 1) * block;
                float startX = x + (width - shapeW) / 2f;
                float startY = (getHeight() - shapeH) / 2f + PrimeGameUi.dp(getContext(), 2);
                int color = engine.color(i);
                for (int[] p : shape) {
                    rect.set(startX + p[1] * block + block * .06f, startY + p[0] * block + block * .06f,
                            startX + (p[1] + 1) * block - block * .06f,
                            startY + (p[0] + 1) * block - block * .06f);
                    PrimeArcadeCanvas.crystal(canvas, paint, rect, color, PrimeArcadeCanvas.phase());
                }
            }
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                dragIndex = Math.min(2, Math.max(0,
                        (int) (event.getX() / Math.max(1f, getWidth() / 3f))));
                if (engine.isUsed(dragIndex) || engine.gameOver || engine.won) {
                    dragIndex = -1;
                    return true;
                }
                downRawX = event.getRawX();
                downRawY = event.getRawY();
                dragging = false;
                selectionBeforeDown = selectedPiece;
                android.view.ViewParent downParent = getParent();
                if (downParent != null) downParent.requestDisallowInterceptTouchEvent(true);
                selectedPiece = dragIndex;
                shownHint = null;
                updateUi("SHAPE SELECTED · DRAG IT ONTO THE BOARD OR TAP A CELL");
                board.invalidate();
                tray.invalidate();
                return true;
            }
            if (action == MotionEvent.ACTION_MOVE && dragIndex >= 0) {
                float dx = event.getRawX() - downRawX;
                float dy = event.getRawY() - downRawY;
                float slop = android.view.ViewConfiguration.get(getContext()).getScaledTouchSlop();
                if (!dragging && dx * dx + dy * dy > slop * slop) {
                    dragging = true;
                    android.view.ViewParent parent = getParent();
                    if (parent != null) parent.requestDisallowInterceptTouchEvent(true);
                    PrimeGameUi.haptic(this, android.view.HapticFeedbackConstants.LONG_PRESS);
                }
                if (dragging) board.updateDragPreview(event.getRawX(), event.getRawY());
                return true;
            }
            if (action == MotionEvent.ACTION_UP && dragIndex >= 0) {
                int piece = dragIndex;
                boolean wasDragging = dragging;
                dragIndex = -1;
                dragging = false;
                android.view.ViewParent parent = getParent();
                if (parent != null) parent.requestDisallowInterceptTouchEvent(false);
                if (wasDragging) {
                    if (!board.dropFromRaw(event.getRawX(), event.getRawY(), piece)) {
                        updateUi("DROP ON A VALID HIGHLIGHTED CELL · SHAPE IS STILL SELECTED");
                    }
                } else {
                    selectedPiece = selectionBeforeDown == piece ? -1 : piece;
                    shownHint = null;
                    updateUi(selectedPiece < 0 ? "SHAPE DESELECTED"
                            : "SHAPE SELECTED · TAP A CELL OR DRAG TO PLACE");
                }
                selectionBeforeDown = -1;
                board.clearDragPreview();
                tray.invalidate();
                return true;
            }
            if (action == MotionEvent.ACTION_CANCEL) {
                dragIndex = -1;
                dragging = false;
                android.view.ViewParent parent = getParent();
                if (parent != null) parent.requestDisallowInterceptTouchEvent(false);
                board.clearDragPreview();
                return true;
            }
            return true;
        }
    }
}
