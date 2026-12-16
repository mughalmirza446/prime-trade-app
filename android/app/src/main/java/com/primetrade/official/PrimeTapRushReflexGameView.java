package com.primetrade.official;

import android.content.Context;
import android.animation.ValueAnimator;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Locale;
import java.util.Random;

/** A five-round, offline reaction-time game. Scores are stored locally and isolated from business data. */
public final class PrimeTapRushReflexGameView extends LinearLayout {
    private static final String PREFS = "prime_tap_rush_local_game";
    private static final String BEST_KEY = "best_score";
    private static final int ROUNDS = 5;
    private static final long FALSE_START_MS = 1500L;
    private static final int NAVY = 0xFF0B1F34;
    private static final int GOLD = 0xFFFFD477;
    private static final int TEAL = 0xFF36C8B2;
    private static final int GREEN = 0xFF24C88B;
    private static final int RED = 0xFFE36A75;

    private enum Stage { READY, WAIT, GO, RESULT, FALSE_START, DONE }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private final SharedPreferences preferences;
    private final ArrayList<Long> reactionTimes = new ArrayList<>();
    private final TextView roundLabel;
    private final TextView averageValue;
    private final TextView bestValue;
    private final TextView status;
    private final TextView target;
    private final TextView[] roundDots = new TextView[ROUNDS];
    private ValueAnimator targetPulse;
    private Stage stage = Stage.READY;
    private long goStartedAt;
    private int falseStarts;
    private int bestScore;
    private boolean completed;
    private Runnable nextRound;

    public PrimeTapRushReflexGameView(Context context) {
        super(context);
        preferences = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        bestScore = Math.max(0, preferences.getInt(BEST_KEY, 0));
        setOrientation(VERTICAL);
        setPadding(PrimeGameUi.dp(context, 4), PrimeGameUi.dp(context, 7),
                PrimeGameUi.dp(context, 4), PrimeGameUi.dp(context, 12));
        setContentDescription("Tap Rush Reflex five-round reaction training game. Wait for green, then tap the large target.");

        LinearLayout hero = PrimeGameUi.panel(context, 0xFF174B53, 0xFF082632, 0xFFD9B879, 18);
        hero.setOrientation(HORIZONTAL);
        hero.setGravity(Gravity.CENTER_VERTICAL);
        TextView emblem = PrimeGameUi.text(context, "⚡", 35, GOLD, true);
        emblem.setGravity(Gravity.CENTER);
        hero.addView(emblem, new LayoutParams(PrimeGameUi.dp(context, 60), PrimeGameUi.dp(context, 60)));
        LinearLayout copy = new LinearLayout(context);
        copy.setOrientation(VERTICAL);
        copy.setPadding(PrimeGameUi.dp(context, 9), 0, 0, 0);
        TextView kicker = PrimeGameUi.text(context, "PRIME ARCADE  /  06 · REFLEX LAB", 8, 0xFFFFE4A7, true);
        kicker.setLetterSpacing(.11f);
        TextView title = PrimeGameUi.text(context, "TAP RUSH REFLEX", 18, Color.WHITE, true);
        TextView note = PrimeGameUi.text(context, "Five rounds · Offline · Personal best", 9, 0xFFD5E7E5, false);
        copy.addView(kicker);
        LayoutParams titleLp = new LayoutParams(-1, -2);
        titleLp.topMargin = PrimeGameUi.dp(context, 4);
        copy.addView(title, titleLp);
        LayoutParams noteLp = new LayoutParams(-1, -2);
        noteLp.topMargin = PrimeGameUi.dp(context, 4);
        copy.addView(note, noteLp);
        hero.addView(copy, new LayoutParams(0, -2, 1));
        addView(hero, new LayoutParams(-1, -2));

        LinearLayout stats = new LinearLayout(context);
        stats.setOrientation(HORIZONTAL);
        stats.setGravity(Gravity.CENTER);
        TextView average = PrimeGameUi.text(context, "—", 19, Color.WHITE, true);
        averageValue = average;
        TextView best = PrimeGameUi.text(context, String.valueOf(bestScore), 19, Color.WHITE, true);
        bestValue = best;
        stats.addView(PrimeGameUi.stat(context, "AVERAGE · MS", average, TEAL),
                new LayoutParams(0, PrimeGameUi.dp(context, 76), 1));
        LayoutParams bestLp = new LayoutParams(0, PrimeGameUi.dp(context, 76), 1);
        bestLp.leftMargin = PrimeGameUi.dp(context, 8);
        stats.addView(PrimeGameUi.stat(context, "BEST SCORE", best, GOLD), bestLp);
        LayoutParams statsLp = new LayoutParams(-1, -2);
        statsLp.topMargin = PrimeGameUi.dp(context, 10);
        addView(stats, statsLp);

        roundLabel = PrimeGameUi.text(context, "ROUND 0 / 5", 9, 0xFFFFE0A0, true);
        roundLabel.setGravity(Gravity.CENTER);
        LayoutParams roundLp = new LayoutParams(-1, PrimeGameUi.dp(context, 26));
        roundLp.topMargin = PrimeGameUi.dp(context, 10);
        addView(roundLabel, roundLp);

        LinearLayout dots = new LinearLayout(context);
        dots.setGravity(Gravity.CENTER);
        for (int i = 0; i < ROUNDS; i++) {
            TextView dot = PrimeGameUi.text(context, String.valueOf(i + 1), 9, 0xFFA6C8D1, true);
            dot.setGravity(Gravity.CENTER);
            dot.setBackground(PrimeGameUi.solid(context, 0xFF153B4B, 0x667CA9B2, 30));
            LayoutParams dotLp = new LayoutParams(PrimeGameUi.dp(context, 30), PrimeGameUi.dp(context, 30));
            if (i > 0) dotLp.leftMargin = PrimeGameUi.dp(context, 8);
            dots.addView(dot, dotLp);
            roundDots[i] = dot;
        }
        LayoutParams dotsLp = new LayoutParams(-1, -2);
        dotsLp.bottomMargin = PrimeGameUi.dp(context, 10);
        addView(dots, dotsLp);

        target = PrimeGameUi.text(context, "START TEST", 22, Color.WHITE, true);
        target.setGravity(Gravity.CENTER);
        target.setLineSpacing(PrimeGameUi.dp(context, 2), 1f);
        target.setPadding(PrimeGameUi.dp(context, 16), PrimeGameUi.dp(context, 16),
                PrimeGameUi.dp(context, 16), PrimeGameUi.dp(context, 16));
        target.setMinHeight(PrimeGameUi.dp(context, 174));
        target.setFocusable(true);
        target.setClickable(true);
        target.setContentDescription("Tap Rush Reflex target. Tap to start, then wait for the target to turn green.");
        target.setOnClickListener(this::onTargetTapped);
        LayoutParams targetLp = new LayoutParams(-1, -2);
        targetLp.topMargin = PrimeGameUi.dp(context, 2);
        addView(target, targetLp);

        status = PrimeGameUi.text(context,
                "Tap START TEST. Wait until the target turns green, then react quickly.", 10,
                0xFFD4E4E9, false);
        status.setGravity(Gravity.CENTER);
        status.setLineSpacing(PrimeGameUi.dp(context, 3), 1f);
        status.setPadding(PrimeGameUi.dp(context, 8), PrimeGameUi.dp(context, 10),
                PrimeGameUi.dp(context, 8), PrimeGameUi.dp(context, 8));
        addView(status, new LayoutParams(-1, -2));

        TextView reset = PrimeGameUi.button(context, "↻  RESET TEST", 0xFF244C5A, Color.WHITE, this::resetGame);
        LayoutParams resetLp = new LayoutParams(-1, PrimeGameUi.dp(context, 44));
        resetLp.topMargin = PrimeGameUi.dp(context, 5);
        addView(reset, resetLp);

        render();
    }

    private void onTargetTapped(View view) {
        PrimeGameUi.haptic(view, android.view.HapticFeedbackConstants.KEYBOARD_TAP);
        switch (stage) {
            case READY:
            case DONE:
                resetRoundState();
                beginRound();
                break;
            case WAIT:
                removeNextRound();
                falseStarts++;
                reactionTimes.add(FALSE_START_MS);
                stage = Stage.FALSE_START;
                status.setText("FALSE START · Wait for the green signal before tapping. A 1,500 ms penalty was added.");
                scheduleContinue();
                break;
            case GO:
                long elapsed = Math.max(80L, Math.min(3000L, SystemClock.elapsedRealtime() - goStartedAt));
                reactionTimes.add(elapsed);
                stage = Stage.RESULT;
                status.setText(elapsed < 250 ? "LIGHTNING FAST · Excellent reaction." :
                        elapsed < 400 ? "GREAT REACTION · Keep the pace." :
                        elapsed < 600 ? "GOOD EFFORT · Try to be faster next round." :
                                "ROUND RECORDED · Focus and react a little faster.");
                scheduleContinue();
                break;
            case RESULT:
            case FALSE_START:
                break;
        }
        render();
    }

    private void beginRound() {
        if (reactionTimes.size() >= ROUNDS) {
            finishRun();
            return;
        }
        stage = Stage.WAIT;
        status.setText("Stay ready. Do not tap until the target turns green.");
        render();
        long delay = 900L + random.nextInt(1901);
        nextRound = () -> {
            if (stage != Stage.WAIT || completed) return;
            stage = Stage.GO;
            goStartedAt = SystemClock.elapsedRealtime();
            status.setText("GO · TAP THE TARGET AS FAST AS YOU CAN.");
            render();
        };
        handler.postDelayed(nextRound, delay);
    }

    private void scheduleContinue() {
        removeNextRound();
        nextRound = () -> {
            nextRound = null;
            if (reactionTimes.size() >= ROUNDS) finishRun();
            else beginRound();
        };
        handler.postDelayed(nextRound, 780L);
    }

    private void finishRun() {
        completed = true;
        stage = Stage.DONE;
        long average = averageReaction();
        int score = Math.max(0, 10000 - (int) average * 8 - falseStarts * 1200);
        boolean elite = average <= 425 && falseStarts == 0;
        if (score > bestScore) {
            bestScore = score;
            preferences.edit().putInt(BEST_KEY, bestScore).apply();
        }
        PrimeGameActivityLog.record(getContext(), "TAP RUSH REFLEX",
                "Five-round run completed",
                "Score " + score + " · Average " + average + " ms · " + falseStarts + " false start(s).");
        status.setText("FINAL SCORE " + score + " · AVERAGE " + average + " ms · "
                + falseStarts + " FALSE START(S) · " + (elite ? "ELITE REFLEXES!" : "TRAIN AND TRY AGAIN."));
        render();
    }

    private long averageReaction() {
        if (reactionTimes.isEmpty()) return 0L;
        long sum = 0L;
        for (Long value : reactionTimes) sum += value == null ? FALSE_START_MS : value;
        return sum / reactionTimes.size();
    }

    private void resetRoundState() {
        removeNextRound();
        reactionTimes.clear();
        falseStarts = 0;
        completed = false;
        stage = Stage.READY;
    }

    private void resetGame() {
        resetRoundState();
        status.setText("Test reset. Tap START TEST when ready.");
        render();
    }

    private void removeNextRound() {
        if (nextRound != null) {
            handler.removeCallbacks(nextRound);
            nextRound = null;
        }
    }

    private void render() {
        int finishedRounds = reactionTimes.size();
        int currentRound = Math.min(ROUNDS, finishedRounds + (stage == Stage.WAIT || stage == Stage.GO ? 1 : 0));
        roundLabel.setText("ROUND " + currentRound + " / " + ROUNDS
                + (stage == Stage.DONE ? "  ·  COMPLETE" : ""));
        averageValue.setText(finishedRounds == 0 ? "—" : averageReaction() + " ms");
        bestValue.setText(String.valueOf(bestScore));
        for (int i = 0; i < ROUNDS; i++) {
            TextView dot = roundDots[i];
            boolean done = i < finishedRounds;
            boolean active = i == finishedRounds && (stage == Stage.WAIT || stage == Stage.GO);
            dot.setBackground(PrimeGameUi.solid(getContext(),
                    done ? 0xFF1F936F : active ? 0xFF8A672D : 0xFF153B4B,
                    done ? 0xFFB1F3D9 : active ? GOLD : 0x667CA9B2, 30));
            dot.setTextColor(done || active ? Color.WHITE : 0xFFA6C8D1);
        }
        switch (stage) {
            case READY:
                setTarget("START TEST", "TAP TO BEGIN", 0xFF1D5570, 0xFF54D9C6);
                break;
            case WAIT:
                setTarget("WAIT FOR GREEN", "DO NOT TAP YET", 0xFF8A6029, GOLD);
                break;
            case GO:
                setTarget("TAP NOW!", "REACT IMMEDIATELY", 0xFF1A9B72, 0xFFB7FFE0);
                break;
            case RESULT:
                setTarget(reactionTimes.get(reactionTimes.size() - 1) + " ms", "ROUND RECORDED", 0xFF1D5570, 0xFF54D9C6);
                break;
            case FALSE_START:
                setTarget("FALSE START", "+1,500 ms PENALTY", 0xFF9D3A52, 0xFFFFC5CC);
                break;
            case DONE:
                setTarget("PLAY AGAIN", "FIVE ROUNDS COMPLETE", 0xFF1A5C54, GOLD);
                break;
        }
    }

    private void setTarget(String title, String subtitle, int start, int end) {
        target.setText(title + "\n" + subtitle);
        target.setBackground(PrimeGameUi.gradient(getContext(), start, PrimeGameUi.blend(start, end, .52f), end, 23));
        target.setContentDescription("Tap Rush Reflex. " + title + ". " + subtitle);
        if (stage == Stage.GO) {
            if (targetPulse == null) {
                targetPulse = ValueAnimator.ofFloat(1f, 1.024f);
                targetPulse.setDuration(430L);
                targetPulse.setRepeatCount(ValueAnimator.INFINITE);
                targetPulse.setRepeatMode(ValueAnimator.REVERSE);
                targetPulse.setInterpolator(new AccelerateDecelerateInterpolator());
                targetPulse.addUpdateListener(animator -> {
                    float scale = (float) animator.getAnimatedValue();
                    target.setScaleX(scale);
                    target.setScaleY(scale);
                });
            }
            if (!targetPulse.isStarted()) targetPulse.start();
        } else {
            if (targetPulse != null) targetPulse.cancel();
            target.setScaleX(1f);
            target.setScaleY(1f);
        }
    }

    @Override protected void onDetachedFromWindow() {
        removeNextRound();
        if (targetPulse != null) { targetPulse.cancel(); targetPulse = null; }
        target.setScaleX(1f);
        target.setScaleY(1f);
        super.onDetachedFromWindow();
    }
}
