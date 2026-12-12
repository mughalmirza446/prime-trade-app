package com.primetrade.official;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Native colour-sort puzzle with local level progression, undo and smooth Canvas tubes. */
public final class PrimeSortPuzzleGameView extends LinearLayout {
    private static final String PREFS = "prime_sort_puzzle_v1";
    private static final int CAPACITY = 4;
    private static final int MAX_LEVEL = 60;
    private static final int[] COLORS = {
            0xFF2FB5F4, 0xFFFFA34A, 0xFF9A73F4, 0xFF2ED0A2,
            0xFFFF668B, 0xFFFFD154, 0xFF5A8DF5, 0xFF32C4BE
    };

    /** Tubes are bottom-to-top lists; each colour appears exactly CAPACITY times. */
    static final class Engine {
        final ArrayList<ArrayList<Integer>> tubes = new ArrayList<>();
        private final Random random;
        private Snapshot previous;
        int level;
        int moves;
        int selected = -1;
        int colorCount;
        boolean won;

        Engine(int level, long seed) {
            random = new Random(seed);
            loadLevel(level);
        }

        Engine(int[][] fixture) {
            random = new Random(1);
            level = 1;
            colorCount = fixture.length;
            for (int[] tube : fixture) {
                ArrayList<Integer> values = new ArrayList<>();
                for (int value : tube) values.add(value);
                tubes.add(values);
            }
            selected = -1;
            moves = 0;
            won = isSolved();
        }

        void loadLevel(int wantedLevel) {
            level = Math.max(1, Math.min(MAX_LEVEL, wantedLevel));
            colorCount = Math.min(6, 3 + (level - 1) / 10);
            tubes.clear();
            ArrayList<Integer> deck = new ArrayList<>();
            for (int color = 1; color <= colorCount; color++) {
                for (int n = 0; n < CAPACITY; n++) deck.add(color);
            }
            Collections.shuffle(deck, random);
            int cursor = 0;
            for (int tube = 0; tube < colorCount + 2; tube++) {
                ArrayList<Integer> contents = new ArrayList<>();
                if (tube < colorCount) {
                    for (int n = 0; n < CAPACITY; n++) contents.add(deck.get(cursor++));
                }
                tubes.add(contents);
            }
            // Extremely unlikely, but never serve an already-solved opening board.
            if (isSolved()) {
                Collections.reverse(tubes.get(0));
                if (tubes.get(0).size() > 1) Collections.swap(tubes.get(0), 0, 1);
            }
            selected = -1;
            moves = 0;
            won = false;
            previous = null;
        }

        int tubeCount() { return tubes.size(); }
        int tubeSize(int index) { return index < 0 || index >= tubes.size() ? 0 : tubes.get(index).size(); }
        int tubeColorAt(int index, int layer) {
            if (index < 0 || index >= tubes.size()) return 0;
            ArrayList<Integer> tube = tubes.get(index);
            if (layer < 0 || layer >= tube.size()) return 0;
            return tube.get(layer);
        }
        int colorArgb(int colorId) {
            if (colorId <= 0) return 0;
            return COLORS[(colorId - 1) % COLORS.length];
        }

        boolean tapTube(int index) {
            if (won || index < 0 || index >= tubes.size()) return false;
            ArrayList<Integer> target = tubes.get(index);
            if (selected < 0) {
                if (target.isEmpty()) return false;
                selected = index;
                return true;
            }
            if (selected == index) {
                selected = -1;
                return true;
            }
            ArrayList<Integer> source = tubes.get(selected);
            if (canPour(selected, index)) {
                previous = snapshot();
                int color = source.get(source.size() - 1);
                int count = 0;
                for (int i = source.size() - 1; i >= 0 && source.get(i) == color; i--) count++;
                int amount = Math.min(count, CAPACITY - target.size());
                for (int n = 0; n < amount; n++) target.add(source.remove(source.size() - 1));
                moves++;
                selected = -1;
                won = isSolved();
                return true;
            }
            // A different non-empty tube becomes the new source selection.
            if (!target.isEmpty()) {
                selected = index;
                return true;
            }
            selected = -1;
            return true;
        }

        boolean canPour(int from, int to) {
            if (from < 0 || to < 0 || from >= tubes.size() || to >= tubes.size() || from == to) return false;
            ArrayList<Integer> source = tubes.get(from);
            ArrayList<Integer> target = tubes.get(to);
            if (source.isEmpty() || target.size() >= CAPACITY) return false;
            return target.isEmpty() || target.get(target.size() - 1).equals(source.get(source.size() - 1));
        }

        boolean undo() {
            if (previous == null || won) return false;
            restore(previous);
            previous = null;
            return true;
        }

        boolean hasUndo() { return previous != null; }

        void restart() {
            // Re-shuffle using a fresh deterministic sequence without changing the current level.
            loadLevel(level);
            random.nextLong();
            ArrayList<Integer> deck = new ArrayList<>();
            for (int color = 1; color <= colorCount; color++)
                for (int n = 0; n < CAPACITY; n++) deck.add(color);
            Collections.shuffle(deck, random);
            int cursor = 0;
            for (int i = 0; i < colorCount; i++) {
                tubes.get(i).clear();
                for (int n = 0; n < CAPACITY; n++) tubes.get(i).add(deck.get(cursor++));
            }
            selected = -1;
            moves = 0;
            won = isSolved();
            previous = null;
        }

        boolean isSolved() {
            for (ArrayList<Integer> tube : tubes) {
                if (tube.isEmpty()) continue;
                if (tube.size() != CAPACITY) return false;
                int color = tube.get(0);
                for (int ball : tube) if (ball != color) return false;
            }
            return true;
        }

        private Snapshot snapshot() {
            ArrayList<ArrayList<Integer>> copy = new ArrayList<>();
            for (ArrayList<Integer> tube : tubes) copy.add(new ArrayList<>(tube));
            return new Snapshot(copy, moves, selected, won);
        }

        private void restore(Snapshot state) {
            tubes.clear();
            for (ArrayList<Integer> tube : state.tubes) tubes.add(new ArrayList<>(tube));
            moves = state.moves;
            selected = state.selected;
            won = state.won;
        }

        private static final class Snapshot {
            final ArrayList<ArrayList<Integer>> tubes;
            final int moves, selected;
            final boolean won;
            Snapshot(ArrayList<ArrayList<Integer>> tubes, int moves, int selected, boolean won) {
                this.tubes = tubes; this.moves = moves; this.selected = selected; this.won = won;
            }
        }
    }

    private final SharedPreferences preferences;
    private final Engine engine;
    private final TubeBoard board;
    private final TextView levelValue, movesValue, bestValue, status, nextButton;
    private final TextView undoButton;
    private int bestMoves;

    public PrimeSortPuzzleGameView(Context context) {
        super(context);
        preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        int level = Math.max(1, preferences.getInt("unlocked_level", 1));
        engine = new Engine(level, System.nanoTime());
        bestMoves = preferences.getInt("best_moves_" + level, 0);
        setOrientation(VERTICAL);
        setPadding(PrimeGameUi.dp(context, 8), PrimeGameUi.dp(context, 8),
                PrimeGameUi.dp(context, 8), PrimeGameUi.dp(context, 16));
        setBackground(PrimeGameUi.gradient(context, 0xFF0D2340, 0xFF153E59, 0, 18));

        addHero();
        LinearLayout stats = new LinearLayout(context);
        stats.setOrientation(HORIZONTAL);
        stats.setGravity(Gravity.CENTER);
        levelValue = PrimeGameUi.text(context, String.valueOf(engine.level), 19, Color.WHITE, true);
        movesValue = PrimeGameUi.text(context, "0", 19, Color.WHITE, true);
        bestValue = PrimeGameUi.text(context, bestMoves == 0 ? "—" : String.valueOf(bestMoves), 19, Color.WHITE, true);
        addStat(stats, "LEVEL", levelValue, PrimeGameUi.GOLD);
        addStat(stats, "MOVES", movesValue, 0xFF4AC7F4);
        addStat(stats, "BEST", bestValue, 0xFF44D6A1);
        LayoutParams statsLp = new LayoutParams(-1, PrimeGameUi.dp(context, 74));
        statsLp.topMargin = PrimeGameUi.dp(context, 10);
        addView(stats, statsLp);

        status = PrimeGameUi.text(context, "TAP A TUBE TO LIFT · TAP A MATCHING TUBE TO POUR", 9,
                0xFFD6E8F2, true);
        status.setGravity(Gravity.CENTER);
        status.setPadding(PrimeGameUi.dp(context, 7), PrimeGameUi.dp(context, 8),
                PrimeGameUi.dp(context, 7), PrimeGameUi.dp(context, 8));
        status.setBackground(PrimeGameUi.solid(context, 0xFF1C4964, 0x5579A7C1, 10));
        LayoutParams statusLp = new LayoutParams(-1, -2);
        statusLp.topMargin = PrimeGameUi.dp(context, 10);
        addView(status, statusLp);

        board = new TubeBoard(context);
        board.setContentDescription("Sort Puzzle colour tubes. Tap a tube, then tap an empty tube or a tube with the same top colour.");
        addView(board, new LayoutParams(-1, boardHeight(engine.tubeCount())));

        TextView goal = PrimeGameUi.text(context, "SORT EACH COLOUR INTO ITS OWN FULL TUBE", 9,
                0xFFD8E7F0, true);
        goal.setGravity(Gravity.CENTER);
        LayoutParams goalLp = new LayoutParams(-1, PrimeGameUi.dp(context, 22));
        goalLp.topMargin = PrimeGameUi.dp(context, 5);
        addView(goal, goalLp);

        LinearLayout controls = new LinearLayout(context);
        controls.setOrientation(HORIZONTAL);
        undoButton = PrimeGameUi.button(context, "↶  UNDO", 0xFFEEF5FA, 0xFF1B405A, () -> {
            if (engine.undo()) updateUi("LAST POUR REVERSED");
            else updateUi("NO POUR AVAILABLE TO UNDO");
        });
        TextView restart = PrimeGameUi.button(context, "⟲  RESTART", 0xFFFFD477, 0xFF4D3816, () -> {
            engine.restart(); updateUi("LEVEL RESTARTED · TRY A NEW ROUTE");
        });
        nextButton = PrimeGameUi.button(context, "NEXT  →", 0xFF20BE91, Color.WHITE, this::nextLevel);
        addControl(controls, undoButton);
        addControl(controls, restart);
        addControl(controls, nextButton);
        LayoutParams controlsLp = new LayoutParams(-1, -2);
        controlsLp.topMargin = PrimeGameUi.dp(context, 10);
        addView(controls, controlsLp);

        TextView note = PrimeGameUi.text(context,
                "UP TO 60 LEVELS  ·  3–6 COLOURS  ·  UNDO YOUR LAST POUR",
                8, 0xFFBBD0DD, true);
        note.setGravity(Gravity.CENTER);
        LayoutParams noteLp = new LayoutParams(-1, -2);
        noteLp.topMargin = PrimeGameUi.dp(context, 10);
        addView(note, noteLp);
        updateUi("READY · SORT THE COLOURS");
    }

    private int boardHeight(int tubeCount) {
        int rows = (tubeCount + 3) / 4;
        return PrimeGameUi.dp(getContext(), rows * 170 + 10);
    }

    private void addHero() {
        Context context = getContext();
        LinearLayout hero = PrimeGameUi.panel(context, 0xFF183F5B, 0xFF0C2C49, 0x5575A5BD, 16);
        TextView kicker = PrimeGameUi.text(context, "PRIME TRADE  ·  GAME ZONE / LOGIC 02", 8,
                PrimeGameUi.GOLD, true);
        TextView title = PrimeGameUi.text(context, "SORT PUZZLE", 21, Color.WHITE, true);
        TextView sub = PrimeGameUi.text(context, "Colour logic · Smart moves · 60 handcrafted difficulty steps",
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

    private void tapTube(int tube) {
        boolean changed = engine.tapTube(tube);
        if (!changed) {
            updateUi(engine.selected < 0 ? "PICK A TUBE THAT HAS COLOURS" : "THAT POUR IS NOT ALLOWED");
            return;
        }
        PrimeGameUi.haptic(this, android.view.HapticFeedbackConstants.KEYBOARD_TAP);
        updateUi(engine.won ? "LEVEL COMPLETE · PERFECT SORT!" :
                engine.selected >= 0 ? "TUBE LIFTED · CHOOSE A MATCHING DESTINATION"
                        : "POUR COMPLETE · PLAN YOUR NEXT MOVE");
    }

    private void nextLevel() {
        if (!engine.won) {
            Toast.makeText(getContext(), "Finish this level before moving on.", Toast.LENGTH_SHORT).show();
            return;
        }
        int next = Math.min(MAX_LEVEL, engine.level + 1);
        preferences.edit().putInt("unlocked_level", Math.max(next, preferences.getInt("unlocked_level", 1))).apply();
        engine.loadLevel(next);
        bestMoves = preferences.getInt("best_moves_" + next, 0);
        bestValue.setText(bestMoves == 0 ? "—" : String.valueOf(bestMoves));
        levelValue.setText(String.valueOf(engine.level));
        board.getLayoutParams().height = boardHeight(engine.tubeCount());
        board.requestLayout();
        updateUi("LEVEL " + next + " · NEW COLOURS, NEW CHALLENGE");
    }

    private void updateUi(String message) {
        levelValue.setText(String.valueOf(engine.level));
        movesValue.setText(String.valueOf(engine.moves));
        if (engine.won) {
            bestMoves = bestMoves == 0 ? engine.moves : Math.min(bestMoves, engine.moves);
            preferences.edit().putInt("best_moves_" + engine.level, bestMoves).apply();
            bestValue.setText(String.valueOf(bestMoves));
            status.setText("✓  LEVEL " + engine.level + " COMPLETE · " + engine.moves + " MOVES");
            nextButton.setAlpha(engine.level >= MAX_LEVEL ? .45f : 1f);
        } else {
            status.setText(message);
            nextButton.setAlpha(.72f);
        }
        undoButton.setAlpha(engine.hasUndo() ? 1f : .55f);
        board.invalidate();
    }

    private final class TubeBoard extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final float density = getResources().getDisplayMetrics().density;
        private float rowHeight;

        TubeBoard(Context context) {
            super(context);
            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int count = engine.tubeCount();
            int rows = (count + 3) / 4;
            rowHeight = getHeight() / (float) rows;
            float colWidth = getWidth() / 4f;
            for (int i = 0; i < count; i++) {
                int row = i / 4;
                int col = i % 4;
                float centerX = (col + .5f) * colWidth;
                float baseY = row * rowHeight;
                float tubeW = Math.min(PrimeGameUi.dp(getContext(), 50), colWidth * .66f);
                float tubeH = Math.min(PrimeGameUi.dp(getContext(), 118), rowHeight * .70f);
                float lift = engine.selected == i ? PrimeGameUi.dp(getContext(), 9) : 0;
                float top = baseY + (rowHeight - tubeH) / 2f - lift;
                float left = centerX - tubeW / 2f;

                // Diffused glass shadow and tube body.
                paint.setColor(0x55222B45);
                rect.set(left - 2 * density, top + 5 * density,
                        left + tubeW + 2 * density, top + tubeH + 7 * density);
                canvas.drawRoundRect(rect, 17 * density, 17 * density, paint);

                rect.set(left, top, left + tubeW, top + tubeH);
                paint.setShader(new LinearGradient(left, top, left + tubeW, top + tubeH,
                        0xAAE9F7FF, 0x225E9DBD, Shader.TileMode.CLAMP));
                canvas.drawRoundRect(rect, 15 * density, 15 * density, paint);
                paint.setShader(null);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2 * density);
                paint.setColor(engine.selected == i ? PrimeGameUi.GOLD : 0xB8C5E4F2);
                canvas.drawRoundRect(rect, 15 * density, 15 * density, paint);
                paint.setStyle(Paint.Style.FILL);

                float inner = tubeW - 9 * density;
                float segH = (tubeH - 15 * density) / CAPACITY;
                for (int layer = 0; layer < engine.tubeSize(i); layer++) {
                    int argb = engine.colorArgb(engine.tubeColorAt(i, layer));
                    float y = top + tubeH - 7 * density - (layer + 1) * segH;
                    rect.set(left + 4.5f * density, y,
                            left + tubeW - 4.5f * density,
                            y + segH + 1.2f * density);
                    paint.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
                            PrimeGameUi.blend(argb, Color.WHITE, .22f),
                            PrimeGameUi.blend(argb, Color.BLACK, .12f), Shader.TileMode.CLAMP));
                    canvas.drawRoundRect(rect, 5 * density, 5 * density, paint);
                    paint.setShader(null);
                    paint.setColor(0x33FFFFFF);
                    rect.set(left + 7 * density, y + 2 * density,
                            left + tubeW * .55f, y + 5 * density);
                    canvas.drawRoundRect(rect, 2 * density, 2 * density, paint);
                }

                paint.setColor(0x66FFFFFF);
                paint.setStrokeWidth(1.3f * density);
                paint.setStyle(Paint.Style.STROKE);
                canvas.drawLine(left + 8 * density, top + 12 * density,
                        left + 8 * density, top + tubeH - 17 * density, paint);
                paint.setStyle(Paint.Style.FILL);

                paint.setColor(0xFFEAF4FB);
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTextSize(9 * density);
                paint.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD));
                canvas.drawText(String.valueOf(i + 1), centerX, top + tubeH + 17 * density, paint);
            }
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (event.getAction() == MotionEvent.ACTION_UP) {
                int cols = 4;
                int rows = (engine.tubeCount() + 3) / 4;
                int col = (int) (event.getX() / Math.max(1f, getWidth() / (float) cols));
                int row = (int) (event.getY() / Math.max(1f, getHeight() / (float) rows));
                int index = row * cols + col;
                if (index >= 0 && index < engine.tubeCount()) tapTube(index);
                return true;
            }
            return true;
        }
    }
}
