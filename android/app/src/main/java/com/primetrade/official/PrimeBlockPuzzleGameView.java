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
            for (int i = 0; i < 3; i++) {
                if (isUsed(i)) continue;
                for (int r = 0; r < SIZE; r++) {
                    for (int c = 0; c < SIZE; c++) {
                        if (canPlace(i, r, c)) return new Hint(i, r, c);
                    }
                }
            }
            return null;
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
    private int selectedPiece = -1;
    private Hint shownHint;

    public PrimeBlockPuzzleGameView(Context context) {
        super(context);
        preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        int startLevel = Math.max(1, Math.min(MAX_LEVEL, preferences.getInt("unlocked_level", 1)));
        engine = new Engine(startLevel, linesTargetForLevel(startLevel), System.nanoTime());
        setOrientation(VERTICAL);
        setPadding(PrimeGameUi.dp(context, 8), PrimeGameUi.dp(context, 8),
                PrimeGameUi.dp(context, 8), PrimeGameUi.dp(context, 16));
        setBackground(PrimeGameUi.gradient(context, 0xFF0C213A, 0xFF153F58, 0, 18));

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
        status.setBackground(PrimeGameUi.solid(context, 0xFF1C4964, 0x5579A7C1, 10));
        LayoutParams statusLp = new LayoutParams(-1, -2);
        statusLp.topMargin = PrimeGameUi.dp(context, 11);
        addView(status, statusLp);

        goalLabel = PrimeGameUi.text(context, "", 9, PrimeGameUi.GOLD, true);
        goalLabel.setGravity(Gravity.CENTER);
        goalLabel.setPadding(PrimeGameUi.dp(context, 4), PrimeGameUi.dp(context, 7),
                PrimeGameUi.dp(context, 4), PrimeGameUi.dp(context, 5));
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
        tray.setContentDescription("Three available block shapes. Tap one to select it.");
        LayoutParams trayLp = new LayoutParams(-1, PrimeGameUi.dp(context, 112));
        trayLp.topMargin = PrimeGameUi.dp(context, 4);
        addView(tray, trayLp);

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
        updateUi("READY · SELECT YOUR FIRST SHAPE");
    }

    private void addHero() {
        Context context = getContext();
        LinearLayout hero = PrimeGameUi.panel(context, 0xFF183E59, 0xFF0C2B46, 0x5575A5BD, 16);
        TextView kicker = PrimeGameUi.text(context, "PRIME TRADE  ·  GAME ZONE / ARCADE 01", 8,
                PrimeGameUi.GOLD, true);
        TextView title = PrimeGameUi.text(context, "BLOCK PUZZLE", 21, Color.WHITE, true);
        TextView sub = PrimeGameUi.text(context, "20 mission stages · Crystal blocks · Combo line clears",
                9, 0xFFD0E0EA, false);
        hero.addView(kicker);
        LayoutParams titleLp = new LayoutParams(-1, -2);
        titleLp.topMargin = PrimeGameUi.dp(context, 5);
        hero.addView(title, titleLp);
        LayoutParams subLp = new LayoutParams(-1, -2);
        subLp.topMargin = PrimeGameUi.dp(context, 4);
        hero.addView(sub, subLp);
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
        int next = engine.level + 1;
        preferences.edit().putInt("unlocked_level", Math.max(next,
                preferences.getInt("unlocked_level", 1))).apply();
        engine = new Engine(next, linesTargetForLevel(next), System.nanoTime());
        selectedPiece = -1;
        shownHint = null;
        updateUi("LEVEL " + next + " · NEW MISSION UNLOCKED");
    }

    private void showHint() {
        shownHint = engine.findHint();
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

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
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

        private void drawBlock(Canvas canvas, float x, float y, float size, int color) {
            float inset = size * .065f;
            float radius = size * .20f;
            rect.set(x + inset, y + inset + size * .065f,
                    x + size - inset, y + size - inset + size * .025f);
            paint.setColor(PrimeGameUi.blend(color, 0xFF071A2B, .48f));
            canvas.drawRoundRect(rect, radius, radius, paint);

            rect.set(x + inset, y + inset, x + size - inset, y + size - inset);
            paint.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
                    new int[]{PrimeGameUi.blend(color, Color.WHITE, .42f),
                            PrimeGameUi.blend(color, Color.WHITE, .08f),
                            PrimeGameUi.blend(color, 0xFF07192B, .32f)},
                    new float[]{0f, .48f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(rect, radius, radius, paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, size * .035f));
            paint.setColor(0xBFFFFFFF);
            rect.inset(size * .055f, size * .055f);
            canvas.drawRoundRect(rect, radius * .72f, radius * .72f, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x8FFFFFFF);
            rect.set(x + size * .20f, y + size * .16f, x + size * .80f, y + size * .245f);
            canvas.drawRoundRect(rect, size * .07f, size * .07f, paint);
            paint.setColor(0x55304A67);
            rect.set(x + size * .22f, y + size * .79f, x + size * .78f, y + size * .87f);
            canvas.drawRoundRect(rect, size * .04f, size * .04f, paint);
            paint.setColor(0x66FFFFFF);
            canvas.drawCircle(x + size * .22f, y + size * .22f, size * .035f, paint);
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

        TrayView(Context context) { super(context); }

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
                    paint.setColor(color);
                    canvas.drawRoundRect(rect, block * .18f, block * .18f, paint);
                    paint.setColor(0x55FFFFFF);
                    rect.set(rect.left + block * .12f, rect.top + block * .12f,
                            rect.right - block * .12f, rect.top + block * .28f);
                    canvas.drawRoundRect(rect, block * .05f, block * .05f, paint);
                }
            }
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (event.getAction() == MotionEvent.ACTION_UP) {
                int index = Math.min(2, Math.max(0, (int) (event.getX() / Math.max(1f, getWidth() / 3f))));
                choosePiece(index);
                return true;
            }
            return true;
        }
    }
}
