package com.primetrade.official;

import android.animation.ValueAnimator;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.RectF;
import android.graphics.RadialGradient;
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
    private int padButtonHeightDp;
    private int padButtonWidthDp;
    private final PrimeGameViewport.Tracker viewportTracker;
    private final ArrayList<LinearLayout> padRows = new ArrayList<>();
    private final ArrayList<View> padCells = new ArrayList<>();
    private final ArrayList<Boolean> narrowPadCells = new ArrayList<>();
    private boolean started;
    private boolean running;
    private boolean runSaved;
    private boolean adShownThisRun;
    private int baseTickMillis = 175;
    private int bestScore;
    private int arcadeSkin;
    private int runStartBestScore;
    private long runStartedAt;
    private boolean currentRunNewRecord;

    private boolean hapticEnabled(){return getContext().getSharedPreferences("pt_global_preferences",Context.MODE_PRIVATE).getBoolean("haptics_enabled",true);}
    private void gameHaptic(int effect){if(hapticEnabled())performHapticFeedback(effect);}

    private final Runnable gameTick = new Runnable() {
        @Override public void run() {
            if (!running) return;
            int previousScore=engine.score();
            boolean ended = engine.step();
            if(engine.score()>previousScore)gameHaptic(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
            updateScores();
            updateLevelProgress();
            boardView.invalidate();
            if (ended || engine.isGameOver()) {
                running = false;
                gameHaptic(android.view.HapticFeedbackConstants.CONTEXT_CLICK);
                saveRunRecord();
                stateText.setText(engine.isVictory()
                        ? "🏆 20 LEVELS COMPLETE  ·  CHAMPION!"
                        : "GAME OVER  ·  SCORE " + engine.score());
                pauseButton.setText("PLAY AGAIN");
                boardView.invalidate();
                return;
            }
            if (engine.consumeLevelAdvanced()) {
                gameHaptic(android.view.HapticFeedbackConstants.LONG_PRESS);
                stateText.setText("LEVEL " + engine.level() + " UNLOCKED  ·  GET READY");
                recordNotice.setText("LEVEL UP! Difficulty increased. Keep your total score going.");
                recordNotice.setVisibility(View.VISIBLE);

                // One optional interstitial per run, only at the natural break after level 10.
                // Never interrupt a live movement tick; if no ad is ready, continue immediately.
                if (engine.level() == 11 && !adShownThisRun && getContext() instanceof Activity) {
                    adShownThisRun = true;
                    running = false;
                    handler.removeCallbacks(this);
                    boolean shown = PrimeTradeAds.showGameInterstitial((Activity) getContext(), () -> {
                        if (!started || engine.isGameOver() || !isAttachedToWindow() ||
                                !PrimeTradeAds.isGameSectionActive()) return;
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
        // Game-only ad consent and SDK preparation are triggered when MainActivity opens Game Zone.
        // A detached Game Zone can never keep an interstitial eligible to display.
        preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        bestScore = preferences.getInt("best_score", 0);
        arcadeSkin = normalizeArcadeSkin(preferences.getInt("arcade_skin", 0));
        int screenWidthDp = getResources().getConfiguration().screenWidthDp;
        int screenHeightDp = getResources().getConfiguration().screenHeightDp;
        if (screenWidthDp <= 0) screenWidthDp = Math.round(getResources().getDisplayMetrics().widthPixels / getResources().getDisplayMetrics().density);
        if (screenHeightDp <= 0) screenHeightDp = Math.round(getResources().getDisplayMetrics().heightPixels / getResources().getDisplayMetrics().density);
        padButtonHeightDp = calculatePadButtonHeightDp(screenWidthDp, screenHeightDp);
        padButtonWidthDp = calculatePadButtonWidthDp(screenWidthDp);
        setOrientation(VERTICAL);
        setPadding(dp(10), dp(6), dp(10), dp(6));
        setBackground(PrimeGameUi.gradient(context, 0xFF061624, 0xFF102F43, 0x3356DDB7, 18));

        TextView intro = label(context,
                "PRIME SNAKE  /  ARCADE EDITION  ·  20 LEVELS",
                11, Color.WHITE);
        intro.setLineSpacing(dp(2), 1f);
        intro.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        intro.setPadding(dp(10), dp(7), dp(10), dp(7));
        intro.setBackground(gradientPanel(0xFF0B1F34,0xFF245762,19,0xFFD6AA61));
        intro.setElevation(dp(3));
        // The workspace title already identifies the game; hide this duplicate banner to
        // preserve vertical room for both the LCD and direction controls on compact phones.
        intro.setVisibility(View.GONE);
        addView(intro, new LayoutParams(-1, -2));

        LinearLayout stats = new LinearLayout(context);
        stats.setOrientation(HORIZONTAL);
        stats.setGravity(Gravity.CENTER_VERTICAL);
        stats.setPadding(dp(9), dp(6), dp(9), dp(6));
        stats.setBackground(gradientPanel(0xFF1A3B52,0xFF0A1E32,18,0xFF4D9DAD));
        stats.setElevation(dp(4));
        LayoutParams statsLp = new LayoutParams(-1, -2);
        statsLp.topMargin = dp(6);
        addView(stats, statsLp);

        LinearLayout levelBlock = new LinearLayout(context);
        levelBlock.setOrientation(VERTICAL);
        levelText = label(context, "LEVEL 01 / 20", 9, 0xFFB7D8E4);
        levelText.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        TextView levelValue = label(context, "STAGE", 8, 0xFF7FE9D0);
        levelBlock.addView(levelText);
        levelBlock.addView(levelValue);
        stats.addView(levelBlock, new LayoutParams(0, -2, 1));

        LinearLayout scoreBlock = new LinearLayout(context);
        scoreBlock.setOrientation(VERTICAL);
        scoreBlock.setGravity(Gravity.CENTER);
        TextView scoreCaption = label(context, "TOTAL SCORE", 8, 0xFFB6D3E0);
        scoreCaption.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        scoreBlock.addView(scoreCaption);
        scoreText = label(context, "0", 20, Color.WHITE);
        scoreText.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        scoreBlock.addView(scoreText);
        stats.addView(scoreBlock, new LayoutParams(0, -2, 1));

        LinearLayout bestBlock = new LinearLayout(context);
        bestBlock.setOrientation(VERTICAL);
        bestBlock.setGravity(Gravity.END);
        TextView bestCaption = label(context, "PERSONAL BEST", 8, 0xFFB6D3E0);
        bestCaption.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        bestBlock.addView(bestCaption);
        bestText = label(context, String.valueOf(bestScore), 16, PrimeGameUi.GOLD);
        bestText.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        bestBlock.addView(bestText);
        stats.addView(bestBlock, new LayoutParams(0, -2, 1));

        Spinner speed = new Spinner(context);
        String[] speedOptions = {"Easy", "Normal", "Fast"};
        speed.setAdapter(new ArrayAdapter<>(context, android.R.layout.simple_spinner_dropdown_item, speedOptions));
        int savedSpeed=Math.max(0,Math.min(2,preferences.getInt("starting_speed",1)));
        speed.setSelection(savedSpeed);
        speed.setContentDescription("Prime Snake starting speed");
        speed.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                preferences.edit().putInt("starting_speed",position).apply();
                baseTickMillis = position == 0 ? 225 : position == 2 ? 132 : 175;
                if (running) {
                    handler.removeCallbacks(gameTick);
                    handler.postDelayed(gameTick, tickMillisForLevel());
                }
            }
            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });
        LayoutParams speedLp = new LayoutParams(dp(80), dp(36));
        speedLp.leftMargin = dp(4);
        stats.addView(speed, speedLp);

        LinearLayout skinRow=new LinearLayout(context);
        skinRow.setOrientation(HORIZONTAL);
        skinRow.setGravity(Gravity.CENTER_VERTICAL);
        skinRow.setPadding(dp(9),dp(3),dp(9),dp(3));
        skinRow.setBackground(gradientPanel(0xFF18374E,0xFF0C2135,14,0xFF39788A));
        LayoutParams skinRowLp=new LayoutParams(-1,dp(40));
        skinRowLp.topMargin=dp(6);
        addView(skinRow,skinRowLp);
        TextView skinLabel=label(context,"ARCADE SKIN",9,0xFFB9D9E6);
        skinLabel.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        skinRow.addView(skinLabel,new LayoutParams(0,-2,1));
        Spinner skinSpinner=new Spinner(context);
        skinSpinner.setAdapter(new ArrayAdapter<>(context,android.R.layout.simple_spinner_dropdown_item,
                new String[]{"Emerald Luxe","Solar Gold","Cyber Neon","Arctic Pulse","Violet Nebula"}));
        skinSpinner.setSelection(arcadeSkin);
        skinSpinner.setContentDescription("Choose Prime Snake arcade colour theme");
        skinSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(AdapterView<?> parent,View view,int position,long id){
                arcadeSkin=normalizeArcadeSkin(position);
                preferences.edit().putInt("arcade_skin",arcadeSkin).apply();
                // Spinner callbacks may be delivered during the first layout pass.
                // Guard the view until the board has completed construction.
                if (boardView != null) boardView.invalidate();
            }
            @Override public void onNothingSelected(AdapterView<?> parent){}
        });
        skinRow.addView(skinSpinner,new LayoutParams(dp(145),dp(34)));

        levelProgress = new ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal);
        levelProgress.setMax(FOOD_PER_LEVEL);
        levelProgress.setProgress(0);
        levelProgress.setProgressTintList(android.content.res.ColorStateList.valueOf(0xFF1AA67A));
        levelProgress.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFFDCE6E6));
        LayoutParams progressLp = new LayoutParams(-1, dp(6));
        progressLp.topMargin = dp(6);
        addView(levelProgress, progressLp);

        boardView = new BoardView(context);
        boardView.setContentDescription("Prime Snake 20-level game board. Swipe up, down, left or right to steer.");
        boardView.setOnDirection(this::changeDirection);
        LayoutParams boardLp = new LayoutParams(-1, dp(calculateBoardSizeDp(screenWidthDp, screenHeightDp)));
        boardLp.topMargin = dp(7);
        addView(boardView, boardLp);

        stateText = label(context, "READY  ·  TAP START TO ENTER LEVEL 01", 10, 0xFFE2F8F4);
        stateText.setGravity(Gravity.CENTER);
        stateText.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        stateText.setPadding(dp(7),dp(3),dp(7),dp(3));
        stateText.setBackground(gradientPanel(0xFF153A4F,0xFF0A2739,13,0xFF46BFA9));
        LayoutParams stateLp = new LayoutParams(-1, dp(29));
        stateLp.topMargin = dp(4);
        addView(stateText, stateLp);

        recordNotice = label(context, "NEW RECORDS WILL APPEAR HERE", 10, 0xFF805A20);
        recordNotice.setGravity(Gravity.CENTER);
        recordNotice.setPadding(dp(8), dp(6), dp(8), dp(6));
        recordNotice.setBackground(gradientPanel(0xFF473A28,0xFF2A2730,14,0xFFE4B96C));
        LayoutParams noticeLp = new LayoutParams(-1, -2);
        noticeLp.topMargin = dp(3);
        addView(recordNotice, noticeLp);
        recordNotice.setVisibility(View.GONE);

        TextView controllerTitle = label(context, "DIRECTION CONTROLS  ·  LARGE TAP ZONES", 9, 0xFF9FC9D8);
        controllerTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        controllerTitle.setGravity(Gravity.CENTER);
        LayoutParams controllerTitleLp = new LayoutParams(-1, dp(19));
        controllerTitleLp.topMargin = dp(3);
        addView(controllerTitle, controllerTitleLp);
        addDirectionPad(context);

        LinearLayout actions = new LinearLayout(context);
        actions.setOrientation(HORIZONTAL);
        LayoutParams actionsLp = new LayoutParams(-1, dp(42));
        actionsLp.topMargin = dp(6);
        addView(actions, actionsLp);

        TextView startButton = action(context, "START / NEXT", 0xFF123A5A, Color.WHITE);
        startButton.setBackground(gradientPanel(0xFF1DAB91,0xFF0B564F,15,0xFFB0FFE9));
        startButton.setContentDescription("Start or continue Prime Snake");
        startButton.setOnClickListener(v -> startOrResume());
        actions.addView(startButton, new LayoutParams(0, -1, 1));

        pauseButton = action(context, "PAUSE", 0xFFE8EEF3, NAVY);
        pauseButton.setBackground(gradientPanel(0xFF31536B,0xFF183249,15,0xFF74BBD0));
        pauseButton.setTextColor(Color.WHITE);
        pauseButton.setContentDescription("Pause or resume Prime Snake");
        pauseButton.setOnClickListener(v -> togglePause());
        LayoutParams pauseLp = new LayoutParams(0, -1, 1);
        pauseLp.leftMargin = dp(7);
        actions.addView(pauseButton, pauseLp);

        TextView restartButton = action(context, "NEW RUN", 0xFFFFF3DE, 0xFF815A21);
        restartButton.setBackground(gradientPanel(0xFF7B3F42,0xFF442A38,15,0xFFFF9D8F));
        restartButton.setTextColor(Color.WHITE);
        restartButton.setContentDescription("Start a fresh Prime Snake run from level one");
        restartButton.setOnClickListener(v -> restart());
        LayoutParams restartLp = new LayoutParams(0, -1, 1);
        restartLp.leftMargin = dp(7);
        actions.addView(restartButton, restartLp);

        TextView recordTitle = label(context, "🏆  ARCADE RECORDS  ·  TAP TO VIEW TOP 5", 10, 0xFFFFD989);
        recordTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        LayoutParams recordTitleLp = new LayoutParams(-1, dp(23));
        recordTitleLp.topMargin = dp(8);
        addView(recordTitle, recordTitleLp);

        recordsList = label(context, "No runs recorded yet. Your best runs will be kept on this phone.", 10, 0xFF5F7080);
        recordsList.setPadding(dp(12), dp(9), dp(12), dp(9));
        recordsList.setTextColor(0xFFD4E8EF);
        recordsList.setBackground(gradientPanel(0xFF18374E,0xFF0A2032,16,0xFF3E8191));
        recordsList.setVisibility(View.GONE);
        addView(recordsList, new LayoutParams(-1, -2));
        recordTitle.setContentDescription("Show or hide your Prime Snake top five arcade records");
        recordTitle.setOnClickListener(v -> recordsList.setVisibility(
                recordsList.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE));

        updateScores();
        updateLevelProgress();
        renderRecords();
        viewportTracker = new PrimeGameViewport.Tracker(this, this::applyResponsiveLayout);
    }

    private void applyResponsiveLayout() {
        int widthDp = PrimeGameViewport.widthDp(this);
        int heightDp = PrimeGameViewport.heightDp(this);
        padButtonHeightDp = calculatePadButtonHeightDp(widthDp, heightDp);
        padButtonWidthDp = calculatePadButtonWidthDp(widthDp);

        LayoutParams boardLp = (LayoutParams) boardView.getLayoutParams();
        boardLp.height = dp(calculateBoardSizeDp(widthDp, heightDp));
        boardView.setLayoutParams(boardLp);

        for (LinearLayout row : padRows) {
            LayoutParams rowLp = (LayoutParams) row.getLayoutParams();
            rowLp.height = dp(padButtonHeightDp);
            row.setLayoutParams(rowLp);
        }
        for (int i = 0; i < padCells.size(); i++) {
            View cell = padCells.get(i);
            boolean narrow = narrowPadCells.get(i);
            int cellWidth = padButtonWidthDp - (narrow ? 8 : 0);
            cell.setLayoutParams(new LayoutParams(dp(cellWidth), dp(padButtonHeightDp)));
            if (cell instanceof TextView) {
                TextView key = (TextView) cell;
                key.setMinimumWidth(dp(cellWidth));
                key.setMinimumHeight(dp(padButtonHeightDp));
                key.setTextSize(narrow ? 16 : Math.min(29, padButtonWidthDp * .42f));
            }
        }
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
        LayoutParams rowLp = new LayoutParams(-2, dp(padButtonHeightDp));
        rowLp.bottomMargin = dp(2);
        host.addView(row, rowLp);
        padRows.add(row);
        addPadCell(context, row, left);
        addPadCell(context, row, center);
        addPadCell(context, row, right);
    }

    private void addPadCell(Context context, LinearLayout row, String[] spec) {
        View cell;
        boolean narrowCell = false;
        if (spec == null) {
            cell = new View(context);
            cell.setLayoutParams(new LayoutParams(dp(padButtonWidthDp), dp(padButtonHeightDp)));
        } else {
            boolean centerKey = "Pause or resume".equals(spec[1]);
            narrowCell = centerKey;
            TextView key = action(context, spec[0], centerKey ? 0xFFE5EBF0 : 0xFFFFFFFF, NAVY);
            key.setTextSize(centerKey ? 17 : 29);
            key.setTextColor(centerKey ? 0xFFD5F8FF : 0xFFFFFFFF);
            key.setPadding(dp(4), dp(4), dp(4), dp(4));
            key.setBackground(gradientPanel(centerKey ? 0xFF244D68 : 0xFF1B6070,
                    centerKey ? 0xFF102C44 : 0xFF103B50,18,
                    centerKey ? 0xFF72A9C2 : 0xFF64E6CE));
            key.setElevation(dp(4));
            key.setMinimumWidth(centerKey ? dp(padButtonWidthDp - 8) : dp(padButtonWidthDp));
            key.setMinimumHeight(dp(padButtonHeightDp));
            key.setFocusable(true);
            key.setClickable(true);
            key.setContentDescription(spec[1]);
            if ("Move up".equals(spec[1])) key.setOnClickListener(v -> changeDirection(Direction.UP));
            else if ("Move down".equals(spec[1])) key.setOnClickListener(v -> changeDirection(Direction.DOWN));
            else if ("Move left".equals(spec[1])) key.setOnClickListener(v -> changeDirection(Direction.LEFT));
            else if ("Move right".equals(spec[1])) key.setOnClickListener(v -> changeDirection(Direction.RIGHT));
            else if (centerKey) key.setOnClickListener(v -> togglePause());
            key.setLayoutParams(new LayoutParams(centerKey ? dp(padButtonWidthDp - 8) : dp(padButtonWidthDp), dp(padButtonHeightDp)));
            cell = key;
        }
        padCells.add(cell);
        narrowPadCells.add(narrowCell);
        LinearLayout.LayoutParams lp = (LayoutParams) cell.getLayoutParams();
        lp.leftMargin = dp(3);
        lp.rightMargin = dp(3);
        row.addView(cell, lp);
    }

    private void changeDirection(Direction direction) {
        gameHaptic(android.view.HapticFeedbackConstants.CLOCK_TICK);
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

    static int normalizeArcadeSkin(int value) { return value>=0&&value<=4?value:0; }

    /** Keeps the playfield square while reserving room for system insets and game controls. */
    static int calculateBoardSizeDp(int widthDp, int heightDp) {
        // heightDp is the actual ScrollView viewport when available, not nominal device resolution.
        // Keep a square playfield while reserving room for the level HUD, status and touch controls.
        return PrimeGameViewport.adaptiveSquareDp(widthDp, heightDp, 190, 420, 450);
    }

    /** Smaller D-pad keys preserve comfortable touch targets without pushing the board away. */
    static int calculatePadButtonHeightDp(int widthDp, int heightDp) {
        // Compact viewports keep the three-row D-pad inside the visible workspace
        // while retaining a 44dp touch target for each direction.
        if (heightDp < 690 || widthDp < 340) return 44;
        if (heightDp < 780 || widthDp < 375) return 52;
        return 56;
    }

    static int calculatePadButtonWidthDp(int widthDp) {
        if (widthDp < 350) return 58;
        if (widthDp < 390) return 66;
        return 72;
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
        String achievement=engine.isVictory()?"All 20 levels completed":newRecord?"New personal record":"Snake run saved";
        PrimeGameActivityLog.record(getContext(),"PRIME SNAKE",achievement,"Level "+engine.level()+" · "+engine.score()+" points"+(newRecord?" · Personal best":""));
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
        private final RectF highlightRect = new RectF();
        private ValueAnimator ambientAnimator;
        private final RectF foodRect = new RectF();

        BoardView(Context context) { super(context); setLayerType(View.LAYER_TYPE_NONE, null); }
        private int tone(int base,int tint,float amount){
            int alpha=Color.alpha(base);
            int red=Math.round(Color.red(base)*(1f-amount)+Color.red(tint)*amount);
            int green=Math.round(Color.green(base)*(1f-amount)+Color.green(tint)*amount);
            int blue=Math.round(Color.blue(base)*(1f-amount)+Color.blue(tint)*amount);
            return Color.argb(alpha,red,green,blue);
        }
        private int skinColor(int emerald,int solar,int cyber){
            if(arcadeSkin==1)return solar;
            if(arcadeSkin==2)return cyber;
            if(arcadeSkin==3)return tone(emerald,0xFF67D7F4,.62f);
            if(arcadeSkin==4)return tone(emerald,0xFF9C7BFA,.62f);
            return emerald;
        }
        private int[] skinColors(int e1,int e2,int e3,int s1,int s2,int s3,int c1,int c2,int c3){
            if(arcadeSkin==1)return new int[]{s1,s2,s3};
            if(arcadeSkin==2)return new int[]{c1,c2,c3};
            if(arcadeSkin==3)return new int[]{tone(e1,0xFF67D7F4,.62f),tone(e2,0xFF67D7F4,.62f),tone(e3,0xFF67D7F4,.62f)};
            if(arcadeSkin==4)return new int[]{tone(e1,0xFF9C7BFA,.62f),tone(e2,0xFF9C7BFA,.62f),tone(e3,0xFF9C7BFA,.62f)};
            return new int[]{e1,e2,e3};
        }
        private void drawAmbientField(Canvas canvas,float size){
            float phase = PrimeArcadeCanvas.phase();
            int accent=skinColor(0xFF55D8A5,0xFFFFBD63,0xFF54DDF4);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new RadialGradient(boardLeft+size*.20f,boardTop+size*.18f,size*.48f,
                    new int[]{skinColor(0x3033D99A,0x30FFB95C,0x3052DDF7),0x00102030},null,Shader.TileMode.CLAMP));
            canvas.drawCircle(boardLeft+size*.20f,boardTop+size*.18f,size*.48f,paint);
            paint.setShader(new RadialGradient(boardLeft+size*.83f,boardTop+size*.82f,size*.46f,
                    new int[]{skinColor(0x222F9CCB,0x22D79238,0x224B8DFF),0x00102030},null,Shader.TileMode.CLAMP));
            canvas.drawCircle(boardLeft+size*.83f,boardTop+size*.82f,size*.46f,paint);
            paint.setShader(null);
            for(int i=0;i<34;i++){
                float x=boardLeft+(((i*37)%97)+1)/99f*size;
                float drift=(phase*(i%4+1)*15f)%size;
                float y=boardTop+((((i*61)%89)+1)/91f*size+drift)%size;
                float twinkle=.5f+.5f*(float)Math.sin(phase*6.28318f+i*1.4f);
                int alpha=16+Math.round(twinkle*(i%5==0?52:18));
                paint.setColor((alpha<<24)|(accent&0x00FFFFFF));
                canvas.drawCircle(x,y,dp(i%7==0?1.35f:.65f),paint);
            }
            // Soft animated scanline gives the arena a living, high-tech feel.
            float scanY=boardTop+(phase*size);
            paint.setShader(new LinearGradient(boardLeft,scanY-dp(7),boardLeft,scanY+dp(7),
                    new int[]{0x00000000,(0x1A000000)|(accent&0x00FFFFFF),0x00000000},
                    null,Shader.TileMode.CLAMP));
            canvas.drawRect(boardLeft,scanY-dp(7),boardLeft+size,scanY+dp(7),paint);
            paint.setShader(null);
        }
        void setOnDirection(DirectionListener value) { listener = value; }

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
            PrimeArcadeCanvas.backdrop(canvas, paint, getWidth(), getHeight(),
                    0xFF061624, 0xFF10364A,
                    skinColor(0xFF41D9AA, 0xFFFFC36B, 0xFF55DFF6),
                    skinColor(0xFF64EAC6, 0xFFFFE3A5, 0xFFB5F7FF),
                    PrimeArcadeCanvas.phase());
            float size = Math.max(0f, Math.min(getWidth(), getHeight()) - dp(8));
            if (size <= 0f) return;
            cellSize = size / 18f;
            boardLeft = (getWidth() - size) / 2f;
            boardTop = (getHeight() - size) / 2f;
            boardRect.set(boardLeft, boardTop, boardLeft + size, boardTop + size);

            // Deep arcade cabinet: a soft shadow, layered midnight-blue enamel and a fine gold rim.
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(null);
            paint.setColor(0x65000000);
            canvas.drawRoundRect(boardRect.left, boardRect.top + dp(4), boardRect.right,
                    boardRect.bottom + dp(4), dp(22), dp(22), paint);
            paint.setShader(new LinearGradient(boardRect.left, boardRect.top, boardRect.right,
                    boardRect.bottom, new int[]{0xFF061723, 0xFF10394A, 0xFF0A2638, 0xFF061B2A},
                    null, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(boardRect, dp(21), dp(21), paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1.4f));
            paint.setColor(skinColor(0xFFD0A65D,0xFFE0B35E,0xFF51DDF4));
            canvas.drawRoundRect(boardRect, dp(21), dp(21), paint);
            paint.setStrokeWidth(dp(.7f));
            paint.setColor(skinColor(0x667FE6C0,0x66FFE0A0,0x665CEBFF));
            canvas.drawRoundRect(boardRect.left + dp(3), boardRect.top + dp(3),
                    boardRect.right - dp(3), boardRect.bottom - dp(3), dp(18), dp(18), paint);
            PrimeArcadeCanvas.neonFrame(canvas, paint, boardRect, dp(21),
                    skinColor(0xFF53E2B0,0xFFFFC66D,0xFF54E6FF),
                    skinColor(0xFF8EEFCB,0xFFFFE3A5,0xFFB5F7FF), PrimeArcadeCanvas.phase());

            canvas.save();
            canvas.clipRect(boardRect.left + dp(2), boardRect.top + dp(2),
                    boardRect.right - dp(2), boardRect.bottom - dp(2));

            drawAmbientField(canvas,size);

            // Subtle alternating floor tiles keep the 18 x 18 board readable without visual noise.
            paint.setStyle(Paint.Style.FILL);
            for (int row = 0; row < 18; row++) {
                for (int col = 0; col < 18; col++) {
                    if (((row + col) & 1) == 0) {
                        float left = boardLeft + col * cellSize;
                        float top = boardTop + row * cellSize;
                        paint.setColor(0x0C8EDCC5);
                        canvas.drawRect(left, top, left + cellSize, top + cellSize, paint);
                    }
                }
            }

            // Precise grid and a quiet inset border.
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(.65f));
            paint.setColor(skinColor(0x302B8190,0x30C18A3B,0x3059D8F4));
            for (int i = 1; i < 18; i++) {
                float x = boardLeft + i * cellSize;
                float y = boardTop + i * cellSize;
                canvas.drawLine(x, boardTop, x, boardTop + size, paint);
                canvas.drawLine(boardLeft, y, boardLeft + size, y, paint);
            }
            paint.setStyle(Paint.Style.FILL);

            // Obstacles: raised teal metal blocks with a warm bevel and a darker lower edge.
            for (Cell obstacle : engine.obstacles()) {
                float inset = cellSize * .12f;
                float left = boardLeft + obstacle.x * cellSize + inset;
                float top = boardTop + obstacle.y * cellSize + inset;
                segmentRect.set(left, top, left + cellSize - inset * 2, top + cellSize - inset * 2);
                paint.setShader(null);
                paint.setColor(0x70000000);
                canvas.drawRoundRect(segmentRect.left, segmentRect.top + dp(1.5f),
                        segmentRect.right, segmentRect.bottom + dp(1.5f),
                        cellSize * .20f, cellSize * .20f, paint);
                paint.setShader(new LinearGradient(left, top, left, segmentRect.bottom,
                        skinColors(0xFF6A8790,0xFF315566,0xFF19394B,
                                0xFFFFD78A,0xFFB9823D,0xFF67421F,
                                0xFF79E8F7,0xFF277D9F,0xFF123B62), null, Shader.TileMode.CLAMP));
                canvas.drawRoundRect(segmentRect, cellSize * .20f, cellSize * .20f, paint);
                paint.setShader(null);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp(.9f));
                paint.setColor(skinColor(0xFFD7B36D,0xFFF2C66E,0xFF6DEBFF));
                canvas.drawRoundRect(segmentRect, cellSize * .20f, cellSize * .20f, paint);
                paint.setStrokeWidth(dp(.7f));
                paint.setColor(skinColor(0xFFB9D5D3,0xFFFFE6B8,0xFFB4F6FF));
                canvas.drawLine(segmentRect.left + cellSize * .12f, segmentRect.top + dp(1.5f),
                        segmentRect.right - cellSize * .12f, segmentRect.top + dp(1.5f), paint);
                paint.setStyle(Paint.Style.FILL);
            }

            // Food: a polished ruby fruit, stem, leaf and a layered glow.
            Cell food = engine.food();
            if (food != null) {
                float cx = boardLeft + (food.x + .5f) * cellSize;
                float cy = boardTop + (food.y + .5f) * cellSize;
                float foodPulse = .94f + .08f * (float) Math.sin(PrimeArcadeCanvas.phase() * 6.28318f);
                paint.setShader(new RadialGradient(cx,cy,cellSize*1.35f,
                        new int[]{skinColor(0x99FF725F,0x99FFB33F,0x9954E7FF),0x00102030},null,Shader.TileMode.CLAMP));
                canvas.drawCircle(cx,cy,cellSize*1.35f,paint);
                paint.setShader(null);
                paint.setColor(skinColor(0x33FF725F,0x33FFB33F,0x3354E7FF));
                canvas.drawCircle(cx, cy, cellSize * .82f * foodPulse, paint);
                paint.setColor(skinColor(0x48FF725F,0x48FFB33F,0x4854E7FF));
                canvas.drawCircle(cx, cy, cellSize * .60f * foodPulse, paint);
                foodRect.set(cx - cellSize * .34f, cy - cellSize * .29f,
                        cx + cellSize * .34f, cy + cellSize * .34f);
                paint.setShader(new LinearGradient(foodRect.left, foodRect.top, foodRect.right,
                        foodRect.bottom, skinColors(0xFFFFA18C,0xFFE94C54,0xFFA91F3A,
                                0xFFFFE09B,0xFFFFA72F,0xFFB75A1C,
                                0xFFB7FBFF,0xFF37C7F1,0xFF2466CE),
                        null, Shader.TileMode.CLAMP));
                canvas.drawOval(foodRect, paint);
                paint.setShader(null);
                paint.setColor(skinColor(0xFFFFD6C8,0xFFFFE9C6,0xFFE1FCFF));
                canvas.drawOval(cx - cellSize * .20f, cy - cellSize * .17f,
                        cx - cellSize * .06f, cy + cellSize * .06f, paint);
                paint.setColor(0xFF7B4A32);
                paint.setStrokeWidth(dp(1.6f));
                paint.setStrokeCap(Paint.Cap.ROUND);
                canvas.drawLine(cx + cellSize * .01f, cy - cellSize * .27f,
                        cx + cellSize * .07f, cy - cellSize * .47f, paint);
                paint.setColor(skinColor(0xFF80D99A,0xFF7DCB5B,0xFF58E7D6));
                canvas.drawOval(cx + cellSize * .03f, cy - cellSize * .48f,
                        cx + cellSize * .30f, cy - cellSize * .30f, paint);
            }

            // Smooth, layered body segments. The head receives the strongest gold highlight.
            List<Cell> snake = engine.snake();
            for (int i = snake.size() - 1; i >= 0; i--) {
                Cell part = snake.get(i);
                float inset = i == 0 ? cellSize * .055f : cellSize * .115f;
                float left = boardLeft + part.x * cellSize + inset;
                float top = boardTop + part.y * cellSize + inset;
                segmentRect.set(left, top, left + cellSize - inset * 2, top + cellSize - inset * 2);
                float radius = cellSize * (i == 0 ? .29f : .25f);

                paint.setShader(null);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0x65000000);
                canvas.drawRoundRect(segmentRect.left, segmentRect.top + dp(1.6f),
                        segmentRect.right, segmentRect.bottom + dp(1.6f), radius, radius, paint);

                if (i == 0) {
                    paint.setShader(new RadialGradient(segmentRect.centerX(),segmentRect.centerY(),cellSize*1.18f,
                            new int[]{skinColor(0x99FFD27A,0x99FFD36D,0x9958E7FF),0x00102030},null,Shader.TileMode.CLAMP));
                    canvas.drawCircle(segmentRect.centerX(),segmentRect.centerY(),cellSize*1.18f,paint);
                    paint.setShader(null);
                    paint.setColor(0x44FFD27A);
                    canvas.drawCircle(segmentRect.centerX(), segmentRect.centerY(), cellSize * .67f, paint);
                    paint.setShader(new LinearGradient(segmentRect.left, segmentRect.top,
                            segmentRect.right, segmentRect.bottom,
                            skinColors(0xFFFFF0B6,0xFFFFD16C,0xFFB8782E,
                                    0xFFFFFFE0,0xFFF0BC53,0xFF9D5C21,
                                    0xFFE2FFFF,0xFF7CEBFF,0xFF277AB9),
                            null, Shader.TileMode.CLAMP));
                } else {
                    int topColor = i < 3
                            ? skinColor(0xFF9AF4C6,0xFFFFE1A2,0xFFB9F8FF)
                            : skinColor(0xFF54DDA7,0xFFFFBE62,0xFF5ADFF7);
                    int midColor = i < 3
                            ? skinColor(0xFF38C98B,0xFFE7A84F,0xFF2EB9E9)
                            : skinColor(0xFF15996F,0xFFB8752E,0xFF1677BC);
                    int bottomColor = i < 3
                            ? skinColor(0xFF168D68,0xFF96602A,0xFF14618F)
                            : skinColor(0xFF08614F,0xFF70451F,0xFF0E3D76);
                    paint.setShader(new LinearGradient(segmentRect.left, segmentRect.top,
                            segmentRect.left, segmentRect.bottom,
                            new int[]{topColor, midColor, bottomColor}, null, Shader.TileMode.CLAMP));
                }
                canvas.drawRoundRect(segmentRect, radius, radius, paint);
                paint.setShader(null);

                // Thin reflective top edge and darker lower edge create a rounded 3D finish.
                highlightRect.set(segmentRect.left + cellSize * .10f,
                        segmentRect.top + cellSize * .08f,
                        segmentRect.right - cellSize * .10f,
                        segmentRect.top + cellSize * .22f);
                paint.setColor(i == 0 ? 0xBFFFFFF0 : 0x667CFFD0);
                canvas.drawRoundRect(highlightRect, cellSize * .07f, cellSize * .07f, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp(.75f));
                paint.setColor(i == 0 ? 0xFFFFF4D6 : 0x889AF5CD);
                canvas.drawRoundRect(segmentRect, radius, radius, paint);
                paint.setStyle(Paint.Style.FILL);

                if (i == 0) {
                    float eyeRadius = cellSize * .075f;
                    float ex1 = segmentRect.centerX(), ey1 = segmentRect.centerY();
                    float ex2 = ex1, ey2 = ey1;
                    switch (engine.direction()) {
                        case RIGHT:
                            ex1 += cellSize * .17f; ex2 = ex1;
                            ey1 -= cellSize * .14f; ey2 += cellSize * .14f; break;
                        case LEFT:
                            ex1 -= cellSize * .17f; ex2 = ex1;
                            ey1 -= cellSize * .14f; ey2 += cellSize * .14f; break;
                        case UP:
                            ey1 -= cellSize * .17f; ey2 = ey1;
                            ex1 -= cellSize * .14f; ex2 += cellSize * .14f; break;
                        case DOWN:
                            ey1 += cellSize * .17f; ey2 = ey1;
                            ex1 -= cellSize * .14f; ex2 += cellSize * .14f; break;
                    }
                    paint.setColor(0xFFFFF8E8);
                    canvas.drawCircle(ex1, ey1, eyeRadius, paint);
                    canvas.drawCircle(ex2, ey2, eyeRadius, paint);
                    paint.setColor(0xFF173B35);
                    canvas.drawCircle(ex1, ey1, eyeRadius * .55f, paint);
                    canvas.drawCircle(ex2, ey2, eyeRadius * .55f, paint);
                    paint.setColor(Color.WHITE);
                    canvas.drawCircle(ex1 - eyeRadius * .15f, ey1 - eyeRadius * .18f,
                            eyeRadius * .19f, paint);
                    canvas.drawCircle(ex2 - eyeRadius * .15f, ey2 - eyeRadius * .18f,
                            eyeRadius * .19f, paint);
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
            float centerX = boardRect.centerX();
            float centerY = boardRect.centerY();
            float boxWidth = boardRect.width() * .82f;
            float boxHeight = dp(104);
            float left = centerX - boxWidth / 2f;
            float top = centerY - boxHeight / 2f;
            paint.setShader(new LinearGradient(left, top, left, top + boxHeight,
                    new int[]{0xF20B2936, 0xF2091A29}, null, Shader.TileMode.CLAMP));
            paint.setStyle(Paint.Style.FILL);
            canvas.drawRoundRect(left, top, left + boxWidth, top + boxHeight,
                    dp(17), dp(17), paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1.2f));
            paint.setColor(skinColor(0xFFD5AE67,0xFFF0C66E,0xFF58E7FF));
            canvas.drawRoundRect(left, top, left + boxWidth, top + boxHeight,
                    dp(17), dp(17), paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
            paint.setTextSize(dp(25));
            paint.setColor(0xFFFFE3A4);
            canvas.drawText(title, centerX, centerY - dp(4), paint);
            paint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            paint.setTextSize(dp(10));
            paint.setColor(0xFFE4F1EC);
            canvas.drawText(subtitle, centerX, centerY + dp(21), paint);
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
