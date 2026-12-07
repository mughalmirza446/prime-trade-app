package com.primetrade.official;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Small, fully offline portrait-mode Snake game. Scores are stored only on this device;
 * no business records, network calls, advertising SDKs or additional permissions are used.
 */
public final class PrimeSnakeGameView extends LinearLayout {
    private static final int NAVY = 0xFF0B1F34;
    private static final int GOLD = 0xFFE4BB70;
    private static final int GREEN = 0xFF42D98A;
    private static final int BOARD = 0xFF102B35;
    private static final String PREFS = "prime_snake_local_game";

    enum Direction { UP, DOWN, LEFT, RIGHT }

    static final class Cell {
        final int x;
        final int y;
        Cell(int x, int y) { this.x = x; this.y = y; }
    }

    /** Pure local game rules, separated from the Android controls so they can be unit-tested. */
    static final class GameEngine {
        private final int columns;
        private final int rows;
        private final Random random;
        private final ArrayList<Cell> snake = new ArrayList<>();
        private Cell food;
        private Direction direction = Direction.RIGHT;
        private Direction nextDirection = Direction.RIGHT;
        private boolean turnQueued;
        private int score;
        private boolean gameOver;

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
            score = 0;
            gameOver = false;
            spawnFood();
        }

        void turn(Direction wanted) {
            // Accept at most one direction change between movement ticks. This prevents
            // rapid D-pad taps from queuing a 180-degree turn into the snake's body.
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
            if (x < 0 || x >= columns || y < 0 || y >= rows) {
                gameOver = true;
                return true;
            }

            // Moving into the current tail cell is legal when the tail moves away this tick.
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
                spawnFood();
            } else {
                snake.remove(snake.size() - 1);
            }
            return gameOver;
        }

        private void spawnFood() {
            ArrayList<Cell> free = new ArrayList<>();
            for (int y = 0; y < rows; y++) {
                for (int x = 0; x < columns; x++) {
                    boolean occupied = false;
                    for (Cell part : snake) {
                        if (part.x == x && part.y == y) { occupied = true; break; }
                    }
                    if (!occupied) free.add(new Cell(x, y));
                }
            }
            food = free.isEmpty() ? null : free.get(random.nextInt(free.size()));
            if (food == null) gameOver = true;
        }

        int score() { return score; }
        boolean isGameOver() { return gameOver; }
        int length() { return snake.size(); }
        int headX() { return snake.get(0).x; }
        int headY() { return snake.get(0).y; }
        Direction direction() { return direction; }
        Cell food() { return food; }
        List<Cell> snake() { return Collections.unmodifiableList(snake); }
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final GameEngine engine = new GameEngine(18, 18, new Random());
    private final SharedPreferences preferences;
    private final TextView scoreText;
    private final TextView bestText;
    private final TextView stateText;
    private final TextView pauseButton;
    private final BoardView boardView;
    private boolean started;
    private boolean running;
    private int tickMillis = 155;
    private int bestScore;

    private final Runnable gameTick = new Runnable() {
        @Override public void run() {
            if (!running) return;
            boolean ended = engine.step();
            updateScores();
            boardView.invalidate();
            if (ended || engine.isGameOver()) {
                running = false;
                stateText.setText("GAME OVER  ·  " + engine.score() + " POINTS");
                pauseButton.setText("Resume");
                boardView.invalidate();
                return;
            }
            handler.postDelayed(this, tickMillis);
        }
    };

    public PrimeSnakeGameView(Context context) {
        super(context);
        preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        bestScore = preferences.getInt("best_score", 0);
        setOrientation(VERTICAL);
        setPadding(dp(12), dp(10), dp(12), dp(16));
        setBackgroundColor(0xFFF4F6F8);

        TextView intro = new TextView(context);
        intro.setText("A classic phone Snake game. Play offline with the direction pad or swipe on the board.");
        intro.setTextColor(0xFF607184);
        intro.setTextSize(11);
        intro.setLineSpacing(dp(2), 1f);
        addView(intro, new LayoutParams(-1, -2));

        LinearLayout stats = new LinearLayout(context);
        stats.setOrientation(HORIZONTAL);
        stats.setGravity(Gravity.CENTER_VERTICAL);
        stats.setPadding(dp(12), dp(10), dp(12), dp(10));
        stats.setBackground(panel(0xFFFFFFFF, 16, 0xFFE1E7ED));
        LayoutParams statsLp = new LayoutParams(-1, -2);
        statsLp.topMargin = dp(10);
        addView(stats, statsLp);

        LinearLayout scoreBlock = new LinearLayout(context);
        scoreBlock.setOrientation(VERTICAL);
        TextView scoreLabel = label(context, "SCORE", 8, 0xFF748494);
        scoreText = label(context, "0", 21, NAVY);
        scoreText.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        scoreBlock.addView(scoreLabel);
        scoreBlock.addView(scoreText);
        stats.addView(scoreBlock, new LayoutParams(0, -2, 1));

        LinearLayout bestBlock = new LinearLayout(context);
        bestBlock.setOrientation(VERTICAL);
        bestBlock.setGravity(Gravity.CENTER);
        bestBlock.addView(label(context, "PERSONAL BEST", 8, 0xFF748494));
        bestText = label(context, String.valueOf(bestScore), 18, 0xFF9A6A22);
        bestText.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        bestBlock.addView(bestText);
        stats.addView(bestBlock, new LayoutParams(0, -2, 1));

        LinearLayout speedBlock = new LinearLayout(context);
        speedBlock.setOrientation(VERTICAL);
        speedBlock.setGravity(Gravity.END);
        speedBlock.addView(label(context, "SPEED", 8, 0xFF748494));
        Spinner speed = new Spinner(context);
        String[] speeds = {"Easy", "Normal", "Fast"};
        speed.setAdapter(new ArrayAdapter<>(context, android.R.layout.simple_spinner_dropdown_item, speeds));
        speed.setSelection(1);
        speed.setContentDescription("Snake game speed");
        speed.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                tickMillis = position == 0 ? 225 : position == 2 ? 95 : 155;
                if (running) {
                    handler.removeCallbacks(gameTick);
                    handler.postDelayed(gameTick, tickMillis);
                }
            }
            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });
        speedBlock.addView(speed, new LayoutParams(dp(104), dp(39)));
        stats.addView(speedBlock, new LayoutParams(-2, -2));

        boardView = new BoardView(context);
        boardView.setContentDescription("Prime Snake game board. Swipe up, down, left or right to steer.");
        boardView.setOnDirection(direction -> changeDirection(direction));
        LayoutParams boardLp = new LayoutParams(-1, dp(326));
        boardLp.topMargin = dp(12);
        addView(boardView, boardLp);

        stateText = label(context, "READY  ·  TAP START TO PLAY", 10, NAVY);
        stateText.setGravity(Gravity.CENTER);
        stateText.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        LayoutParams stateLp = new LayoutParams(-1, dp(32));
        stateLp.topMargin = dp(5);
        addView(stateText, stateLp);

        TextView controllerTitle = label(context, "DIRECTION CONTROLLER", 9, 0xFF6B7A89);
        controllerTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        controllerTitle.setGravity(Gravity.CENTER);
        LayoutParams controllerTitleLp = new LayoutParams(-1, dp(24));
        controllerTitleLp.topMargin = dp(2);
        addView(controllerTitle, controllerTitleLp);
        addDirectionPad(context);

        LinearLayout actions = new LinearLayout(context);
        actions.setOrientation(HORIZONTAL);
        LayoutParams actionsLp = new LayoutParams(-1, dp(48));
        actionsLp.topMargin = dp(10);
        addView(actions, actionsLp);

        TextView startButton = action(context, "START", 0xFF123A5A, Color.WHITE);
        startButton.setContentDescription("Start or resume Prime Snake");
        startButton.setOnClickListener(v -> startOrResume());
        actions.addView(startButton, new LayoutParams(0, -1, 1));

        pauseButton = action(context, "PAUSE", 0xFFE8EEF3, NAVY);
        pauseButton.setContentDescription("Pause or resume Prime Snake");
        pauseButton.setOnClickListener(v -> togglePause());
        LayoutParams pauseLp = new LayoutParams(0, -1, 1);
        pauseLp.leftMargin = dp(7);
        actions.addView(pauseButton, pauseLp);

        TextView restartButton = action(context, "RESTART", 0xFFFFF3DE, 0xFF815A21);
        restartButton.setContentDescription("Restart Prime Snake");
        restartButton.setOnClickListener(v -> restart());
        LayoutParams restartLp = new LayoutParams(0, -1, 1);
        restartLp.leftMargin = dp(7);
        actions.addView(restartButton, restartLp);
        updateScores();
    }

    private interface DirectionListener { void onDirection(Direction direction); }

    private void addDirectionPad(Context context) {
        LinearLayout pad = new LinearLayout(context);
        pad.setOrientation(VERTICAL);
        pad.setGravity(Gravity.CENTER);
        LayoutParams padLp = new LayoutParams(-1, -2);
        padLp.topMargin = dp(2);
        addView(pad, padLp);
        addPadRow(context, pad, null, new String[]{"\u25B2", "Move up"}, null);
        addPadRow(context, pad, new String[]{"\u25C0", "Move left"},
                new String[]{"\u2016", "Pause or resume"},
                new String[]{"\u25B6", "Move right"});
        addPadRow(context, pad, null, new String[]{"\u25BC", "Move down"}, null);
    }

    private void addPadRow(Context context, LinearLayout host, String[] left, String[] center, String[] right) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        LayoutParams rowLp = new LayoutParams(-2, dp(58));
        rowLp.bottomMargin = dp(5);
        host.addView(row, rowLp);
        addPadCell(context, row, left, 0);
        addPadCell(context, row, center, 1);
        addPadCell(context, row, right, 2);
    }

    private void addPadCell(Context context, LinearLayout row, String[] spec, int position) {
        View cell;
        if (spec == null) {
            cell = new View(context);
            cell.setLayoutParams(new LayoutParams(dp(70), dp(58)));
        } else {
            boolean centerKey = "Pause or resume".equals(spec[1]);
            TextView key = action(context, spec[0], centerKey ? 0xFFE5EBF0 : 0xFFFFFFFF, NAVY);
            key.setTextSize(centerKey ? 17 : 22);
            key.setBackground(panel(centerKey ? 0xFFE7EDF2 : 0xFFFFFFFF,
                    14, 0xFFD6DFE7));
            key.setElevation(dp(2));
            key.setContentDescription(spec[1]);
            if ("Move up".equals(spec[1])) key.setOnClickListener(v -> changeDirection(Direction.UP));
            else if ("Move down".equals(spec[1])) key.setOnClickListener(v -> changeDirection(Direction.DOWN));
            else if ("Move left".equals(spec[1])) key.setOnClickListener(v -> changeDirection(Direction.LEFT));
            else if ("Move right".equals(spec[1])) key.setOnClickListener(v -> changeDirection(Direction.RIGHT));
            else if (centerKey) key.setOnClickListener(v -> togglePause());
            key.setLayoutParams(new LayoutParams(dp(64), dp(58)));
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
        if (engine.isGameOver() || !started) engine.reset();
        started = true;
        running = true;
        stateText.setText("PLAYING  ·  GOOD LUCK!");
        pauseButton.setText("PAUSE");
        handler.removeCallbacks(gameTick);
        boardView.invalidate();
        handler.postDelayed(gameTick, tickMillis);
    }

    private void togglePause() {
        if (!started || engine.isGameOver()) {
            startOrResume();
            return;
        }
        if (running) {
            running = false;
            handler.removeCallbacks(gameTick);
            stateText.setText("PAUSED  ·  TAKE YOUR TIME");
            pauseButton.setText("RESUME");
        } else {
            running = true;
            stateText.setText("PLAYING  ·  GOOD LUCK!");
            pauseButton.setText("PAUSE");
            handler.removeCallbacks(gameTick);
            handler.postDelayed(gameTick, tickMillis);
        }
        boardView.invalidate();
    }

    private void restart() {
        handler.removeCallbacks(gameTick);
        engine.reset();
        started = true;
        running = true;
        stateText.setText("NEW GAME  ·  GOOD LUCK!");
        pauseButton.setText("PAUSE");
        updateScores();
        boardView.invalidate();
        handler.postDelayed(gameTick, tickMillis);
    }

    private void updateScores() {
        scoreText.setText(String.valueOf(engine.score()));
        if (engine.score() > bestScore) {
            bestScore = engine.score();
            preferences.edit().putInt("best_score", bestScore).apply();
        }
        bestText.setText(String.valueOf(bestScore));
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
            paint.setColor(BOARD);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawRoundRect(boardRect, dp(20), dp(20), paint);
            canvas.save();
            canvas.clipRect(boardRect);
            paint.setColor(0xFF1C3D46);
            paint.setStrokeWidth(dp(0.7f));
            paint.setStyle(Paint.Style.STROKE);
            for (int i = 1; i < 18; i++) {
                float x = boardLeft + i * cellSize;
                float y = boardTop + i * cellSize;
                canvas.drawLine(x, boardTop, x, boardTop + size, paint);
                canvas.drawLine(boardLeft, y, boardLeft + size, y, paint);
            }
            paint.setStyle(Paint.Style.FILL);

            Cell food = engine.food();
            if (food != null) {
                float cx = boardLeft + (food.x + .5f) * cellSize;
                float cy = boardTop + (food.y + .5f) * cellSize;
                paint.setColor(0xFFFF6E62);
                canvas.drawCircle(cx, cy, cellSize * .34f, paint);
                paint.setColor(0xFF8EDB8E);
                canvas.drawOval(cx, cy - cellSize * .48f, cx + cellSize * .18f,
                        cy - cellSize * .20f, paint);
            }

            List<Cell> snake = engine.snake();
            for (int i = snake.size() - 1; i >= 0; i--) {
                Cell part = snake.get(i);
                float inset = i == 0 ? cellSize * .07f : cellSize * .12f;
                float l = boardLeft + part.x * cellSize + inset;
                float t = boardTop + part.y * cellSize + inset;
                segmentRect.set(l, t, l + cellSize - inset * 2, t + cellSize - inset * 2);
                paint.setColor(i == 0 ? GOLD : i < 3 ? 0xFF56E69B : GREEN);
                canvas.drawRoundRect(segmentRect, cellSize * .24f, cellSize * .24f, paint);
            }
            if (!running) drawOverlay(canvas, !started ? "READY" :
                    engine.isGameOver() ? "GAME OVER" : "PAUSED",
                    !started ? "Tap START to begin" :
                    engine.isGameOver() ? "Tap RESTART for another round" : "Tap RESUME when ready");
            canvas.restore();
        }

        private void drawOverlay(Canvas canvas, String title, String subtitle) {
            paint.setColor(0xB8071A29);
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
        TextView view = label(context, text, 12, foreground);
        view.setGravity(Gravity.CENTER);
        view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        view.setPadding(dp(5), dp(5), dp(5), dp(5));
        view.setBackground(panel(background, 13, 0xFFD7E0E8));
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
