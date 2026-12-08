package com.primetrade.official;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Prime Snake: a 20-level, fully offline mini-game.
 * Game records stay on this device and are isolated from business records and APIs.
 */
public final class PrimeSnakeGameView extends LinearLayout {
    private static final int NAVY = 0xFF102B3D;
    private static final int GOLD = 0xFFFFD27A;
    private static final int GREEN = 0xFF40E0A0;
    private static final int BOARD = 0xFF0B2435;
    private static final int LEVELS = 20;
    private static final int FOOD_PER_LEVEL = 3;
    private static final int MAX_RECORDS = 20;
    private static final String PREFS = "prime_snake_local_game";
    private static final String HISTORY_KEY = "run_history_v2";

    enum Direction { UP, DOWN, LEFT, RIGHT }

    static final class Cell {
        final int x;
        final int y;
        Cell(int x, int y) { this.x = x; this.y = y; }
    }

    /** Pure local game rules, separated from Android controls for unit testing. */
    static final class GameEngine {
        private final int columns;
        private final int rows;
        private final Random random;
        private final ArrayList<Cell> snake = new ArrayList<>();
        private final ArrayList<Cell> obstacles = new ArrayList<>();
        private Cell food;
        private Direction direction = Direction.RIGHT;
        private Direction nextDirection = Direction.RIGHT;
        private boolean turnQueued;
        private boolean gameOver;
        private boolean victory;
        private boolean levelAdvanced;
        private int score;
        private int level = 1;
        private int foodsThisLevel;

        GameEngine(int columns, int rows, Random random) {
            if (columns < 6 || rows < 6) throw new IllegalArgumentException("Board is too small.");
            this.columns = columns;
            this.rows = rows;
            this.random = random == null ? new Random() : random;
            reset();
        }

        void reset() {
            snake.clear();
            int x = columns / 2;
            int y = rows / 2;
            snake.add(new Cell(x, y));
            snake.add(new Cell(x - 1, y));
            snake.add(new Cell(x - 2, y));
            snake.add(new Cell(x - 3, y));
            direction = Direction.RIGHT;
            nextDirection = Direction.RIGHT;
            turnQueued = false;
            gameOver = false;
            victory = false;
            levelAdvanced = false;
            score = 0;
            level = 1;
            foodsThisLevel = 0;
            buildObstacles();
            spawnFood();
        }

        void turn(Direction wanted) {
            if (wanted == null || gameOver || turnQueued || wanted == direction) return;
            boolean reverse =
                    (direction == Direction.UP && wanted == Direction.DOWN) ||
                    (direction == Direction.DOWN && wanted == Direction.UP) ||
                    (direction == Direction.LEFT && wanted == Direction.RIGHT) ||
                    (direction == Direction.RIGHT && wanted == Direction.LEFT);
            if (!reverse) {
                nextDirection = wanted;
                turnQueued = true;
            }
        }

        boolean step() {
            if (gameOver) return true;
            direction = nextDirection;
            turnQueued = false;
            Cell head = snake.get(0);
            int x = head.x;
            int y = head.y;
            if (direction == Direction.UP) y--;
            else if (direction == Direction.DOWN) y++;
            else if (direction == Direction.LEFT) x--;
            else x++;

            boolean grows = food != null && x == food.x && y == food.y;
            if (x < 0 || x >= columns || y < 0 || y >= rows || contains(obstacles, x, y)) {
                gameOver = true;
                return true;
            }

            // Moving into the current tail cell is legal when that tail moves away this tick.
            int collisionLimit = snake.size() - (grows ? 0 : 1);
            for (int i = 0; i < collisionLimit; i++) {
                Cell part = snake.get(i);
                if (part.x == x && part.y == y) {
                    gameOver = true;
                    return true;
                }
            }

            snake.add(0, new Cell(x, y));
            if (grows) {
                score++;
                foodsThisLevel++;
                if (foodsThisLevel >= FOOD_PER_LEVEL) {
                    if (level >= LEVELS) {
                        victory = true;
                        gameOver = true;
                        food = null;
                        return true;
                    }
                    level++;
                    foodsThisLevel = 0;
                    buildObstacles();
                    // New obstacles are deliberately kept away from the level-start lane.
                    if (contains(obstacles, x, y)) {
                        gameOver = true;
                        return true;
                    }
                    levelAdvanced = true;
                }
                spawnFood();
            } else {
                snake.remove(snake.size() - 1);
            }
            return gameOver;
        }

        private void buildObstacles() {
            obstacles.clear();
            if (level < 4) return;
            if (level < 7) {
                vertical(4, 3, 7);
                vertical(columns - 5, rows - 8, rows - 4);
            } else if (level < 11) {
                vertical(3, 3, 8);
                vertical(columns - 4, rows - 9, rows - 3);
                horizontal(3, 4, 8);
                horizontal(rows - 4, columns - 9, columns - 5);
            } else if (level < 16) {
                vertical(5, 2, 6);
                vertical(5, 11, rows - 3);
                vertical(columns - 6, 3, 7);
                vertical(columns - 6, 12, rows - 2);
                horizontal(5, 6, 10);
                horizontal(rows - 5, columns - 11, columns - 7);
            } else {
                vertical(3, 2, 7);
                vertical(3, 11, rows - 2);
                vertical(7, 2, 5);
                vertical(7, 12, rows - 2);
                vertical(columns - 4, 3, 8);
                vertical(columns - 4, 10, rows - 2);
                horizontal(4, 4, 6);
                horizontal(rows - 5, columns - 8, columns - 5);
            }
        }

        private void vertical(int x, int fromY, int toY) {
            for (int y = fromY; y <= toY; y++) addObstacle(x, y);
        }

        private void horizontal(int y, int fromX, int toX) {
            for (int x = fromX; x <= toX; x++) addObstacle(x, y);
        }

        private void addObstacle(int x, int y) {
            if (x < 1 || x >= columns - 1 || y < 1 || y >= rows - 1) return;
            if (contains(snake, x, y)) return;
            if (!contains(obstacles, x, y)) obstacles.add(new Cell(x, y));
        }

        private boolean contains(List<Cell> cells, int x, int y) {
            for (Cell cell : cells) if (cell.x == x && cell.y == y) return true;
            return false;
        }

        private void spawnFood() {
            ArrayList<Cell> free = new ArrayList<>();
            for (int y = 1; y < rows - 1; y++) {
                for (int x = 1; x < columns - 1; x++) {
                    if (!contains(snake, x, y) && !contains(obstacles, x, y)) free.add(new Cell(x, y));
                }
            }
            food = free.isEmpty() ? null : free.get(random.nextInt(free.size()));
            if (food == null) {
                victory = true;
                gameOver = true;
            }
        }

        int score() { return score; }
        int level() { return level; }
        int foodsThisLevel() { return foodsThisLevel; }
        int foodsNeededThisLevel() { return FOOD_PER_LEVEL; }
        boolean isGameOver() { return gameOver; }
        boolean isVictory() { return victory; }
        boolean consumeLevelAdvanced() {
            boolean value = levelAdvanced;
            levelAdvanced = false;
            return value;
        }
        int length() { return snake.size(); }
        int headX() { return snake.get(0).x; }
        int headY() { return snake.get(0).y; }
        Direction direction() { return direction; }
        Cell food() { return food; }
        List<Cell> snake() { return Collections.unmodifiableList(snake); }
        List<Cell> obstacles() { return Collections.unmodifiableList(obstacles); }

        // Deterministic placement hook for local unit tests; it does not affect normal play.
        void placeFoodForTest(int x, int y) {
            if (x < 1 || x >= columns - 1 || y < 1 || y >= rows - 1 ||
                    contains(snake, x, y) || contains(obstacles, x, y)) {
                throw new IllegalArgumentException("Test food cell is not free.");
            }
            food = new Cell(x, y);
        }

        void setLevelForTest(int wantedLevel, int priorScore) {
            level = Math.max(1, Math.min(LEVELS, wantedLevel));
            score = Math.max(0, priorScore);
            foodsThisLevel = 0;
            gameOver = false;
            victory = false;
            levelAdvanced = false;
            buildObstacles();
            spawnFood();
        }
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final GameEngine engine = new GameEngine(18, 18, new Random());
    private final SharedPreferences preferences;
    private final TextView scoreText;
    private final TextView bestText;
    private final TextView levelText;
    private final TextView stateText;
    private final TextView pauseButton;
    private final TextView recordNotice;
    private final TextView recordsList;
    private final ProgressBar levelProgress;
    private final BoardView boardView;
    private boolean started;
    private boolean running;
    private boolean runSaved;
    private boolean adShownThisRun;
    private int baseTickMillis = 175;
    private int bestScore;
    private int runStartBestScore;
    private long runStartedAt;
    private boolean currentRunNewRecord;

    private final Runnable gameTick = new Runnable() {
        @Override public void run() {
            if (!running) return;
            boolean ended = engine.step();
            updateScores();
            updateLevelProgress();
            boardView.invalidate();
            if (ended || engine.isGameOver()) {
                running = false;
                saveRunRecord();
                stateText.setText(engine.isVictory()
                        ? "🏆 20 LEVELS COMPLETE  ·  CHAMPION!"
                        : "GAME OVER  ·  SCORE " + engine.score());
                pauseButton.setText("PLAY AGAIN");
                boardView.invalidate();
                return;
            }
            if (engine.consumeLevelAdvanced()) {
                stateText.setText("LEVEL " + engine.level() + " UNLOCKED  ·  GET READY");
                recordNotice.setText("LEVEL UP! Difficulty increased. Keep your total score going.");
                recordNotice.setVisibility(View.VISIBLE);

                // One optional interstitial per run, only at the natural break after level 10.
                // Never interrupt a live movement tick; if no ad is ready, continue immediately.
                if (engine.level() == 11 && !adShownThisRun && getContext() instanceof Activity) {
                    adShownThisRun = true;
                    running = false;
                    handler.removeCallbacks(this);
                    boolean shown = PrimeTradeAds.showSnakeInterstitial((Activity) getContext(), () -> {
                        if (!started || engine.isGameOver()) return;
                        running = true;
                        stateText.setText("LEVEL " + engine.level() + " / 20  ·  BACK TO THE GAME");
                        pauseButton.setText("PAUSE");
                        handler.removeCallbacks(gameTick);
                        handler.postDelayed(gameTick, tickMillisForLevel());
                    });
                    if (shown) return;
                }
                running = true;
                handler.postDelayed(this, Math.max(420, tickMillisForLevel()));
                return;
            }
            handler.postDelayed(this, tickMillisForLevel());
        }
    };

    public PrimeSnakeGameView(Context context) {
        super(context);
        if (context instanceof Activity) PrimeTradeAds.refreshConsentAndPrepare((Activity) context);
        preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        bestScore = preferences.getInt("best_score", 0);
        setOrientation(VERTICAL);
        setPadding(dp(12), dp(10), dp(12), dp(16));
        setBackgroundColor(0xFFF3F6FA);

        TextView intro = label(context,
                "PRIME SNAKE  /  ARCADE EDITION\n20 levels · swipe or use the D-pad · fully offline challenge.",
                12, Color.WHITE);
        intro.setLineSpacing(dp(4), 1f);
        intro.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        intro.setPadding(dp(14), dp(13), dp(14), dp(13));
        intro.setBackground(gradientPanel(0xFF0B1F34,0xFF245762,19,0xFFD6AA61));
        intro.setElevation(dp(3));
        addView(intro, new LayoutParams(-1, -2));

        LinearLayout stats = new LinearLayout(context);
        stats.setOrientation(HORIZONTAL);
        stats.setGravity(Gravity.CENTER_VERTICAL);
        stats.setPadding(dp(12), dp(10), dp(12), dp(10));
        stats.setBackground(gradientPanel(0xFFFFFFFF,0xFFF5F8FB,18,0xFFDCE5ED));
        stats.setElevation(dp(2));
        LayoutParams statsLp = new LayoutParams(-1, -2);
        statsLp.topMargin = dp(10);
        addView(stats, statsLp);

        LinearLayout levelBlock = new LinearLayout(context);
        levelBlock.setOrientation(VERTICAL);
        levelText = label(context, "LEVEL 01 / 20", 9, 0xFF6B7C8C);
        TextView levelValue = label(context, "STAGE", 8, 0xFF8998A5);
        levelBlock.addView(levelText);
        levelBlock.addView(levelValue);
        stats.addView(levelBlock, new LayoutParams(0, -2, 1));

        LinearLayout scoreBlock = new LinearLayout(context);
        scoreBlock.setOrientation(VERTICAL);
        scoreBlock.setGravity(Gravity.CENTER);
        scoreBlock.addView(label(context, "TOTAL SCORE", 8, 0xFF748494));
        scoreText = label(context, "0", 23, NAVY);
        scoreText.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        scoreBlock.addView(scoreText);
        stats.addView(scoreBlock, new LayoutParams(0, -2, 1));

        LinearLayout bestBlock = new LinearLayout(context);
        bestBlock.setOrientation(VERTICAL);
        bestBlock.setGravity(Gravity.END);
        bestBlock.addView(label(context, "PERSONAL BEST", 8, 0xFF748494));
        bestText = label(context, String.valueOf(bestScore), 18, 0xFF9A6A22);
        bestText.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        bestBlock.addView(bestText);
        stats.addView(bestBlock, new LayoutParams(0, -2, 1));

        Spinner speed = new Spinner(context);
        String[] speedOptions = {"Easy", "Normal", "Fast"};
        speed.setAdapter(new ArrayAdapter<>(context, android.R.layout.simple_spinner_dropdown_item, speedOptions));
        speed.setSelection(1);
        speed.setContentDescription("Prime Snake starting speed");
        speed.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                baseTickMillis = position == 0 ? 225 : position == 2 ? 132 : 175;
                if (running) {
                    handler.removeCallbacks(gameTick);
                    handler.postDelayed(gameTick, tickMillisForLevel());
                }
            }
            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });
        LayoutParams speedLp = new LayoutParams(dp(92), dp(42));
        speedLp.leftMargin = dp(4);
        stats.addView(speed, speedLp);

        levelProgress = new ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal);
        levelProgress.setMax(FOOD_PER_LEVEL);
        levelProgress.setProgress(0);
        levelProgress.setProgressTintList(android.content.res.ColorStateList.valueOf(0xFF1AA67A));
        levelProgress.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFFDCE6E6));
        LayoutParams progressLp = new LayoutParams(-1, dp(7));
        progressLp.topMargin = dp(9);
        addView(levelProgress, progressLp);

        boardView = new BoardView(context);
        boardView.setContentDescription("Prime Snake 20-level game board. Swipe up, down, left or right to steer.");
        boardView.setOnDirection(this::changeDirection);
        LayoutParams boardLp = new LayoutParams(-1, dp(326));
        boardLp.topMargin = dp(12);
        addView(boardView, boardLp);

        stateText = label(context, "READY  ·  TAP START TO ENTER LEVEL 01", 10, NAVY);
        stateText.setGravity(Gravity.CENTER);
        stateText.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        stateText.setPadding(dp(10),dp(4),dp(10),dp(4));
        stateText.setBackground(panel(0xFFEAF0F5,13,0xFFD9E3EB));
        LayoutParams stateLp = new LayoutParams(-1, dp(34));
        stateLp.topMargin = dp(5);
        addView(stateText, stateLp);

        recordNotice = label(context, "NEW RECORDS WILL APPEAR HERE", 10, 0xFF805A20);
        recordNotice.setGravity(Gravity.CENTER);
        recordNotice.setPadding(dp(10), dp(9), dp(10), dp(9));
        recordNotice.setBackground(gradientPanel(0xFFFFF6E6,0xFFFFEBC6,14,0xFFE9D19D));
        LayoutParams noticeLp = new LayoutParams(-1, -2);
        noticeLp.topMargin = dp(5);
        addView(recordNotice, noticeLp);
        recordNotice.setVisibility(View.GONE);

        TextView controllerTitle = label(context, "DIRECTION CONTROLLER", 9, 0xFF6B7A89);
        controllerTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        controllerTitle.setGravity(Gravity.CENTER);
        LayoutParams controllerTitleLp = new LayoutParams(-1, dp(24));
        controllerTitleLp.topMargin = dp(5);
        addView(controllerTitle, controllerTitleLp);
        addDirectionPad(context);

        LinearLayout actions = new LinearLayout(context);
        actions.setOrientation(HORIZONTAL);
        LayoutParams actionsLp = new LayoutParams(-1, dp(48));
        actionsLp.topMargin = dp(9);
        addView(actions, actionsLp);

        TextView startButton = action(context, "START / NEXT", 0xFF123A5A, Color.WHITE);
        startButton.setBackground(gradientPanel(0xFF0D2A40,0xFF1E5362,15,0xFFD6AA61));
        startButton.setContentDescription("Start or continue Prime Snake");
        startButton.setOnClickListener(v -> startOrResume());
        actions.addView(startButton, new LayoutParams(0, -1, 1));

        pauseButton = action(context, "PAUSE", 0xFFE8EEF3, NAVY);
        pauseButton.setBackground(gradientPanel(0xFFEDF3F7,0xFFDCE7EE,15,0xFFD1DDE6));
        pauseButton.setContentDescription("Pause or resume Prime Snake");
        pauseButton.setOnClickListener(v -> togglePause());
        LayoutParams pauseLp = new LayoutParams(0, -1, 1);
        pauseLp.leftMargin = dp(7);
        actions.addView(pauseButton, pauseLp);

        TextView restartButton = action(context, "NEW RUN", 0xFFFFF3DE, 0xFF815A21);
        restartButton.setBackground(gradientPanel(0xFFFFF7E9,0xFFF1DDB7,15,0xFFE6D0A4));
        restartButton.setContentDescription("Start a fresh Prime Snake run from level one");
        restartButton.setOnClickListener(v -> restart());
        LayoutParams restartLp = new LayoutParams(0, -1, 1);
        restartLp.leftMargin = dp(7);
        actions.addView(restartButton, restartLp);

        TextView recordTitle = label(context, "🏆  YOUR ARCADE RECORDS  ·  TOP 5", 11, NAVY);
        recordTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        LayoutParams recordTitleLp = new LayoutParams(-1, dp(28));
        recordTitleLp.topMargin = dp(13);
        addView(recordTitle, recordTitleLp);

        recordsList = label(context, "No runs recorded yet. Your best runs will be kept on this phone.", 10, 0xFF5F7080);
        recordsList.setPadding(dp(12), dp(11), dp(12), dp(11));
        recordsList.setBackground(gradientPanel(Color.WHITE,0xFFF6F9FC,16,0xFFDCE5ED));
        addView(recordsList, new LayoutParams(-1, -2));

        updateScores();
        updateLevelProgress();
        renderRecords();
    }

    private interface DirectionListener { void onDirection(Direction direction); }

    private void addDirectionPad(Context context) {
        LinearLayout pad = new LinearLayout(context);
        pad.setOrientation(VERTICAL);
        pad.setGravity(Gravity.CENTER);
        LayoutParams padLp = new LayoutParams(-1, -2);
        padLp.topMargin = dp(2);
        addView(pad, padLp);
        addPadRow(context, pad, null, new String[]{"▲", "Move up"}, null);
        addPadRow(context, pad, new String[]{"◀", "Move left"},
                new String[]{"Ⅱ", "Pause or resume"},
                new String[]{"▶", "Move right"});
        addPadRow(context, pad, null, new String[]{"▼", "Move down"}, null);
    }

    private void addPadRow(Context context, LinearLayout host, String[] left, String[] center, String[] right) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        LayoutParams rowLp = new LayoutParams(-2, dp(56));
        rowLp.bottomMargin = dp(4);
        host.addView(row, rowLp);
        addPadCell(context, row, left);
        addPadCell(context, row, center);
        addPadCell(context, row, right);
    }

    private void addPadCell(Context context, LinearLayout row, String[] spec) {
        View cell;
        if (spec == null) {
            cell = new View(context);
            cell.setLayoutParams(new LayoutParams(dp(70), dp(56)));
        } else {
            boolean centerKey = "Pause or resume".equals(spec[1]);
            TextView key = action(context, spec[0], centerKey ? 0xFFE5EBF0 : 0xFFFFFFFF, NAVY);
            key.setTextSize(centerKey ? 17 : 22);
            key.setBackground(gradientPanel(centerKey ? 0xFFDDE8EF : 0xFFFFFFFF,centerKey ? 0xFFC9D9E3 : 0xFFF3F7FA,15,0xFFD0DDE7));
            key.setElevation(dp(2));
            key.setContentDescription(spec[1]);
            if ("Move up".equals(spec[1])) key.setOnClickListener(v -> changeDirection(Direction.UP));
            else if ("Move down".equals(spec[1])) key.setOnClickListener(v -> changeDirection(Direction.DOWN));
            else if ("Move left".equals(spec[1])) key.setOnClickListener(v -> changeDirection(Direction.LEFT));
            else if ("Move right".equals(spec[1])) key.setOnClickListener(v -> changeDirection(Direction.RIGHT));
            else if (centerKey) key.setOnClickListener(v -> togglePause());
            key.setLayoutParams(new LayoutParams(dp(64), dp(56)));
            cell = key;
        }
        LinearLayout.LayoutParams lp = (LayoutParams) cell.getLayoutParams();
        lp.leftMargin = dp(3);
        lp.rightMargin = dp(3);
        row.addView(cell, lp);
    }

    private void changeDirection(Direction direction) {
        performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
        engine.turn(direction);
        boardView.invalidate();
    }

    private void startOrResume() {
        if (engine.isGameOver() || !started) {
            engine.reset();
            runStartBestScore = bestScore;
            runStartedAt = System.currentTimeMillis();
            runSaved = false;
            currentRunNewRecord = false;
            adShownThisRun = false;
        }
        started = true;
        running = true;
        stateText.setText("LEVEL " + engine.level() + " / 20  ·  GOOD LUCK!");
        pauseButton.setText("PAUSE");
        handler.removeCallbacks(gameTick);
        boardView.invalidate();
        handler.postDelayed(gameTick, tickMillisForLevel());
    }

    private void togglePause() {
        if (!started || engine.isGameOver()) {
            startOrResume();
            return;
        }
        if (running) {
            running = false;
            handler.removeCallbacks(gameTick);
            stateText.setText("PAUSED  ·  LEVEL " + engine.level() + " / 20");
            pauseButton.setText("RESUME");
        } else {
            running = true;
            stateText.setText("PLAYING  ·  LEVEL " + engine.level() + " / 20");
            pauseButton.setText("PAUSE");
            handler.removeCallbacks(gameTick);
            handler.postDelayed(gameTick, tickMillisForLevel());
        }
        boardView.invalidate();
    }

    private void restart() {
        handler.removeCallbacks(gameTick);
        engine.reset();
        started = true;
        running = true;
        runStartBestScore = bestScore;
        runStartedAt = System.currentTimeMillis();
        runSaved = false;
        currentRunNewRecord = false;
        adShownThisRun = false;
        recordNotice.setVisibility(View.GONE);
        stateText.setText("NEW RUN  ·  LEVEL 01 / 20");
        pauseButton.setText("PAUSE");
        updateScores();
        updateLevelProgress();
        boardView.invalidate();
        handler.postDelayed(gameTick, tickMillisForLevel());
    }

    private int tickMillisForLevel() {
        return tickMillisForLevel(engine.level(), baseTickMillis);
    }

    static int tickMillisForLevel(int level, int baseTickMillis) {
        int levelReduction = Math.max(0, level - 1) * 5;
        return Math.max(76, baseTickMillis - levelReduction);
    }

    private void updateScores() {
        scoreText.setText(String.valueOf(engine.score()));
        if (engine.score() > bestScore) {
            bestScore = engine.score();
            currentRunNewRecord = true;
            preferences.edit().putInt("best_score", bestScore).apply();
            recordNotice.setText("✨ NEW PERSONAL RECORD  ·  " + bestScore + " POINTS");
            recordNotice.setVisibility(View.VISIBLE);
        }
        bestText.setText(String.valueOf(bestScore));
        levelText.setText(String.format(java.util.Locale.US, "LEVEL %02d / %02d", engine.level(), LEVELS));
    }

    private void updateLevelProgress() {
        levelProgress.setMax(engine.foodsNeededThisLevel());
        levelProgress.setProgress(engine.foodsThisLevel());
        levelText.setText(String.format(java.util.Locale.US, "LEVEL %02d / %02d", engine.level(), LEVELS));
    }

    private void saveRunRecord() {
        if (runSaved) return;
        runSaved = true;
        long elapsed = runStartedAt > 0 ? Math.max(0, (System.currentTimeMillis() - runStartedAt) / 1000) : 0;
        boolean newRecord = currentRunNewRecord && engine.score() > runStartBestScore;
        try {
            JSONArray old = new JSONArray(preferences.getString(HISTORY_KEY, "[]"));
            ArrayList<JSONObject> rows = new ArrayList<>();
            for (int i = 0; i < old.length(); i++) {
                JSONObject row = old.optJSONObject(i);
                if (row != null) rows.add(row);
            }
            JSONObject item = new JSONObject();
            item.put("score", engine.score());
            item.put("level", engine.level());
            item.put("complete", engine.isVictory());
            item.put("new_record", newRecord);
            item.put("elapsed_seconds", elapsed);
            item.put("played_at", System.currentTimeMillis());
            rows.add(item);
            Collections.sort(rows, (a, b) -> {
                int scoreOrder = Integer.compare(b.optInt("score"), a.optInt("score"));
                return scoreOrder != 0 ? scoreOrder :
                        Integer.compare(b.optInt("level"), a.optInt("level"));
            });
            JSONArray saved = new JSONArray();
            for (int i = 0; i < Math.min(MAX_RECORDS, rows.size()); i++) saved.put(rows.get(i));
            preferences.edit().putString(HISTORY_KEY, saved.toString()).apply();
        } catch (Exception ignored) {
            // The active game remains playable even if optional history storage fails.
        }

        if (engine.isVictory()) {
            recordNotice.setText("🏆 PERFECT RUN  ·  ALL 20 LEVELS CLEARED  ·  " + engine.score() + " POINTS");
            recordNotice.setVisibility(View.VISIBLE);
        } else if (newRecord) {
            recordNotice.setText("✨ NEW PERSONAL RECORD SAVED  ·  " + engine.score() + " POINTS");
            recordNotice.setVisibility(View.VISIBLE);
        } else {
            recordNotice.setText("RUN SAVED  ·  LEVEL " + engine.level() + "  ·  " + engine.score() + " POINTS");
            recordNotice.setVisibility(View.VISIBLE);
        }
        renderRecords();
    }

    private void renderRecords() {
        try {
            JSONArray saved = new JSONArray(preferences.getString(HISTORY_KEY, "[]"));
            StringBuilder text = new StringBuilder();
            text.append("BEST RUNS  ·  DEVICE RECORDS\n");
            int count = Math.min(5, saved.length());
            if (count == 0) {
                text.append("No runs recorded yet. Start your first challenge!");
            }
            for (int i = 0; i < count; i++) {
                JSONObject row = saved.optJSONObject(i);
                if (row == null) continue;
                String marker = i == 0 ? "🏆" : (row.optBoolean("new_record") ? "✨" : "•");
                String finish = row.optBoolean("complete") ? " · 20/20 COMPLETE" : " · LEVEL " + row.optInt("level") + "/20";
                text.append("\n").append(marker).append("  ").append(i + 1).append(".  ")
                        .append(row.optInt("score")).append(" pts").append(finish)
                        .append(" · ").append(formatDuration(row.optLong("elapsed_seconds")));
            }
            recordsList.setText(text.toString());
        } catch (Exception error) {
            recordsList.setText("Game records could not be read on this device.");
        }
    }

    private String formatDuration(long seconds) {
        long mins = seconds / 60;
        long secs = seconds % 60;
        return mins > 0 ? mins + "m " + secs + "s" : secs + "s";
    }

    @Override protected void onDetachedFromWindow() {
        running = false;
        handler.removeCallbacks(gameTick);
        super.onDetachedFromWindow();
    }

    private final class BoardView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float downX;
        private float downY;
        private DirectionListener listener;
        private float cellSize;
        private float boardLeft;
        private float boardTop;
        private final RectF boardRect = new RectF();
        private final RectF segmentRect = new RectF();

        BoardView(Context context) { super(context); setLayerType(View.LAYER_TYPE_SOFTWARE, null); }
        void setOnDirection(DirectionListener value) { listener = value; }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float size = Math.min(getWidth(), getHeight()) - dp(4);
            cellSize = size / 18f;
            boardLeft = (getWidth() - size) / 2f;
            boardTop = (getHeight() - size) / 2f;
            boardRect.set(boardLeft, boardTop, boardLeft + size, boardTop + size);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(boardRect.left,boardRect.top,boardRect.right,boardRect.bottom,
                    new int[]{0xFF081B2B,0xFF143F4D,0xFF0B2639},null,Shader.TileMode.CLAMP));
            canvas.drawRoundRect(boardRect, dp(20), dp(20), paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1));
            paint.setColor(0xFFB98D4E);
            canvas.drawRoundRect(boardRect, dp(20), dp(20), paint);
            paint.setStyle(Paint.Style.FILL);
            canvas.save();
            canvas.clipRect(boardRect);
            paint.setColor(0xFF254657);
            paint.setStrokeWidth(dp(0.7f));
            paint.setStyle(Paint.Style.STROKE);
            for (int i = 1; i < 18; i++) {
                float x = boardLeft + i * cellSize;
                float y = boardTop + i * cellSize;
                canvas.drawLine(x, boardTop, x, boardTop + size, paint);
                canvas.drawLine(boardLeft, y, boardLeft + size, y, paint);
            }
            paint.setStyle(Paint.Style.FILL);

            for (Cell obstacle : engine.obstacles()) {
                float inset = cellSize * .13f;
                float left = boardLeft + obstacle.x * cellSize + inset;
                float top = boardTop + obstacle.y * cellSize + inset;
                segmentRect.set(left, top, left + cellSize - inset * 2, top + cellSize - inset * 2);
                paint.setColor(0xFF31546A);
                canvas.drawRoundRect(segmentRect, cellSize * .18f, cellSize * .18f, paint);
                paint.setColor(0xFFD8B16C);
                paint.setStrokeWidth(dp(1));
                paint.setStyle(Paint.Style.STROKE);
                canvas.drawRoundRect(segmentRect, cellSize * .18f, cellSize * .18f, paint);
                paint.setStyle(Paint.Style.FILL);
            }

            Cell food = engine.food();
            if (food != null) {
                float cx = boardLeft + (food.x + .5f) * cellSize;
                float cy = boardTop + (food.y + .5f) * cellSize;
                paint.setColor(0x44FF7468);
                canvas.drawCircle(cx,cy,cellSize*.68f,paint);
                paint.setColor(0xFFFF6E62);
                canvas.drawCircle(cx, cy, cellSize * .34f, paint);
                paint.setColor(Color.WHITE);
                canvas.drawCircle(cx-cellSize*.10f,cy-cellSize*.10f,cellSize*.07f,paint);
                paint.setColor(0xFF8EDB8E);
                canvas.drawOval(cx, cy - cellSize * .48f, cx + cellSize * .18f,
                        cy - cellSize * .20f, paint);
            }

            List<Cell> snake = engine.snake();
            for (int i = snake.size() - 1; i >= 0; i--) {
                Cell part = snake.get(i);
                float inset = i == 0 ? cellSize * .06f : cellSize * .12f;
                float left = boardLeft + part.x * cellSize + inset;
                float top = boardTop + part.y * cellSize + inset;
                segmentRect.set(left, top, left + cellSize - inset * 2, top + cellSize - inset * 2);
                if(i==0){
                    paint.setColor(0x55FFD27A);
                    canvas.drawCircle(segmentRect.centerX(),segmentRect.centerY(),cellSize*.66f,paint);
                }
                paint.setColor(i == 0 ? GOLD : i < 3 ? 0xFF56E69B : GREEN);
                canvas.drawRoundRect(segmentRect, cellSize * .24f, cellSize * .24f, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp(.8f));
                paint.setColor(i==0?0xFFFFF0C8:0xFF9CF0C3);
                canvas.drawRoundRect(segmentRect,cellSize*.24f,cellSize*.24f,paint);
                paint.setStyle(Paint.Style.FILL);
                if (i == 0) {
                    paint.setColor(0xFF18333D);
                    float eye = cellSize * .058f;
                    float ex1=segmentRect.centerX(),ey1=segmentRect.centerY(),ex2=ex1,ey2=ey1;
                    switch(engine.direction()){
                        case RIGHT: ex1+=cellSize*.17f;ex2=ex1;ey1-=cellSize*.14f;ey2+=cellSize*.14f;break;
                        case LEFT: ex1-=cellSize*.17f;ex2=ex1;ey1-=cellSize*.14f;ey2+=cellSize*.14f;break;
                        case UP: ey1-=cellSize*.17f;ey2=ey1;ex1-=cellSize*.14f;ex2+=cellSize*.14f;break;
                        case DOWN: ey1+=cellSize*.17f;ey2=ey1;ex1-=cellSize*.14f;ex2+=cellSize*.14f;break;
                    }
                    canvas.drawCircle(ex1,ey1,eye,paint);
                    canvas.drawCircle(ex2,ey2,eye,paint);
                }
            }
            if (!running) drawOverlay(canvas, !started ? "READY" :
                    engine.isVictory() ? "CHAMPION" :
                    engine.isGameOver() ? "GAME OVER" : "PAUSED",
                    !started ? "Tap START to enter level 01" :
                    engine.isVictory() ? "All twenty levels cleared!" :
                    engine.isGameOver() ? "Tap PLAY AGAIN for a new run" : "Tap RESUME when ready");
            canvas.restore();
        }

        private void drawOverlay(Canvas canvas, String title, String subtitle) {
            paint.setColor(0xD8071A29);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawRoundRect(boardRect, dp(20), dp(20), paint);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            paint.setTextSize(dp(24));
            paint.setColor(Color.WHITE);
            float centerX = boardRect.centerX();
            float centerY = boardRect.centerY();
            canvas.drawText(title, centerX, centerY, paint);
            paint.setTypeface(Typeface.DEFAULT);
            paint.setTextSize(dp(11));
            paint.setColor(0xFFE5EDF5);
            canvas.drawText(subtitle, centerX, centerY + dp(24), paint);
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                downX = event.getX();
                downY = event.getY();
                return true;
            }
            if (event.getAction() == MotionEvent.ACTION_UP) {
                float dx = event.getX() - downX;
                float dy = event.getY() - downY;
                if (Math.max(Math.abs(dx), Math.abs(dy)) > dp(22) && listener != null) {
                    if (Math.abs(dx) > Math.abs(dy))
                        listener.onDirection(dx > 0 ? Direction.RIGHT : Direction.LEFT);
                    else
                        listener.onDirection(dy > 0 ? Direction.DOWN : Direction.UP);
                }
                return true;
            }
            return true;
        }
    }

    private TextView action(Context context, String text, int background, int foreground) {
        TextView view = label(context, text, 11, foreground);
        view.setGravity(Gravity.CENTER);
        view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        view.setPadding(dp(5), dp(5), dp(5), dp(5));
        view.setBackground(panel(background, 15, 0xFFD0DDE7));
        view.setFocusable(true);
        view.setClickable(true);
        return view;
    }

    private TextView label(Context context, String text, float size, int colour) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextColor(colour);
        view.setTextSize(size);
        return view;
    }

    private GradientDrawable gradientPanel(int start,int end,int radius,int stroke) {
        GradientDrawable drawable=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{start,end});
        drawable.setCornerRadius(dp(radius));
        if(stroke!=0)drawable.setStroke(dp(1),stroke);
        return drawable;
    }

    private android.graphics.drawable.GradientDrawable panel(int colour, int radius, int stroke) {
        android.graphics.drawable.GradientDrawable drawable = new android.graphics.drawable.GradientDrawable();
        drawable.setColor(colour);
        drawable.setCornerRadius(dp(radius));
        if (stroke != 0) drawable.setStroke(dp(1), stroke);
        return drawable;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
