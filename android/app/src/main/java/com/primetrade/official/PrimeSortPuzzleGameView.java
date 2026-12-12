package com.primetrade.official;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.animation.ValueAnimator;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.animation.DecelerateInterpolator;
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
    private static final int MAX_LEVEL = 20;
    private static final int[] COLORS = {
            0xFF39D8F5, 0xFFFF9B59, 0xFFA78AFF, 0xFF34D6A0,
            0xFFFF648D, 0xFFFFD46B, 0xFF5C91FF, 0xFF36D5CC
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
            colorCount = Math.min(6, 3 + (level - 1) / 4);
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

        static int levelCount() { return MAX_LEVEL; }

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
            // loadLevel already creates a fresh shuffled board and two empty reserve tubes.
            loadLevel(level);
        }

        boolean isSolved() {
            // A colour is complete only when all four units occupy one full tube.
            for (ArrayList<Integer> tube : tubes) {
                if (tube.isEmpty()) continue;
                if (tube.size() != CAPACITY) return false;
                int color = tube.get(0);
                for (int ball : tube) if (ball != color) return false;
            }
            return true;
        }

        int[] findHint() {
            if (won) return null;
            int bestFrom = -1, bestTo = -1, bestScore = Integer.MIN_VALUE;
            for (int from = 0; from < tubes.size(); from++) {
                ArrayList<Integer> source = tubes.get(from);
                if (source.isEmpty()) continue;
                int color = source.get(source.size() - 1);
                int run = 0;
                for (int i = source.size() - 1; i >= 0 && source.get(i) == color; i--) run++;
                for (int to = 0; to < tubes.size(); to++) {
                    if (!canPour(from, to)) continue;
                    ArrayList<Integer> target = tubes.get(to);
                    int score = target.isEmpty() ? 0 : 100;
                    if (target.size() + Math.min(run, CAPACITY - target.size()) == CAPACITY) score += 80;
                    if (source.size() == run && target.isEmpty()) score -= 30;
                    if (score > bestScore) {
                        bestScore = score;
                        bestFrom = from;
                        bestTo = to;
                    }
                }
            }
            return bestFrom < 0 ? null : new int[]{bestFrom, bestTo};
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
    private final TextView hintButton;
    private final PrimeGameViewport.Tracker viewportTracker;
    private ValueAnimator selectionAnimator;
    private int bestMoves;
    private int loggedCompletionLevel = -1;
    private int hintFrom = -1;
    private int hintTo = -1;

    public PrimeSortPuzzleGameView(Context context) {
        super(context);
        preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        int level = Math.max(1, Math.min(MAX_LEVEL, preferences.getInt("unlocked_level", 1)));
        engine = new Engine(level, System.nanoTime());
        bestMoves = preferences.getInt("best_moves_" + level, 0);
        setOrientation(VERTICAL);
        setPadding(PrimeGameUi.dp(context, 8), PrimeGameUi.dp(context, 8),
                PrimeGameUi.dp(context, 8), PrimeGameUi.dp(context, 16));
        setBackground(PrimeGameUi.gradient(context, 0xFF0B1028, 0xFF182E4B, 0x335F72E8, 18));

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

        status = PrimeGameUi.text(context, "TAP A TUBE OR DRAG IT TO A MATCHING DESTINATION", 9,
                0xFFD6E8F2, true);
        status.setGravity(Gravity.CENTER);
        status.setPadding(PrimeGameUi.dp(context, 7), PrimeGameUi.dp(context, 8),
                PrimeGameUi.dp(context, 7), PrimeGameUi.dp(context, 8));
        status.setBackground(PrimeGameUi.gradient(context, 0xFF26264D, 0xFF122340, 0x887A80E8, 12));
        status.setElevation(PrimeGameUi.dp(context, 2));
        LayoutParams statusLp = new LayoutParams(-1, -2);
        statusLp.topMargin = PrimeGameUi.dp(context, 10);
        addView(status, statusLp);

        board = new TubeBoard(context);
        board.setContentDescription("Sort Puzzle colour tubes. Tap a tube and tap an empty or matching tube, or drag a tube directly onto a valid destination.");
        addView(board, new LayoutParams(-1, boardHeight(engine.tubeCount())));

        TextView goal = PrimeGameUi.text(context, "SORT EACH COLOUR INTO ITS OWN FULL TUBE", 9,
                0xFFD8E7F0, true);
        goal.setGravity(Gravity.CENTER);
        goal.setLetterSpacing(.08f);
        goal.setBackground(PrimeGameUi.solid(context, 0xFF172645, 0x667F8AFF, 9));
        LayoutParams goalLp = new LayoutParams(-1, PrimeGameUi.dp(context, 26));
        goalLp.topMargin = PrimeGameUi.dp(context, 5);
        addView(goal, goalLp);

        LinearLayout controls = new LinearLayout(context);
        controls.setOrientation(HORIZONTAL);
        undoButton = PrimeGameUi.button(context, "↶  UNDO", 0xFFEEF5FA, 0xFF1B405A, () -> {
            hintFrom = hintTo = -1;
            if (engine.undo()) {
                animateSelection();
                updateUi("LAST POUR REVERSED");
            } else updateUi("NO POUR AVAILABLE TO UNDO");
        });
        hintButton = PrimeGameUi.button(context, "✦  HINT", 0xFF20C9AA, Color.WHITE, this::showHint);
        TextView restart = PrimeGameUi.button(context, "⟲  RESTART", 0xFFFFD477, 0xFF4D3816, () -> {
            engine.restart();
            hintFrom = hintTo = -1;
            animateSelection();
            updateUi("LEVEL RESTARTED · A FRESH COLOUR MIX");
        });
        nextButton = PrimeGameUi.button(context, "NEXT  →", 0xFF5C79FF, Color.WHITE, this::nextLevel);
        addControl(controls, undoButton);
        addControl(controls, hintButton);
        addControl(controls, restart);
        addControl(controls, nextButton);
        LayoutParams controlsLp = new LayoutParams(-1, -2);
        controlsLp.topMargin = PrimeGameUi.dp(context, 10);
        addView(controls, controlsLp);

        TextView note = PrimeGameUi.text(context,
                "20 LEVEL CAMPAIGN  ·  3–6 COLOURS  ·  HINTS, UNDO & 3-STAR RECORDS",
                8, 0xFFBBD0DD, true);
        note.setGravity(Gravity.CENTER);
        LayoutParams noteLp = new LayoutParams(-1, -2);
        noteLp.topMargin = PrimeGameUi.dp(context, 10);
        addView(note, noteLp);
        updateUi("READY · SORT THE COLOURS");
        viewportTracker = new PrimeGameViewport.Tracker(this, this::applyResponsiveLayout);
    }

    private void applyResponsiveLayout() {
        int widthDp = PrimeGameViewport.widthDp(this);
        int heightDp = PrimeGameViewport.heightDp(this);
        boolean compact = heightDp < 740 || widthDp < 360;
        View stats = getChildAt(1);
        if (stats != null) {
            LayoutParams statsLp = (LayoutParams) stats.getLayoutParams();
            statsLp.height = PrimeGameUi.dp(getContext(), compact ? 62 : 74);
            stats.setLayoutParams(statsLp);
        }
        LayoutParams boardLp = (LayoutParams) board.getLayoutParams();
        boardLp.height = boardHeight(engine.tubeCount());
        board.setLayoutParams(boardLp);
        setPadding(PrimeGameUi.dp(getContext(), 7), PrimeGameUi.dp(getContext(), compact ? 5 : 8),
                PrimeGameUi.dp(getContext(), 7), PrimeGameUi.dp(getContext(), compact ? 8 : 14));
        View footer = getChildAt(getChildCount() - 1);
        if (footer != null) footer.setVisibility(heightDp < 720 ? View.GONE : View.VISIBLE);
    }

    private int boardHeight(int tubeCount) {
        int rows = (tubeCount + 3) / 4;
        int heightDp = PrimeGameViewport.heightDp(this);
        int rowHeightDp = PrimeGameViewport.clamp((heightDp - 430) / Math.max(1, rows), 118, 170);
        return PrimeGameUi.dp(getContext(), rows * rowHeightDp + 10);
    }

    private void addHero() {
        Context context = getContext();
        LinearLayout hero = PrimeGameUi.panel(context, 0xFF292451, 0xFF101A34, 0x997C8BFF, 18);
        hero.setOrientation(HORIZONTAL);
        hero.setGravity(Gravity.CENTER_VERTICAL);
        PrimeGameHeroArt art = new PrimeGameHeroArt(context, "sort", 0xFF66DFF6, 0xFFA58AFF);
        LayoutParams artLp = new LayoutParams(PrimeGameUi.dp(context, 78), PrimeGameUi.dp(context, 78));
        artLp.rightMargin = PrimeGameUi.dp(context, 12);
        hero.addView(art, artLp);
        LinearLayout copy = new LinearLayout(context);
        copy.setOrientation(VERTICAL);
        TextView kicker = PrimeGameUi.text(context, "PRIME ARCADE  /  02 · LIQUID LAB", 8,
                0xFFC7B9FF, true);
        kicker.setLetterSpacing(.10f);
        TextView title = PrimeGameUi.text(context, "SORT PUZZLE", 23, Color.WHITE, true);
        title.setTypeface(android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD));
        TextView sub = PrimeGameUi.text(context, "Layer by colour. Pour with precision. 20 stages.",
                9, 0xFFE0E2F7, false);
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

    private void showHint() {
        int[] hint = engine.findHint();
        if (hint == null) {
            hintFrom = hintTo = -1;
            updateUi("NO VALID POUR · RESTART TO MIX AGAIN");
            return;
        }
        hintFrom = hint[0];
        hintTo = hint[1];
        updateUi("HINT · POUR TUBE " + (hintFrom + 1) + " INTO TUBE " + (hintTo + 1));
    }

    private void animateSelection() {
        if (selectionAnimator != null) selectionAnimator.cancel();
        float start = board.selectionLift;
        float target = engine.selected >= 0 ? 1f : 0f;
        selectionAnimator = ValueAnimator.ofFloat(start, target);
        selectionAnimator.setDuration(155L);
        selectionAnimator.setInterpolator(new DecelerateInterpolator());
        selectionAnimator.addUpdateListener(value -> {
            board.selectionLift = (float) value.getAnimatedValue();
            board.invalidate();
        });
        selectionAnimator.start();
    }

    private void tapTube(int tube) {
        hintFrom = hintTo = -1;
        int pourFrom = engine.selected;
        boolean validPour = pourFrom >= 0 && pourFrom != tube && engine.canPour(pourFrom, tube);
        int pouredColor = validPour && engine.tubeSize(pourFrom) > 0
                ? engine.colorArgb(engine.tubeColorAt(pourFrom, engine.tubeSize(pourFrom) - 1))
                : Color.WHITE;
        boolean changed = engine.tapTube(tube);
        if (!changed) {
            updateUi(engine.selected < 0 ? "PICK A TUBE THAT HAS COLOURS" : "THAT POUR IS NOT ALLOWED");
            return;
        }
        PrimeGameUi.haptic(this, android.view.HapticFeedbackConstants.KEYBOARD_TAP);
        if (validPour) board.playPourEffect(pourFrom, tube, pouredColor);
        animateSelection();
        updateUi(engine.won ? "LEVEL COMPLETE · PERFECT SORT!" :
                engine.selected >= 0 ? "TUBE LIFTED · CHOOSE A MATCHING DESTINATION"
                        : "POUR COMPLETE · PLAN YOUR NEXT MOVE");
    }

    private void nextLevel() {
        if (!engine.won) {
            Toast.makeText(getContext(), "Finish this level before moving on.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (engine.level >= MAX_LEVEL) {
            engine.restart();
            updateUi("20-LEVEL CAMPAIGN COMPLETE · REPLAY LEVEL 20");
            return;
        }
        int next = engine.level + 1;
        preferences.edit().putInt("unlocked_level", Math.max(next, preferences.getInt("unlocked_level", 1))).apply();
        engine.loadLevel(next);
        hintFrom = hintTo = -1;
        animateSelection();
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
            if(loggedCompletionLevel!=engine.level){
                loggedCompletionLevel=engine.level;
                PrimeGameActivityLog.record(getContext(),"SORT PUZZLE","Level "+engine.level+" completed",engine.moves+" moves · Best result saved");
            }
            bestMoves = bestMoves == 0 ? engine.moves : Math.min(bestMoves, engine.moves);
            preferences.edit().putInt("best_moves_" + engine.level, bestMoves).apply();
            bestValue.setText(String.valueOf(bestMoves));
            int unlocked = engine.level < MAX_LEVEL ? engine.level + 1 : MAX_LEVEL;
            preferences.edit().putInt("unlocked_level", Math.max(unlocked,
                    preferences.getInt("unlocked_level", 1))).apply();
            int par = 6 + engine.colorCount * 2 + (engine.level - 1) / 2;
            int stars = engine.moves <= par ? 3 : engine.moves <= par + 6 ? 2 : 1;
            String starText = stars == 3 ? "★★★" : stars == 2 ? "★★" : "★";
            status.setText(starText + "  LEVEL " + engine.level + " COMPLETE · " + engine.moves + " MOVES");
        } else {
            status.setText(message);
        }
        nextButton.setText(engine.level >= MAX_LEVEL ? "DONE ★" : "NEXT →");
        nextButton.setEnabled(engine.won);
        nextButton.setAlpha(engine.won ? 1f : .42f);
        undoButton.setAlpha(engine.hasUndo() ? 1f : .45f);
        hintButton.setAlpha(engine.findHint() != null ? 1f : .45f);
        board.invalidate();
    }

    private final class TubeBoard extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final Path liquidPath = new Path();
        private final float density = getResources().getDisplayMetrics().density;
        private float rowHeight;
        private float selectionLift;
        private int dragTarget=-1;
        private int dragSource=-1;
        private float downX, downY;
        private boolean dragging;
        private ValueAnimator ambientAnimator;
        private ValueAnimator pourAnimator;
        private float pourProgress;
        private int pourFrom = -1, pourTo = -1, pourColor = Color.WHITE;
        private final Path pourPath = new Path();

        TubeBoard(Context context) {
            super(context);
            // Use Android's accelerated Canvas renderer for glass and liquid gradients.
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (ambientAnimator == null) ambientAnimator = PrimeArcadeCanvas.startAmbient(this);
        }

        @Override protected void onDetachedFromWindow() {
            if (ambientAnimator != null) { ambientAnimator.cancel(); ambientAnimator = null; }
            if (pourAnimator != null) { pourAnimator.cancel(); pourAnimator = null; }
            super.onDetachedFromWindow();
        }

        void playPourEffect(int from, int to, int color) {
            if (pourAnimator != null) pourAnimator.cancel();
            pourFrom = from;
            pourTo = to;
            pourColor = color;
            pourProgress = 0f;
            pourAnimator = ValueAnimator.ofFloat(0f, 1f);
            pourAnimator.setDuration(440L);
            pourAnimator.setInterpolator(new DecelerateInterpolator());
            pourAnimator.addUpdateListener(value -> {
                pourProgress = (float) value.getAnimatedValue();
                invalidate();
            });
            pourAnimator.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(android.animation.Animator animation) {
                    pourProgress = 0f;
                    pourFrom = pourTo = -1;
                    invalidate();
                }
            });
            pourAnimator.start();
        }

        private float tubeCenterX(int index) {
            return ((index % 4) + .5f) * (getWidth() / 4f);
        }

        private float tubeTopY(int index) {
            int rows = (engine.tubeCount() + 3) / 4;
            float row = getHeight() / (float) Math.max(1, rows);
            float tubeHeight = Math.min(PrimeGameUi.dp(getContext(), 118), row * .70f);
            return (index / 4) * row + (row - tubeHeight) / 2f;
        }

        private void drawPourEffect(Canvas canvas) {
            if (pourFrom < 0 || pourTo < 0 || pourProgress <= 0f) return;
            float sx = tubeCenterX(pourFrom);
            float sy = tubeTopY(pourFrom) + PrimeGameUi.dp(getContext(), 9);
            float ex = tubeCenterX(pourTo);
            float ey = tubeTopY(pourTo) + PrimeGameUi.dp(getContext(), 9);
            float arc = Math.max(PrimeGameUi.dp(getContext(), 24),
                    Math.abs(ex - sx) * .15f + Math.abs(ey - sy) * .18f);
            float cx = (sx + ex) * .5f;
            float cy = Math.min(sy, ey) - arc;

            pourPath.reset();
            pourPath.moveTo(sx, sy);
            pourPath.quadTo(cx, cy, ex, ey);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(PrimeGameUi.dp(getContext(), 8));
            paint.setColor(0x40FFFFFF);
            canvas.drawPath(pourPath, paint);
            paint.setStrokeWidth(PrimeGameUi.dp(getContext(), 3.1f));
            paint.setShader(new LinearGradient(sx, sy, ex, ey,
                    new int[]{PrimeGameUi.blend(pourColor, Color.WHITE, .55f), pourColor,
                            PrimeGameUi.blend(pourColor, Color.BLACK, .20f)},
                    null, Shader.TileMode.CLAMP));
            canvas.drawPath(pourPath, paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setStrokeCap(Paint.Cap.BUTT);

            float t = pourProgress, inv = 1f - t;
            float px = inv * inv * sx + 2f * inv * t * cx + t * t * ex;
            float py = inv * inv * sy + 2f * inv * t * cy + t * t * ey;
            float bead = PrimeGameUi.dp(getContext(), 5f);
            PrimeArcadeCanvas.glow(canvas, paint, px, py, bead * 2.8f, pourColor, 105);
            paint.setColor(0xFFF7FFFF);
            canvas.drawCircle(px, py, bead * .62f, paint);
            paint.setColor(PrimeGameUi.blend(pourColor, Color.WHITE, .28f));
            canvas.drawCircle(px - bead * .8f, py + bead * .85f, bead * .35f, paint);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float phase = PrimeArcadeCanvas.phase();
            PrimeArcadeCanvas.backdrop(canvas, paint, getWidth(), getHeight(),
                    0xFF10142B, 0xFF132E48, 0xFF58DFF5, 0xFFA58AFF, phase);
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
                float lift = engine.selected == i ? PrimeGameUi.dp(getContext(), 9) * selectionLift : 0;
                float top = baseY + (rowHeight - tubeH) / 2f - lift;
                float left = centerX - tubeW / 2f;

                PrimeArcadeCanvas.glow(canvas, paint, centerX, top + tubeH * .52f,
                        tubeH * .70f, engine.selected == i ? 0xFFFFD477
                                : dragTarget == i ? 0xFF63F0BE : 0xFF64DDF5,
                        engine.selected == i || dragTarget == i ? 82 : 30);
                if (dragTarget == i) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(2.8f * density);
                    paint.setColor(0xFF83F8D1);
                    rect.set(left - 5 * density, top - 7 * density,
                            left + tubeW + 5 * density, top + tubeH + 5 * density);
                    canvas.drawRoundRect(rect, 20 * density, 20 * density, paint);
                    paint.setStyle(Paint.Style.FILL);
                }

                // Raised shadow, translucent crystal tube, bright glass lip and weighted base.
                paint.setColor(0x77303B58);
                rect.set(left - 2 * density, top + 5 * density,
                        left + tubeW + 2 * density, top + tubeH + 8 * density);
                canvas.drawRoundRect(rect, 18 * density, 18 * density, paint);

                rect.set(left, top, left + tubeW, top + tubeH);
                paint.setShader(new LinearGradient(left, top, left + tubeW, top + tubeH,
                        new int[]{0xDDF4FCFF, 0x6689B8D2, 0x332E5476},
                        new float[]{0f, .48f, 1f}, Shader.TileMode.CLAMP));
                canvas.drawRoundRect(rect, 16 * density, 16 * density, paint);
                paint.setShader(null);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(engine.selected == i ? 2.6f * density : 1.5f * density);
                paint.setColor(engine.selected == i ? PrimeGameUi.GOLD : 0xD9E8F7FF);
                canvas.drawRoundRect(rect, 16 * density, 16 * density, paint);
                paint.setStyle(Paint.Style.FILL);

                rect.set(left - 1.5f * density, top - 3.5f * density,
                        left + tubeW + 1.5f * density, top + 8 * density);
                paint.setShader(new LinearGradient(rect.left, rect.top, rect.left, rect.bottom,
                        0xFFF4FBFF, 0x8899C6DD, Shader.TileMode.CLAMP));
                canvas.drawRoundRect(rect, 7 * density, 7 * density, paint);
                paint.setShader(null);
                paint.setColor(0xBFFFFFFF);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1.1f * density);
                canvas.drawOval(left + 3 * density, top - 1.5f * density,
                        left + tubeW - 3 * density, top + 7 * density, paint);
                paint.setStyle(Paint.Style.FILL);

                float inner = tubeW - 9 * density;
                float segH = (tubeH - 15 * density) / CAPACITY;
                for (int layer = 0; layer < engine.tubeSize(i); layer++) {
                    int argb = engine.colorArgb(engine.tubeColorAt(i, layer));
                    float y = top + tubeH - 7 * density - (layer + 1) * segH;
                    float liquidLeft = left + 4.5f * density;
                    float liquidRight = left + tubeW - 4.5f * density;
                    float liquidBottom = y + segH + 1.2f * density;
                    rect.set(liquidLeft, y, liquidRight, liquidBottom);
                    paint.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
                            new int[]{PrimeGameUi.blend(argb, Color.WHITE, .34f),
                                    argb, PrimeGameUi.blend(argb, Color.BLACK, .20f)},
                            new float[]{0f, .40f, 1f}, Shader.TileMode.CLAMP));
                    canvas.drawRoundRect(rect, 5.5f * density, 5.5f * density, paint);
                    paint.setShader(null);
                    paint.setColor(0x66FFFFFF);
                    rect.set(liquidLeft + 2 * density, y + 2.2f * density,
                            liquidRight - 2 * density, y + 4.2f * density);
                    canvas.drawRoundRect(rect, 2 * density, 2 * density, paint);
                    if (layer == engine.tubeSize(i) - 1) {
                        liquidPath.reset();
                        liquidPath.moveTo(liquidLeft + 2 * density, y + 4 * density);
                        liquidPath.quadTo((liquidLeft + liquidRight) * .5f, y - 1.2f * density,
                                liquidRight - 2 * density, y + 4 * density);
                        paint.setStyle(Paint.Style.STROKE);
                        paint.setStrokeWidth(1.2f * density);
                        paint.setColor(0xAAFFFFFF);
                        canvas.drawPath(liquidPath, paint);
                        paint.setStyle(Paint.Style.FILL);
                    }
                    float bubblePhase = phase * 6.28318f + i * .73f + layer * 1.17f;
                    paint.setColor(0x66FFFFFF);
                    canvas.drawCircle(liquidLeft + inner * (.24f + .07f * (float) Math.sin(bubblePhase)),
                            y + segH * (.62f + .12f * (float) Math.sin(bubblePhase * .8f)),
                            1.35f * density, paint);
                    canvas.drawCircle(liquidLeft + inner * (.72f + .06f * (float) Math.cos(bubblePhase)),
                            y + segH * (.34f + .10f * (float) Math.cos(bubblePhase * .7f)),
                            .95f * density, paint);
                    paint.setColor(0x35FFFFFF);
                    canvas.drawCircle(liquidLeft + inner * .48f,
                            y + segH * .78f, .65f * density, paint);
                    paint.setColor(0x3A102B48);
                    rect.set(liquidLeft + 2 * density, liquidBottom - 3 * density,
                            liquidRight - 2 * density, liquidBottom - 1 * density);
                    canvas.drawRoundRect(rect, density, density, paint);
                }

                paint.setColor(0xBFFFFFFF);
                paint.setStrokeWidth(1.6f * density);
                paint.setStyle(Paint.Style.STROKE);
                canvas.drawLine(left + 8 * density, top + 13 * density,
                        left + 8 * density, top + tubeH - 17 * density, paint);
                paint.setStrokeWidth(.8f * density);
                paint.setColor(0x66FFFFFF);
                canvas.drawLine(left + tubeW - 7 * density, top + 18 * density,
                        left + tubeW - 7 * density, top + tubeH - 21 * density, paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setShader(new LinearGradient(left, top + tubeH - 5 * density,
                        left, top + tubeH + 4 * density, 0xFFF5FBFF, 0x5591B8D0,
                        Shader.TileMode.CLAMP));
                rect.set(left + 3 * density, top + tubeH - 5 * density,
                        left + tubeW - 3 * density, top + tubeH + 3 * density);
                canvas.drawRoundRect(rect, 5 * density, 5 * density, paint);
                paint.setShader(null);
                if (hintFrom == i || hintTo == i) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(2.2f * density);
                    paint.setColor(0xFFFFD477);
                    rect.set(left - 4 * density, top - 7 * density,
                            left + tubeW + 4 * density, top + tubeH + 5 * density);
                    canvas.drawRoundRect(rect, 19 * density, 19 * density, paint);
                    paint.setStyle(Paint.Style.FILL);
                }
                paint.setColor(0xFFEAF4FB);
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTextSize(9 * density);
                paint.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD));
                canvas.drawText(String.valueOf(i + 1), centerX, top + tubeH + 17 * density, paint);
            }
            drawPourEffect(canvas);
            rect.set(PrimeGameUi.dp(getContext(), 3), PrimeGameUi.dp(getContext(), 3),
                    getWidth() - PrimeGameUi.dp(getContext(), 3),
                    getHeight() - PrimeGameUi.dp(getContext(), 3));
            PrimeArcadeCanvas.neonFrame(canvas, paint, rect, PrimeGameUi.dp(getContext(), 20),
                    0xFF69E6F8, 0xFFFFD477, phase);
        }

        private int tubeAt(float x,float y) {
            int cols=4;
            int rows=(engine.tubeCount()+3)/4;
            int col=(int)(x/Math.max(1f,getWidth()/(float)cols));
            int row=(int)(y/Math.max(1f,getHeight()/(float)rows));
            int index=row*cols+col;
            return index>=0&&index<engine.tubeCount()?index:-1;
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            int action=event.getActionMasked();
            if(action==MotionEvent.ACTION_DOWN) {
                downX=event.getX();downY=event.getY();
                dragSource=tubeAt(downX,downY);
                dragging=false;dragTarget=dragSource;
                return true;
            }
            if(action==MotionEvent.ACTION_MOVE) {
                float dx=event.getX()-downX,dy=event.getY()-downY;
                float slop=android.view.ViewConfiguration.get(getContext()).getScaledTouchSlop();
                if(!dragging&&dx*dx+dy*dy>slop*slop){
                    dragging=true;
                    android.view.ViewParent parent=getParent();
                    if(parent!=null)parent.requestDisallowInterceptTouchEvent(true);
                }
                if(dragging){
                    dragTarget=tubeAt(event.getX(),event.getY());
                    invalidate();
                }
                return true;
            }
            if(action==MotionEvent.ACTION_UP){
                int destination=tubeAt(event.getX(),event.getY());
                if(dragging&&dragSource>=0&&destination>=0&&destination!=dragSource){
                    if(engine.selected<0)tapTube(dragSource);
                    if(engine.selected>=0&&engine.selected!=destination)tapTube(destination);
                }else if(!dragging&&destination>=0){
                    tapTube(destination);
                }
                android.view.ViewParent parent=getParent();
                if(parent!=null)parent.requestDisallowInterceptTouchEvent(false);
                dragTarget=-1;dragSource=-1;dragging=false;invalidate();
                return true;
            }
            if(action==MotionEvent.ACTION_CANCEL){
                android.view.ViewParent parent=getParent();
                if(parent!=null)parent.requestDisallowInterceptTouchEvent(false);
                dragTarget=-1;dragSource=-1;dragging=false;invalidate();
                return true;
            }
            return true;
        }
    }
}
