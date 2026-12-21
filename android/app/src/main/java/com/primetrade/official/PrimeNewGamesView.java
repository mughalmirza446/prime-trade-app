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
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Three complete, offline native mini-games added to the PRIME TRADE Game Zone. */
final class PrimeNewGamesView extends LinearLayout {
    private static final int TTT_LEVELS = 20;
    private static final int PUZZLE_LEVELS = 60;
    private static final int GRID_LIGHTS = 5;

    private final String gameCode;
    private final SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final BoardView board;
    private PrimeGameViewport.Tracker viewportTracker;
    private final TextView levelValue, scoreValue, bestValue, tierValue, statusValue, nextButton;
    private int level, unlocked, score, best;
    private boolean finished;
    private boolean versusComputer = true;
    private boolean flagMode;
    private char[] ttt = new char[9];
    private char tttTurn = 'X';
    private boolean tttWon;
    private boolean tttDraw;
    private int mineSize, mineCount, revealedCount, flagCount;
    private boolean[][] mines, revealed, flagged;
    private int[][] nearby;
    private boolean minesGenerated;
    private boolean mineLost;
    private boolean[][] lights = new boolean[GRID_LIGHTS][GRID_LIGHTS];
    private int lightsMoves;

    PrimeNewGamesView(Context context, String code) {
        super(context);
        if (!"tictactoe".equals(code) && !"mines".equals(code) && !"lights".equals(code)) {
            throw new IllegalArgumentException("Unknown PRIME TRADE native game: " + code);
        }
        gameCode = code;
        prefs = context.getSharedPreferences("pt_new_native_games_v1", Context.MODE_PRIVATE);
        int max = maxLevels();
        level = clamp(prefs.getInt(gameCode + "_level", 1), 1, max);
        unlocked = clamp(prefs.getInt(gameCode + "_unlocked", level), 1, max);
        level = Math.max(level, unlocked);
        best = Math.max(0, prefs.getInt(gameCode + "_best", 0));

        setOrientation(VERTICAL);
        setPadding(PrimeGameUi.dp(context, 4), PrimeGameUi.dp(context, 5),
                PrimeGameUi.dp(context, 4), PrimeGameUi.dp(context, 12));
        setBackground(PrimeGameUi.gradient(context, 0xFFF1F6FB, 0xFFE2ECF4, 0xFFB9CFDE, 18));

        LinearLayout hero = PrimeGameUi.panel(context, 0xFF153C5D, 0xFF071A31, 0xFF5FCFCE, 18);
        hero.setPadding(PrimeGameUi.dp(context, 15), PrimeGameUi.dp(context, 14),
                PrimeGameUi.dp(context, 15), PrimeGameUi.dp(context, 14));
        TextView eyebrow = PrimeGameUi.text(context, "PRIME TRADE  /  ULTRA ARCADE", 8, 0xFF8FE4E7, true);
        eyebrow.setLetterSpacing(.15f);
        hero.addView(eyebrow);
        TextView title = PrimeGameUi.text(context, gameTitle(), 21, Color.WHITE, true);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(-1, -2);
        titleLp.topMargin = PrimeGameUi.dp(context, 5);
        hero.addView(title, titleLp);
        TextView desc = PrimeGameUi.text(context, gameDescription(), 10, 0xFFD2E8F5, false);
        LinearLayout.LayoutParams descLp = new LinearLayout.LayoutParams(-1, -2);
        descLp.topMargin = PrimeGameUi.dp(context, 5);
        hero.addView(desc, descLp);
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

        board = new BoardView(context);
        board.setFocusable(true);
        board.setContentDescription(gameTitle() + " playable touch board");
        board.setBackground(PrimeGameUi.gradient(context, 0xFF102B45, 0xFF07192B, 0xFF3C708E, 18));
        LinearLayout.LayoutParams boardLp = new LinearLayout.LayoutParams(-1,
                PrimeGameUi.dp(context, responsiveBoardHeightDp()));
        boardLp.topMargin = PrimeGameUi.dp(context, 10);
        addView(board, boardLp);

        statusValue = PrimeGameUi.text(context, "", 11, 0xFF31556D, true);
        statusValue.setGravity(android.view.Gravity.CENTER);
        statusValue.setPadding(PrimeGameUi.dp(context, 8), PrimeGameUi.dp(context, 11),
                PrimeGameUi.dp(context, 8), PrimeGameUi.dp(context, 9));
        addView(statusValue, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout controls = new LinearLayout(context);
        controls.setOrientation(VERTICAL);
        controls.setPadding(0, PrimeGameUi.dp(context, 2), 0, 0);
        addView(controls, new LinearLayout.LayoutParams(-1, -2));
        buildControls(controls);

        nextButton = PrimeGameUi.button(context, "NEXT LEVEL  →", 0xFF1EAF87,
                Color.WHITE, this::nextLevel);
        nextButton.setVisibility(View.GONE);
        LinearLayout.LayoutParams nextLp = new LinearLayout.LayoutParams(-1, PrimeGameUi.dp(context, 47));
        nextLp.topMargin = PrimeGameUi.dp(context, 8);
        addView(nextButton, nextLp);

        resetLevel(false);
        viewportTracker = new PrimeGameViewport.Tracker(this, this::applyResponsiveLayout);
    }

    private int desiredBoardHeightDp() { return "mines".equals(gameCode) ? 470 : 450; }

    private int responsiveBoardHeightDp() {
        return PrimeGameViewport.adaptiveSquareDp(
                PrimeGameViewport.widthDp(this), PrimeGameViewport.heightDp(this),
                220, desiredBoardHeightDp(), 390);
    }

    private void applyResponsiveLayout() {
        LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) board.getLayoutParams();
        int target = PrimeGameUi.dp(getContext(), responsiveBoardHeightDp());
        if (params.height != target) { params.height = target; board.setLayoutParams(params); }
    }

    private int maxLevels() {
        return "tictactoe".equals(gameCode) ? TTT_LEVELS : PUZZLE_LEVELS;
    }

    private String gameTitle() {
        if ("tictactoe".equals(gameCode)) return "TIC-TAC-TOE ARENA";
        if ("mines".equals(gameCode)) return "MINESWEEPER PRO";
        return "LIGHTS OUT";
    }

    private String gameDescription() {
        if ("tictactoe".equals(gameCode)) return "Challenge the PRIME TRADE AI or play local two-player matches. Difficulty increases through 20 ranks.";
        if ("mines".equals(gameCode)) return "Reveal every safe cell, mark hidden mines and clear 60 increasingly difficult minefields.";
        return "Switch off every illuminated tile. The puzzles are generated from valid moves, so every level has a solution.";
    }

    private String tierName() {
        if ("tictactoe".equals(gameCode)) {
            if (level <= 5) return "BASIC  ·  RANDOM OPPONENT";
            if (level <= 12) return "INTERMEDIATE  ·  TACTICAL OPPONENT";
            return "EXPERT  ·  PERFECT PLAY";
        }
        if (level <= 10) return "BASIC  ·  LEVELS 01–10";
        if (level <= 25) return "INTERMEDIATE  ·  LEVELS 11–25";
        if (level <= 40) return "ADVANCED  ·  LEVELS 26–40";
        if (level <= 55) return "EXPERT  ·  LEVELS 41–55";
        return "MASTER  ·  LEVELS 56–60";
    }

    private void addStat(LinearLayout parent, String caption, TextView value, int accent) {
        LinearLayout tile = PrimeGameUi.stat(getContext(), caption, value, accent);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                PrimeGameUi.dp(getContext(), 72), 1f);
        lp.setMargins(PrimeGameUi.dp(getContext(), 3), 0,
                PrimeGameUi.dp(getContext(), 3), 0);
        parent.addView(tile, lp);
    }

    private void buildControls(LinearLayout host) {
        if ("tictactoe".equals(gameCode)) {
            addControlRow(host, new String[]{"COMPUTER OPPONENT", "TWO PLAYERS", "RESTART"},
                    new Runnable[]{() -> setComputerMode(true), () -> setComputerMode(false), () -> resetLevel(false)});
        } else if ("mines".equals(gameCode)) {
            addControlRow(host, new String[]{"FLAG MODE: OFF", "RESTART"},
                    new Runnable[]{this::toggleFlagMode, () -> resetLevel(false)});
        } else {
            addControlRow(host, new String[]{"RESET PUZZLE", "RESTART"},
                    new Runnable[]{() -> resetLevel(false), () -> resetLevel(false)});
        }
    }

    private void addControlRow(LinearLayout host, String[] labels, Runnable[] actions) {
        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(HORIZONTAL);
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            TextView button = PrimeGameUi.button(getContext(), labels[i],
                    i == 0 ? 0xFF1B4C6B : 0xFF27415B, Color.WHITE, actions[i]);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    PrimeGameUi.dp(getContext(), 45), 1f);
            lp.setMargins(PrimeGameUi.dp(getContext(), 3), 0,
                    PrimeGameUi.dp(getContext(), 3), 0);
            row.addView(button, lp);
            if ("mines".equals(gameCode) && index == 0) button.setTag("flag_mode");
        }
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, -2);
        rowLp.topMargin = PrimeGameUi.dp(getContext(), 6);
        host.addView(row, rowLp);
    }

    private void resetLevel(boolean next) {
        finished = false;
        score = 0;
        nextButton.setVisibility(View.GONE);
        if ("tictactoe".equals(gameCode)) {
            ttt = new char[9];
            tttTurn = 'X';
            tttWon = false;
            tttDraw = false;
            statusValue.setText(versusComputer ? "YOUR TURN · PLACE X" : "PLAYER 1 · PLACE X");
        } else if ("mines".equals(gameCode)) {
            prepareMines();
            statusValue.setText(mineSize + " × " + mineSize + " FIELD · " + mineCount + " HIDDEN MINES · FIRST TAP IS SAFE");
        } else {
            prepareLights();
            statusValue.setText("SWITCH OFF EVERY LIGHT · TAP A TILE TO TOGGLE ITS NEIGHBOURS");
        }
        updateHud();
        board.invalidate();
    }

    private void updateHud() {
        levelValue.setText(level + " / " + maxLevels());
        scoreValue.setText(String.valueOf(score));
        bestValue.setText(String.valueOf(best));
        tierValue.setText(tierName() + "   ·   UNLOCKED " + unlocked + " / " + maxLevels());
    }

    private void setScore(int value) {
        score = Math.max(0, value);
        if (score > best) {
            best = score;
            prefs.edit().putInt(gameCode + "_best", best).apply();
        }
        scoreValue.setText(String.valueOf(score));
        bestValue.setText(String.valueOf(best));
    }

    private void completeLevel(String detail) {
        if (finished) return;
        finished = true;
        if (level < maxLevels()) {
            unlocked = Math.max(unlocked, level + 1);
            prefs.edit().putInt(gameCode + "_unlocked", unlocked).apply();
            nextButton.setVisibility(View.VISIBLE);
        }
        prefs.edit().putInt(gameCode + "_level", level).apply();
        updateHud();
        statusValue.setText("★ LEVEL " + level + " COMPLETE · " + detail);
        PrimeGameActivityLog.record(getContext(), gameTitle(), "Level " + level + " completed", detail + " · " + score + " points");
        Toast.makeText(getContext(), "LEVEL " + level + " COMPLETE · NEXT LEVEL UNLOCKED", Toast.LENGTH_LONG).show();
        board.invalidate();
    }

    private void failLevel(String detail) {
        if (finished) return;
        finished = true;
        statusValue.setText("GAME OVER · " + detail + " · RETRY LEVEL " + level);
        board.invalidate();
    }

    private void nextLevel() {
        if (!finished || level >= unlocked || level >= maxLevels()) return;
        level++;
        prefs.edit().putInt(gameCode + "_level", level).apply();
        resetLevel(true);
    }

    private void setComputerMode(boolean enabled) {
        if (finished || versusComputer == enabled) {
            versusComputer = enabled;
            resetLevel(false);
            return;
        }
        versusComputer = enabled;
        resetLevel(false);
        statusValue.setText(enabled ? "COMPUTER OPPONENT · YOU PLAY X" : "LOCAL TWO-PLAYER MATCH · X STARTS");
    }

    private void toggleFlagMode() {
        flagMode = !flagMode;
        View button = findViewWithTag("flag_mode");
        if (button instanceof TextView) {
            ((TextView) button).setText(flagMode ? "FLAG MODE: ON" : "FLAG MODE: OFF");
            ((TextView) button).setBackground(PrimeGameUi.solid(getContext(),
                    flagMode ? 0xFF1EAF87 : 0xFF1B4C6B, 0x8879E4E8, 12));
        }
        statusValue.setText(flagMode ? "FLAG MODE · TAP A CELL TO MARK OR UNMARK A MINE" : "REVEAL MODE · TAP A CELL TO OPEN IT");
    }

    private void prepareMines() {
        mineSize = level <= 10 ? 8 : level <= 25 ? 9 : level <= 40 ? 10 : level <= 55 ? 11 : 12;
        int area = mineSize * mineSize;
        float density = .12f + Math.min(.10f, (level - 1) * .0017f);
        mineCount = Math.max(8, Math.min(area - 10, Math.round(area * density)));
        mines = new boolean[mineSize][mineSize];
        revealed = new boolean[mineSize][mineSize];
        flagged = new boolean[mineSize][mineSize];
        nearby = new int[mineSize][mineSize];
        revealedCount = 0;
        flagCount = 0;
        minesGenerated = false;
        mineLost = false;
    }

    private void generateMines(int safeRow, int safeCol) {
        int placed = 0;
        while (placed < mineCount) {
            int r = random.nextInt(mineSize);
            int c = random.nextInt(mineSize);
            if (mines[r][c] || (Math.abs(r - safeRow) <= 1 && Math.abs(c - safeCol) <= 1)) continue;
            mines[r][c] = true;
            placed++;
        }
        for (int r = 0; r < mineSize; r++) for (int c = 0; c < mineSize; c++) {
            if (mines[r][c]) continue;
            int count = 0;
            for (int dr = -1; dr <= 1; dr++) for (int dc = -1; dc <= 1; dc++) {
                int rr = r + dr, cc = c + dc;
                if (inside(rr, cc) && mines[rr][cc]) count++;
            }
            nearby[r][c] = count;
        }
        minesGenerated = true;
    }

    private boolean inside(int r, int c) {
        return r >= 0 && c >= 0 && r < mineSize && c < mineSize;
    }

    private void revealMineCell(int row, int col) {
        if (finished || !inside(row, col) || revealed[row][col] || flagged[row][col]) return;
        if (!minesGenerated) generateMines(row, col);
        if (mines[row][col]) {
            mineLost = true;
            for (int r = 0; r < mineSize; r++) for (int c = 0; c < mineSize; c++)
                if (mines[r][c]) revealed[r][c] = true;
            failLevel("A MINE EXPLODED");
            return;
        }
        revealFlood(row, col);
        setScore(revealedCount * 10 + Math.max(0, level * 5 - flagCount * 2));
        if (revealedCount >= mineSize * mineSize - mineCount) {
            completeLevel("All safe cells revealed");
        } else {
            statusValue.setText("SAFE CELLS " + revealedCount + " / " + (mineSize * mineSize - mineCount)
                    + "   ·   MINES LEFT " + Math.max(0, mineCount - flagCount));
        }
    }

    private void revealFlood(int row, int col) {
        if (!inside(row, col) || revealed[row][col] || flagged[row][col] || mines[row][col]) return;
        revealed[row][col] = true;
        revealedCount++;
        if (nearby[row][col] == 0) {
            for (int dr = -1; dr <= 1; dr++) for (int dc = -1; dc <= 1; dc++) {
                if (dr != 0 || dc != 0) revealFlood(row + dr, col + dc);
            }
        }
    }

    private void toggleMineFlag(int row, int col) {
        if (finished || !inside(row, col) || revealed[row][col]) return;
        if (!minesGenerated) generateMines(row, col);
        if (!flagged[row][col] && flagCount >= mineCount) {
            statusValue.setText("ALL FLAGS USED · CLEAR ONE BEFORE MARKING ANOTHER");
            return;
        }
        flagged[row][col] = !flagged[row][col];
        flagCount += flagged[row][col] ? 1 : -1;
        setScore(Math.max(0, revealedCount * 10 - flagCount));
        statusValue.setText("FLAGS " + flagCount + " / " + mineCount + " · " + (flagMode ? "FLAG MODE" : "REVEAL MODE"));
        board.invalidate();
    }

    private void tapTicTacToe(int row, int col) {
        if (finished || row < 0 || row >= 3 || col < 0 || col >= 3) return;
        int index = row * 3 + col;
        if (ttt[index] != 0 || (versusComputer && tttTurn != 'X')) return;
        char player = tttTurn;
        ttt[index] = player;
        if (finishTicTacToe(player)) return;
        tttTurn = player == 'X' ? 'O' : 'X';
        board.invalidate();
        if (!versusComputer) {
            statusValue.setText(tttTurn == 'X' ? "PLAYER 1 · PLACE X" : "PLAYER 2 · PLACE O");
            return;
        }
        statusValue.setText("PRIME TRADE AI IS THINKING…");
        handler.postDelayed(() -> {
            if (finished) return;
            int move = chooseTicTacToeMove();
            if (move >= 0 && ttt[move] == 0) ttt[move] = 'O';
            if (finishTicTacToe('O')) return;
            tttTurn = 'X';
            statusValue.setText("YOUR TURN · PLACE X");
            board.invalidate();
        }, 260);
    }

    private int chooseTicTacToeMove() {
        List<Integer> free = new ArrayList<>();
        for (int i = 0; i < 9; i++) if (ttt[i] == 0) free.add(i);
        if (free.isEmpty()) return -1;
        if (level <= 5) return free.get(random.nextInt(free.size()));
        for (int cell : free) {
            ttt[cell] = 'O';
            if (hasTicTacToeLine('O')) { ttt[cell] = 0; return cell; }
            ttt[cell] = 0;
        }
        for (int cell : free) {
            ttt[cell] = 'X';
            if (hasTicTacToeLine('X')) { ttt[cell] = 0; return cell; }
            ttt[cell] = 0;
        }
        if (level >= 13) {
            int bestCell = -1, bestValue = Integer.MIN_VALUE;
            for (int cell : free) {
                ttt[cell] = 'O';
                int value = minimaxTicTacToe('X', 0);
                ttt[cell] = 0;
                if (value > bestValue) { bestValue = value; bestCell = cell; }
            }
            if (bestCell >= 0) return bestCell;
        }
        int[] priority = {4,0,2,6,8,1,3,5,7};
        for (int p : priority) if (ttt[p] == 0) return p;
        return free.get(0);
    }

    private int minimaxTicTacToe(char turn, int depth) {
        if (hasTicTacToeLine('O')) return 10 - depth;
        if (hasTicTacToeLine('X')) return depth - 10;
        boolean empty = false;
        for (char value : ttt) if (value == 0) empty = true;
        if (!empty) return 0;
        boolean maximizing = turn == 'O';
        int bestValue = maximizing ? Integer.MIN_VALUE : Integer.MAX_VALUE;
        for (int i = 0; i < 9; i++) if (ttt[i] == 0) {
            ttt[i] = turn;
            int value = minimaxTicTacToe(turn == 'O' ? 'X' : 'O', depth + 1);
            ttt[i] = 0;
            bestValue = maximizing ? Math.max(bestValue, value) : Math.min(bestValue, value);
        }
        return bestValue;
    }

    private boolean finishTicTacToe(char mark) {
        if (hasTicTacToeLine(mark)) {
            int roundScore = mark == 'X' ? 250 + level * 30 : Math.max(0, 50 + level * 5);
            setScore(roundScore);
            if (mark == 'X' || !versusComputer) completeLevel(mark + " WON THE MATCH");
            else failLevel("THE COMPUTER WON THIS ROUND");
            board.invalidate();
            return true;
        }
        boolean full = true;
        for (char value : ttt) if (value == 0) full = false;
        if (full) {
            setScore(80 + level * 10);
            tttDraw = true;
            if (!versusComputer) completeLevel("MATCH DRAW");
            else {
                statusValue.setText("DRAW · LEVEL " + level + " CLEARED");
                completeLevel("DRAW AGAINST THE COMPUTER");
            }
            board.invalidate();
            return true;
        }
        return false;
    }

    private boolean hasTicTacToeLine(char mark) {
        int[][] lines = {{0,1,2},{3,4,5},{6,7,8},{0,3,6},{1,4,7},{2,5,8},{0,4,8},{2,4,6}};
        for (int[] line : lines) if (ttt[line[0]] == mark && ttt[line[1]] == mark && ttt[line[2]] == mark) return true;
        return false;
    }

    private void prepareLights() {
        lights = new boolean[GRID_LIGHTS][GRID_LIGHTS];
        lightsMoves = 0;
        int scrambleCount = Math.min(120, 4 + level * 2);
        for (int i = 0; i < scrambleCount; i++) {
            int r = random.nextInt(GRID_LIGHTS);
            int c = random.nextInt(GRID_LIGHTS);
            toggleLightPattern(r, c);
        }
        if (allLightsOff()) toggleLightPattern(2, 2);
    }

    private void toggleLightPattern(int row, int col) {
        lights[row][col] = !lights[row][col];
        if (row > 0) lights[row - 1][col] = !lights[row - 1][col];
        if (row + 1 < GRID_LIGHTS) lights[row + 1][col] = !lights[row + 1][col];
        if (col > 0) lights[row][col - 1] = !lights[row][col - 1];
        if (col + 1 < GRID_LIGHTS) lights[row][col + 1] = !lights[row][col + 1];
    }

    private boolean allLightsOff() {
        for (boolean[] row : lights) for (boolean value : row) if (value) return false;
        return true;
    }

    private void tapLight(int row, int col) {
        if (finished || row < 0 || row >= GRID_LIGHTS || col < 0 || col >= GRID_LIGHTS) return;
        toggleLightPattern(row, col);
        lightsMoves++;
        setScore(Math.max(0, 700 + level * 15 - lightsMoves * 12));
        if (allLightsOff()) completeLevel("Solved in " + lightsMoves + " moves");
        else statusValue.setText("MOVES " + lightsMoves + " · LIGHTS REMAINING " + countLights());
        board.invalidate();
    }

    private int countLights() {
        int count = 0;
        for (boolean[] row : lights) for (boolean value : row) if (value) count++;
        return count;
    }

    private int clamp(int value, int minimum, int maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    @Override protected void onDetachedFromWindow() {
        handler.removeCallbacksAndMessages(null);
        super.onDetachedFromWindow();
    }

    private final class BoardView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private android.animation.ValueAnimator ambientAnimator;
        private final RectF rect = new RectF();
        private final Path materialPath = new Path();
        private float downX, downY;

        BoardView(Context context) {
            super(context);
            setFocusable(true);
            setClickable(true);
            setLayerType(View.LAYER_TYPE_HARDWARE, null);
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (ambientAnimator == null) ambientAnimator = PrimeArcadeCanvas.startAmbient(this);
        }

        @Override protected void onDetachedFromWindow() {
            if (ambientAnimator != null) { ambientAnimator.cancel(); ambientAnimator = null; }
            super.onDetachedFromWindow();
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            PrimeArcadeCanvas.backdrop(canvas, p, w, h,
                    0xFF071A2A, 0xFF103D50, 0xFF20D9B6, 0xFF63B7FF,
                    PrimeArcadeCanvas.phase());
            if ("tictactoe".equals(gameCode)) drawTicTacToe(canvas, w, h);
            else if ("mines".equals(gameCode)) drawMines(canvas, w, h);
            else drawLights(canvas, w, h);
            PrimeArcadeCanvas.woodFrame(canvas,p,new RectF(1,1,w-1,h-1),
                    PrimeGameUi.dp(getContext(),17),getResources().getDisplayMetrics().density,PrimeArcadeCanvas.phase());
        }

        private void drawTicTacToe(Canvas c, float w, float h) {
            float side = Math.min(w - PrimeGameUi.dp(getContext(), 34), h - PrimeGameUi.dp(getContext(), 32));
            float gap = PrimeGameUi.dp(getContext(), 9);
            float cell = (side - gap * 2) / 3f;
            float left = (w - side) / 2f, top = (h - side) / 2f;
            rect.set(left-7,top-7,left+side+7,top+side+7);
            PrimeArcadeCanvas.woodFrame(c,p,rect,PrimeGameUi.dp(getContext(),18),
                    getResources().getDisplayMetrics().density,PrimeArcadeCanvas.phase());
            for (int i = 0; i < 9; i++) {
                int r = i / 3, col = i % 3;
                float x = left + col * (cell + gap), y = top + r * (cell + gap);
                rect.set(x, y, x + cell, y + cell);
                PrimeArcadeCanvas.raisedTile(c,p,rect,PrimeGameUi.dp(getContext(),14),
                        0xFFFFF3DB,0xFFDCC69F,0xFF73502F,0xFFF0D7A8,
                        PrimeGameUi.dp(getContext(),4),PrimeArcadeCanvas.phase());
                char mark = ttt[i];
                if (mark == 'X') {
                    p.setColor(0xFF79E8ED);
                    p.setStrokeWidth(PrimeGameUi.dp(getContext(), Math.max(4, cell * .075f)));
                    p.setStrokeCap(Paint.Cap.ROUND);
                    p.setStyle(Paint.Style.STROKE);
                    c.drawLine(x + cell * .28f, y + cell * .28f, x + cell * .72f, y + cell * .72f, p);
                    c.drawLine(x + cell * .72f, y + cell * .28f, x + cell * .28f, y + cell * .72f, p);
                    p.setStyle(Paint.Style.FILL);
                } else if (mark == 'O') {
                    p.setColor(0xFFFFD477);
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(PrimeGameUi.dp(getContext(), Math.max(4, cell * .075f)));
                    c.drawCircle(x + cell / 2f, y + cell / 2f, cell * .24f, p);
                    p.setStyle(Paint.Style.FILL);
                }
            }
            p.setColor(0xFFE7C989);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            p.setTextSize(PrimeGameUi.dp(getContext(), 10));
            String matchLabel = versusComputer ? "YOU  ✕     VS     PRIME TRADE AI  ◯"
                    : "PLAYER 1  ✕     VS     PLAYER 2  ◯";
            c.drawText(matchLabel,
                    w / 2f, Math.min(h - PrimeGameUi.dp(getContext(), 12), top + side + PrimeGameUi.dp(getContext(), 25)), p);
        }

        private void drawMines(Canvas c, float w, float h) {
            if (mines == null) return;
            float gap = PrimeGameUi.dp(getContext(), mineSize >= 11 ? 3 : 4);
            float side = Math.min(w - PrimeGameUi.dp(getContext(), 18), h - PrimeGameUi.dp(getContext(), 20));
            float cell = (side - gap * (mineSize - 1)) / mineSize;
            float left = (w - (cell * mineSize + gap * (mineSize - 1))) / 2f;
            float top = (h - (cell * mineSize + gap * (mineSize - 1))) / 2f;
            rect.set(left-gap*1.5f,top-gap*1.5f,left+cell*mineSize+gap*(mineSize+.5f),
                    top+cell*mineSize+gap*(mineSize+.5f));
            PrimeArcadeCanvas.woodFrame(c,p,rect,PrimeGameUi.dp(getContext(),10),
                    getResources().getDisplayMetrics().density,PrimeArcadeCanvas.phase());
            for (int r = 0; r < mineSize; r++) for (int col = 0; col < mineSize; col++) {
                float x = left + col * (cell + gap), y = top + r * (cell + gap);
                rect.set(x, y, x + cell, y + cell);
                if(revealed[r][col]&&mines[r][col]){
                    p.setShader(new RadialGradient(x+cell*.3f,y+cell*.25f,cell*.9f,
                            new int[]{0xFFFFB6A8,0xFFB73A4C,0xFF4D1223},null,Shader.TileMode.CLAMP));
                    c.drawRoundRect(rect,PrimeGameUi.dp(getContext(),4),PrimeGameUi.dp(getContext(),4),p);
                    p.setShader(null);
                }else{
                    materialPath.reset();materialPath.addRoundRect(rect,PrimeGameUi.dp(getContext(),4),
                            PrimeGameUi.dp(getContext(),4),Path.Direction.CW);
                    PrimeArcadeCanvas.inlaySurface(c,p,materialPath,rect,!revealed[r][col],
                            PrimeGameUi.dp(getContext(),.55f),PrimeArcadeCanvas.phase());
                }
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(PrimeGameUi.dp(getContext(),.6f));
                p.setColor(0x997C6448);c.drawRoundRect(rect,PrimeGameUi.dp(getContext(),4),
                        PrimeGameUi.dp(getContext(),4),p);p.setStyle(Paint.Style.FILL);
                if (flagged[r][col]) {
                    p.setColor(0xFFFFD477);
                    p.setTextSize(cell * .63f);
                    p.setTextAlign(Paint.Align.CENTER);
                    p.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                    c.drawText("⚑", x + cell / 2, y + cell * .72f, p);
                } else if (revealed[r][col]) {
                    if (mines[r][col]) {
                        p.setColor(0xFF681C2A);
                        p.setTextSize(cell * .62f);
                        p.setTextAlign(Paint.Align.CENTER);
                        c.drawText("✹", x + cell / 2, y + cell * .73f, p);
                    } else if (nearby[r][col] > 0) {
                        int[] colours = {0,0xFF2473B8,0xFF278D62,0xFFCE684A,0xFF8157B6,0xFFAD7132,0xFF277B85,0xFF444D62,0xFF7A7A7A};
                        p.setColor(colours[nearby[r][col]]);
                        p.setTextSize(cell * .62f);
                        p.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                        p.setTextAlign(Paint.Align.CENTER);
                        c.drawText(String.valueOf(nearby[r][col]), x + cell / 2, y + cell * .73f, p);
                    }
                } else {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(PrimeGameUi.dp(getContext(), .7f));
                    p.setColor(0x668EE9FF);
                    c.drawRoundRect(rect, PrimeGameUi.dp(getContext(), 4), PrimeGameUi.dp(getContext(), 4), p);
                    p.setStyle(Paint.Style.FILL);
                }
            }
            p.setColor(0xFFE9D8B8);
            p.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            p.setTextSize(PrimeGameUi.dp(getContext(), 9));
            p.setTextAlign(Paint.Align.CENTER);
            c.drawText("FLAGS " + flagCount + " / " + mineCount,
                    w / 2f, h - PrimeGameUi.dp(getContext(), 8), p);
        }

        private void drawLights(Canvas c, float w, float h) {
            float side = Math.min(w - PrimeGameUi.dp(getContext(), 34), h - PrimeGameUi.dp(getContext(), 28));
            float gap = PrimeGameUi.dp(getContext(), 9);
            float cell = (side - gap * (GRID_LIGHTS - 1)) / GRID_LIGHTS;
            float left = (w - side) / 2f, top = (h - side) / 2f;
            rect.set(left-7,top-7,left+side+7,top+side+7);
            PrimeArcadeCanvas.woodFrame(c,p,rect,PrimeGameUi.dp(getContext(),16),
                    getResources().getDisplayMetrics().density,PrimeArcadeCanvas.phase());
            for (int r = 0; r < GRID_LIGHTS; r++) for (int col = 0; col < GRID_LIGHTS; col++) {
                float x = left + col * (cell + gap), y = top + r * (cell + gap);
                rect.set(x, y, x + cell, y + cell);
                PrimeArcadeCanvas.raisedTile(c,p,rect,PrimeGameUi.dp(getContext(),12),
                        lights[r][col]?0xFFFFFBE6:0xFF416783,
                        lights[r][col]?0xFFFFD776:0xFF1E425D,
                        lights[r][col]?0xFF80502A:0xFF091D32,
                        lights[r][col]?0xFFFFF3C6:0xFF83CEE9,
                        PrimeGameUi.dp(getContext(),4.5f),PrimeArcadeCanvas.phase());
                if (lights[r][col]) PrimeArcadeCanvas.glow(c, p, x + cell / 2, y + cell / 2, cell * .38f, 0xFFFFD477, 80);
            }
            p.setColor(0xFFE9D8B8);
            p.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            p.setTextSize(PrimeGameUi.dp(getContext(), 9));
            p.setTextAlign(Paint.Align.CENTER);
            c.drawText(countLights() + " LIGHTS ON  ·  " + lightsMoves + " MOVES",
                    w / 2f, h - PrimeGameUi.dp(getContext(), 8), p);
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                downX = event.getX();
                downY = event.getY();
                return true;
            }
            if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                if (finished) return true;
                float x = event.getX(), y = event.getY();
                if ("tictactoe".equals(gameCode)) tapTicTacToeCell(x, y);
                else if ("mines".equals(gameCode)) tapMineCell(x, y);
                else tapLightCell(x, y);
                performClick();
                return true;
            }
            return true;
        }

        private void tapTicTacToeCell(float x, float y) {
            float side = Math.min(getWidth() - PrimeGameUi.dp(getContext(), 34), getHeight() - PrimeGameUi.dp(getContext(), 32));
            float gap = PrimeGameUi.dp(getContext(), 9);
            float cell = (side - gap * 2) / 3f;
            float left = (getWidth() - side) / 2f, top = (getHeight() - side) / 2f;
            int col = (int) ((x - left) / (cell + gap));
            int row = (int) ((y - top) / (cell + gap));
            if (row < 0 || row > 2 || col < 0 || col > 2) return;
            float insideX = x - left - col * (cell + gap);
            float insideY = y - top - row * (cell + gap);
            if (insideX > cell || insideY > cell) return;
            tapTicTacToe(row, col);
        }

        private void tapMineCell(float x, float y) {
            float gap = PrimeGameUi.dp(getContext(), mineSize >= 11 ? 3 : 4);
            float side = Math.min(getWidth() - PrimeGameUi.dp(getContext(), 18), getHeight() - PrimeGameUi.dp(getContext(), 20));
            float cell = (side - gap * (mineSize - 1)) / mineSize;
            float left = (getWidth() - (cell * mineSize + gap * (mineSize - 1))) / 2f;
            float top = (getHeight() - (cell * mineSize + gap * (mineSize - 1))) / 2f;
            int col = (int) ((x - left) / (cell + gap));
            int row = (int) ((y - top) / (cell + gap));
            if (!inside(row, col)) return;
            float withinX = x - left - col * (cell + gap);
            float withinY = y - top - row * (cell + gap);
            if (withinX > cell || withinY > cell) return;
            if (flagMode) toggleMineFlag(row, col); else revealMineCell(row, col);
            board.invalidate();
        }

        private void tapLightCell(float x, float y) {
            float side = Math.min(getWidth() - PrimeGameUi.dp(getContext(), 34), getHeight() - PrimeGameUi.dp(getContext(), 28));
            float gap = PrimeGameUi.dp(getContext(), 9);
            float cell = (side - gap * (GRID_LIGHTS - 1)) / GRID_LIGHTS;
            float left = (getWidth() - side) / 2f, top = (getHeight() - side) / 2f;
            int col = (int) ((x - left) / (cell + gap));
            int row = (int) ((y - top) / (cell + gap));
            if (row < 0 || row >= GRID_LIGHTS || col < 0 || col >= GRID_LIGHTS) return;
            float withinX = x - left - col * (cell + gap);
            float withinY = y - top - row * (cell + gap);
            if (withinX > cell || withinY > cell) return;
            tapLight(row, col);
        }

        @Override public boolean performClick() {
            super.performClick();
            return true;
        }
    }
}
