package com.primetrade.official;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.RadialGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

/** Offline swipe-to-spell word game with curated levels and locally saved progress. */
public final class PrimeWordConnectGameView extends LinearLayout {
    private static final String PREFS = "prime_word_connect_v1";
    private static final String[][] PUZZLES = {
            {"PLANET", "PLANET,PLANE,PLANT,PANEL,PLATE,LEAN,LATE,TAPE,PET,TAN"},
            {"STREAM", "STREAM,MASTER,STEAM,TEARS,RATES,STARE,TEAM,MEAT,SEAT,EARS"},
            {"ORANGE", "ORANGE,ORGAN,RANGE,ANGER,GEAR,NEAR,EARN,RAGE,RAN,ORE,AGE"},
            {"FRIEND", "FRIEND,FINDER,FIRED,FIND,FINE,RIDE,FIRE,DINE,REND,RED,END"},
            {"MARKET", "MARKET,MAKER,TAKER,TAKE,MATE,RATE,TEAM,MEAT,MARK,TAME"},
            {"BRIGHT", "BRIGHT,RIGHT,BIRTH,GIRTH,BRIG,GRIT,GIRT,RIG,BIG,HIT"},
            {"CANDLE", "CANDLE,CLEAN,DANCE,LANCE,LEND,DEAL,LANE,LEAD,CANE,CLAD"},
            {"POCKET", "POCKET,POKE,POET,COKE,COPE,PET,COP,TOP,POT,OPT,TOE"},
            {"SILENT", "SILENT,LISTEN,ENLIST,TINSEL,LIST,LINT,LINE,LENT,TILE,SENT,NEST"},
            {"GARDEN", "GARDEN,DANGER,RANGE,GEAR,DARE,READ,DEAR,NEAR,EARN,RAGE,RAN"},
            {"CASTLE", "CASTLE,CAST,CASE,SALE,SEAL,LACE,SLATE,STALE,STEAL,TALES,SCALE,EAST"},
            {"TRIANGLE", "TRIANGLE,INTEGRAL,ALERT,ALTER,ANGLE,GIANT,TRAIN,LATER,GRAIN,REAL,RING"},
            {"PAINTER", "PAINTER,PAINT,PRINT,PINT,PINE,TIRE,TRIP,RATE,NEAR,PAIR,TAPER"},
            {"CHARGE", "CHARGE,REACH,GRACE,HEAR,CARE,RACE,ACRE,HARE,EACH,ARCH,RAG,EAR"},
            {"SPOKEN", "SPOKEN,SPOKE,POKE,OPEN,NOSE,PEON,POSE,ONES,KENO,PEN,SON"},
            {"CREDIT", "CREDIT,CIDER,RICED,RIDE,DICE,TIRE,RICE,DIRE,TIED,TIDE,RED"},
            {"FAMILY", "FAMILY,FILMY,MAIL,FAIL,FILM,FLAY,LAM,AIM,MAY,LAY,FLY"},
            {"SILVER", "SILVER,LIVER,RILES,RISE,LIVE,EVIL,VILE,SIRE,VISE,LIES,RIVE"},
            {"WINTER", "WINTER,WRITE,TWIN,WIRE,TIRE,WREN,WENT,RENT,TIER,WINE,RITE"},
            {"SQUARE", "SQUARE,SURE,USER,USE,RUSE,EARS,SEAR,SERA,RUES,EAR,ARE,SEA,RUE"}
    };

    static final class Engine {
        final int level;
        final String sourceLetters;
        final String[] words;
        final LinkedHashSet<String> found = new LinkedHashSet<>();
        final ArrayList<String> wheel = new ArrayList<>();
        int score;
        int hintsUsed;

        Engine(int level, int savedScore, String savedWords) {
            this.level = Math.max(1, Math.min(PUZZLES.length, level));
            sourceLetters = PUZZLES[this.level - 1][0];
            words = PUZZLES[this.level - 1][1].split(",");
            score = Math.max(0, savedScore);
            for (int i = 0; i < sourceLetters.length(); i++) wheel.add(String.valueOf(sourceLetters.charAt(i)));
            restoreFound(savedWords);
        }

        static int levelCount() { return PUZZLES.length; }

        static boolean isFormable(String letters, String word) {
            if (letters == null || word == null) return false;
            int[] counts = new int[26];
            for (char c : letters.toUpperCase(Locale.ROOT).toCharArray()) {
                if (c < 'A' || c > 'Z') return false;
                counts[c - 'A']++;
            }
            for (char c : word.toUpperCase(Locale.ROOT).toCharArray()) {
                if (c < 'A' || c > 'Z' || --counts[c - 'A'] < 0) return false;
            }
            return true;
        }

        String buildWord(List<Integer> letterIndexes) {
            if (letterIndexes == null || letterIndexes.isEmpty()) return "";
            boolean[] used = new boolean[wheel.size()];
            StringBuilder word = new StringBuilder(letterIndexes.size());
            for (int index : letterIndexes) {
                if (index < 0 || index >= wheel.size() || used[index]) return "";
                used[index] = true;
                word.append(wheel.get(index));
            }
            return word.toString();
        }

        boolean submit(String rawWord) {
            if (rawWord == null) return false;
            String word = rawWord.trim().toUpperCase(Locale.ROOT);
            if (word.length() < 2 || found.contains(word) || !isFormable(sourceLetters, word)) return false;
            boolean valid = false;
            for (String target : words) if (target.equals(word)) { valid = true; break; }
            if (!valid) return false;
            found.add(word);
            score += word.length() * word.length() * 10;
            return true;
        }

        String revealHint() {
            return revealHint(true);
        }

        String revealRewardedHint() {
            return revealHint(false);
        }

        private String revealHint(boolean chargePoints) {
            for (String word : words) {
                if (!found.contains(word)) {
                    found.add(word);
                    if (chargePoints) score = Math.max(0, score - 35);
                    hintsUsed++;
                    return word;
                }
            }
            return null;
        }

        String nextMissingWord() {
            for (String word : words) if (!found.contains(word)) return word;
            return null;
        }

        boolean isComplete() { return found.size() == words.length; }

        int foundCount() { return found.size(); }

        void shuffleWheel(long seed) {
            Collections.shuffle(wheel, new Random(seed));
        }

        String foundCsv() {
            StringBuilder out = new StringBuilder();
            for (String word : found) {
                if (out.length() > 0) out.append(',');
                out.append(word);
            }
            return out.toString();
        }

        private void restoreFound(String csv) {
            if (csv == null || csv.trim().isEmpty()) return;
            Set<String> allowed = new HashSet<>(Arrays.asList(words));
            for (String item : csv.split(",")) {
                String word = item.trim().toUpperCase(Locale.ROOT);
                if (allowed.contains(word)) found.add(word);
            }
        }
    }

    private final SharedPreferences preferences;
    private Engine engine;
    private final WordBoard wordBoard;
    private final LetterWheel wheelView;
    private final TextView levelValue, scoreValue, bestValue, status, currentWord, nextButton;
    private final TextView submitButton;
    private final PrimeGameViewport.Tracker viewportTracker;
    private final ArrayList<Integer> selectedLetters = new ArrayList<>();
    private int bestScore;
    private int loggedCompletionLevel = -1;
    private boolean wheelGesture;
    private boolean wheelSwipeGesture;

    public PrimeWordConnectGameView(Context context) {
        super(context);
        preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        int level = Math.max(1, Math.min(Engine.levelCount(), preferences.getInt("unlocked_level", 1)));
        engine = createEngine(level);
        bestScore = preferences.getInt("best_score", 0);
        setOrientation(VERTICAL);
        setPadding(PrimeGameUi.dp(context, 8), PrimeGameUi.dp(context, 8),
                PrimeGameUi.dp(context, 8), PrimeGameUi.dp(context, 16));
        setBackground(PrimeGameUi.gradient(context, 0xFF061B2A, 0xFF10414B, 0x3356D9C5, 18));

        addHero();
        LinearLayout stats = new LinearLayout(context);
        stats.setOrientation(HORIZONTAL);
        stats.setGravity(Gravity.CENTER);
        levelValue = PrimeGameUi.text(context, String.valueOf(engine.level), 19, Color.WHITE, true);
        scoreValue = PrimeGameUi.text(context, String.valueOf(engine.score), 19, Color.WHITE, true);
        bestValue = PrimeGameUi.text(context, String.valueOf(bestScore), 19, Color.WHITE, true);
        addStat(stats, "LEVEL", levelValue, PrimeGameUi.GOLD);
        addStat(stats, "SCORE", scoreValue, 0xFF4AC7F4);
        addStat(stats, "BEST", bestValue, 0xFF45D7A4);
        LayoutParams statLp = new LayoutParams(-1, PrimeGameUi.dp(context, 74));
        statLp.topMargin = PrimeGameUi.dp(context, 10);
        addView(stats, statLp);

        status = PrimeGameUi.text(context, "TAP LETTERS TO BUILD A WORD", 9,
                0xFFD6E8F2, true);
        status.setGravity(Gravity.CENTER);
        status.setPadding(PrimeGameUi.dp(context, 7), PrimeGameUi.dp(context, 8),
                PrimeGameUi.dp(context, 7), PrimeGameUi.dp(context, 8));
        status.setBackground(PrimeGameUi.gradient(context, 0xFF14534F, 0xFF0B2F43, 0x8872EBD2, 12));
        status.setElevation(PrimeGameUi.dp(context, 2));
        LayoutParams statusLp = new LayoutParams(-1, -2);
        statusLp.topMargin = PrimeGameUi.dp(context, 10);
        addView(status, statusLp);

        TextView boardCaption = PrimeGameUi.text(context, "FIND THESE WORDS  ·  EACH DOT IS ONE MISSING LETTER",
                8, PrimeGameUi.GOLD, true);
        boardCaption.setGravity(Gravity.CENTER);
        boardCaption.setLetterSpacing(.06f);
        boardCaption.setBackground(PrimeGameUi.solid(context, 0xFF0E3545, 0x6671D9D0, 9));
        LayoutParams boardCaptionLp = new LayoutParams(-1, PrimeGameUi.dp(context, 25));
        boardCaptionLp.topMargin = PrimeGameUi.dp(context, 4);
        addView(boardCaption, boardCaptionLp);

        wordBoard = new WordBoard(context);
        wordBoard.setContentDescription("Word Connect word board. Each hidden word is shown as dots. Find words by tapping letters or swiping.");
        LayoutParams wordLp = new LayoutParams(-1, PrimeGameUi.dp(context, 238));
        wordLp.topMargin = PrimeGameUi.dp(context, 7);
        addView(wordBoard, wordLp);

        currentWord = PrimeGameUi.text(context, "YOUR WORD", 17, Color.WHITE, true);
        currentWord.setGravity(Gravity.CENTER);
        currentWord.setBackground(PrimeGameUi.gradient(context, 0xFF1E897A, 0xFF10445A, 0xAA72F2D5, 13));
        currentWord.setElevation(PrimeGameUi.dp(context, 3));
        currentWord.setLetterSpacing(.12f);
        LayoutParams wordNowLp = new LayoutParams(-1, PrimeGameUi.dp(context, 42));
        wordNowLp.topMargin = PrimeGameUi.dp(context, 6);
        addView(currentWord, wordNowLp);

        wheelView = new LetterWheel(context);
        wheelView.setContentDescription("Letter buttons. Tap letters one by one, then press Submit Word. Or swipe across letters to submit a word.");
        LayoutParams wheelLp = new LayoutParams(-1, PrimeGameUi.dp(context, 246));
        wheelLp.topMargin = PrimeGameUi.dp(context, 4);
        addView(wheelView, wheelLp);

        LinearLayout inputControls = new LinearLayout(context);
        inputControls.setOrientation(HORIZONTAL);
        TextView backspace = PrimeGameUi.button(context, "⌫  DELETE", 0xFFFFE2B8, 0xFF553916, this::backspace);
        TextView clear = PrimeGameUi.button(context, "CLEAR", 0xFFEEF5FA, 0xFF1B405A, this::clearWord);
        submitButton = PrimeGameUi.button(context, "✓  SUBMIT WORD", 0xFF1FC99A, Color.WHITE, this::submitWord);
        addControl(inputControls, backspace);
        addControl(inputControls, clear);
        addControl(inputControls, submitButton);
        LayoutParams inputControlsLp = new LayoutParams(-1, -2);
        inputControlsLp.topMargin = PrimeGameUi.dp(context, 8);
        addView(inputControls, inputControlsLp);

        TextView rewardedHint = PrimeGameUi.button(context, "▶  WATCH VIDEO · FREE HINT",
                0xFF246B68, 0xFFE8FFF9, null);
        rewardedHint.setContentDescription("Watch an optional rewarded video to reveal one free word without losing points.");
        rewardedHint.setOnClickListener(v -> rewardedHint());
        rewardedHint.setVisibility(!BuildConfig.PT_ADS_ENABLED
                || BuildConfig.PT_REWARDED_AD_UNIT_ID.isEmpty()
                ? View.GONE : View.VISIBLE);
        LayoutParams rewardedLp = new LayoutParams(-1, PrimeGameUi.dp(context, 38));
        rewardedLp.topMargin = PrimeGameUi.dp(context, 6);
        addView(rewardedHint, rewardedLp);

        LinearLayout controls = new LinearLayout(context);
        controls.setOrientation(HORIZONTAL);
        TextView shuffle = PrimeGameUi.button(context, "⤨  SHUFFLE", 0xFFEEF5FA, 0xFF1B405A, this::shuffle);
        TextView hint = PrimeGameUi.button(context, "✦  HINT −35", 0xFFFFD477, 0xFF4D3816, this::hint);
        nextButton = PrimeGameUi.button(context, "NEXT  →", 0xFF5C79FF, Color.WHITE, this::nextLevel);
        addControl(controls, shuffle);
        addControl(controls, hint);
        addControl(controls, nextButton);
        LayoutParams controlsLp = new LayoutParams(-1, -2);
        controlsLp.topMargin = PrimeGameUi.dp(context, 7);
        addView(controls, controlsLp);

        TextView foot = PrimeGameUi.text(context,
                "20 OFFLINE PUZZLES  ·  FIND EVERY WORD  ·  SAVE YOUR PROGRESS",
                8, 0xFFBBD0DD, true);
        foot.setGravity(Gravity.CENTER);
        LayoutParams footLp = new LayoutParams(-1, -2);
        footLp.topMargin = PrimeGameUi.dp(context, 10);
        addView(foot, footLp);
        updateUi("FIND THE HIDDEN WORDS");
        viewportTracker = new PrimeGameViewport.Tracker(this, this::applyResponsiveLayout);
    }

    private void applyResponsiveLayout() {
        int widthDp = PrimeGameViewport.widthDp(this);
        int heightDp = PrimeGameViewport.heightDp(this);
        boolean compact = heightDp < 740 || widthDp < 360;
        int available = Math.max(170, heightDp - 420);
        int clueHeight = PrimeGameViewport.clamp(Math.round(available * .50f), 150, 238);
        int wheelHeight = PrimeGameViewport.clamp(Math.round(available * .52f), 156, 246);
        LayoutParams statsLp = (LayoutParams) getChildAt(1).getLayoutParams();
        statsLp.height = PrimeGameUi.dp(getContext(), compact ? 62 : 74);
        getChildAt(1).setLayoutParams(statsLp);
        LayoutParams clueLp = (LayoutParams) wordBoard.getLayoutParams();
        clueLp.height = PrimeGameUi.dp(getContext(), Math.min(clueHeight, Math.max(150, widthDp - 92)));
        wordBoard.setLayoutParams(clueLp);
        LayoutParams wheelLp = (LayoutParams) wheelView.getLayoutParams();
        wheelLp.height = PrimeGameUi.dp(getContext(), Math.min(wheelHeight, Math.max(156, widthDp - 60)));
        wheelView.setLayoutParams(wheelLp);
        setPadding(PrimeGameUi.dp(getContext(), 7), PrimeGameUi.dp(getContext(), compact ? 5 : 8),
                PrimeGameUi.dp(getContext(), 7), PrimeGameUi.dp(getContext(), compact ? 8 : 14));
        View footer = getChildAt(getChildCount() - 1);
        if (footer != null) footer.setVisibility(heightDp < 760 ? View.GONE : View.VISIBLE);
    }

    private Engine createEngine(int level) {
        return new Engine(level, preferences.getInt("total_score", 0),
                preferences.getString("found_level_" + level, ""));
    }

    private void addHero() {
        Context context = getContext();
        LinearLayout hero = PrimeGameUi.panel(context, 0xFF114B53, 0xFF0A2439, 0x9970E9D2, 18);
        hero.setOrientation(HORIZONTAL);
        hero.setGravity(Gravity.CENTER_VERTICAL);
        PrimeGameHeroArt art = new PrimeGameHeroArt(context, "word", 0xFF45E8C2, 0xFF76C9FF);
        LayoutParams artLp = new LayoutParams(PrimeGameUi.dp(context, 78), PrimeGameUi.dp(context, 78));
        artLp.rightMargin = PrimeGameUi.dp(context, 12);
        hero.addView(art, artLp);
        LinearLayout copy = new LinearLayout(context);
        copy.setOrientation(VERTICAL);
        TextView kicker = PrimeGameUi.text(context, "PRIME ARCADE  /  03 · WORD LAB", 8,
                0xFF9DFFE8, true);
        kicker.setLetterSpacing(.10f);
        TextView title = PrimeGameUi.text(context, "WORD CONNECT", 23, Color.WHITE, true);
        title.setTypeface(android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD));
        TextView sub = PrimeGameUi.text(context, "Tap letters or trace a path. Discover every word.",
                9, 0xFFD7F2ED, false);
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

    private void shuffle() {
        engine.shuffleWheel(System.nanoTime());
        selectedLetters.clear();
        wheelGesture = false;
        wheelSwipeGesture = false;
        currentWord.setText("TAP LETTERS BELOW");
        wheelView.invalidate();
        updateUi("LETTERS SHUFFLED · BUILD A NEW WORD");
    }

    private void backspace() {
        if (!selectedLetters.isEmpty()) selectedLetters.remove(selectedLetters.size() - 1);
        currentWord.setText(selectedLetters.isEmpty() ? "TAP LETTERS BELOW" : selectedWord());
        wheelView.invalidate();
        updateUi("LAST LETTER REMOVED");
    }

    private void clearWord() {
        selectedLetters.clear();
        wheelGesture = false;
        wheelSwipeGesture = false;
        currentWord.setText("TAP LETTERS BELOW");
        wheelView.invalidate();
        updateUi("WORD CLEARED · START AGAIN");
    }

    private void submitWord() {
        String value = selectedWord();
        if (value.isEmpty()) {
            updateUi("TAP THE LETTER BUTTONS TO BUILD A WORD");
            return;
        }
        acceptWord(value);
    }

    private void hint() {
        String word = engine.revealHint();
        if (word == null) updateUi("ALL WORDS FOUND · READY FOR THE NEXT LEVEL");
        else {
            saveProgress();
            updateUi("HINT REVEALED: " + word + " · −35 POINTS");
            PrimeGameUi.haptic(this, android.view.HapticFeedbackConstants.CONFIRM);
        }
    }

    private void rewardedHint() {
        if (!(getContext() instanceof android.app.Activity)) return;
        boolean shown = PrimeTradeAds.showRewardedGameAd((android.app.Activity) getContext(), () -> {
            String word = engine.revealRewardedHint();
            if (word == null) updateUi("ALL WORDS FOUND · READY FOR THE NEXT LEVEL");
            else {
                saveProgress();
                updateUi("REWARDED HINT UNLOCKED: " + word + " · NO POINTS DEDUCTED");
                PrimeGameUi.haptic(this, android.view.HapticFeedbackConstants.CONFIRM);
                wheelView.invalidate();
                wordBoard.invalidate();
            }
        });
        if (!shown) updateUi("REWARDED VIDEO NOT READY · USE THE STANDARD HINT");
    }

    private void nextLevel() {
        if (!engine.isComplete()) {
            Toast.makeText(getContext(), "Find the remaining words first.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (engine.level >= Engine.levelCount()) {
            currentWord.setText("ALL 20 LEVELS COMPLETE");
            updateUi("WORD CONNECT CAMPAIGN COMPLETE · WELL PLAYED!");
            nextButton.setEnabled(false);
            return;
        }
        Runnable advance = () -> {
            int next = engine.level + 1;
            preferences.edit()
                    .putInt("unlocked_level", Math.max(next, preferences.getInt("unlocked_level", 1)))
                    .putInt("total_score", engine.score)
                    .apply();
            engine = createEngine(next);
            selectedLetters.clear();
            wheelGesture = false;
            wheelSwipeGesture = false;
            currentWord.setText("TAP LETTERS BELOW");
            wheelView.invalidate();
            updateUi("LEVEL " + next + " · NEW LETTER CHALLENGE");
        };
        if (getContext() instanceof android.app.Activity
                && PrimeTradeAds.showGameInterstitial((android.app.Activity) getContext(), advance)) return;
        advance.run();
    }

    private void acceptWord(String value) {
        if (value.isEmpty()) return;
        if (engine.submit(value)) {
            PrimeGameUi.haptic(this, android.view.HapticFeedbackConstants.CONFIRM);
            selectedLetters.clear();
            wheelGesture = false;
            wheelSwipeGesture = false;
            currentWord.setText("✓  " + value);
            saveProgress();
            updateUi(engine.isComplete() ? "LEVEL COMPLETE · ALL WORDS FOUND!" : "GREAT WORD · FIND THE NEXT ONE");
        } else {
            selectedLetters.clear();
            wheelGesture = false;
            currentWord.setText("NOT A WORD · TRY AGAIN");
            wheelView.invalidate();
            updateUi("NOT IN THIS PUZZLE · KEEP TRYING");
        }
    }

    private void saveProgress() {
        String current = "found_level_" + engine.level;
        preferences.edit()
                .putString(current, engine.foundCsv())
                .putInt("total_score", engine.score)
                .putInt("best_score", Math.max(bestScore, engine.score))
                .apply();
    }

    private void updateUi(String message) {
        bestScore = Math.max(bestScore, engine.score);
        preferences.edit().putInt("best_score", bestScore).apply();
        levelValue.setText(String.valueOf(engine.level));
        scoreValue.setText(String.valueOf(engine.score));
        bestValue.setText(String.valueOf(bestScore));
        if(engine.isComplete()&&loggedCompletionLevel!=engine.level){
            loggedCompletionLevel=engine.level;
            PrimeGameActivityLog.record(getContext(),"WORD CONNECT","Level "+engine.level+" completed",
                    engine.words.length+" words found · "+engine.score+" points");
        }
        status.setText(engine.isComplete() ? "✓  LEVEL " + engine.level + " COMPLETE · " + engine.words.length + " / " + engine.words.length : message);
        nextButton.setEnabled(engine.isComplete() && engine.level < Engine.levelCount());
        nextButton.setText(engine.level >= Engine.levelCount() ? "DONE ★" : "NEXT →");
        nextButton.setAlpha(engine.isComplete() && engine.level < Engine.levelCount() ? 1f : .42f);
        submitButton.setAlpha(selectedLetters.isEmpty() ? .52f : 1f);
        wordBoard.invalidate();
        wheelView.invalidate();
    }

    private String selectedWord() {
        return engine.buildWord(selectedLetters);
    }

    private void touchLetter(int index) {
        if (index < 0 || index >= engine.wheel.size()) return;
        if (!selectedLetters.contains(index)) {
            selectedLetters.add(index);
            PrimeGameUi.haptic(this, android.view.HapticFeedbackConstants.KEYBOARD_TAP);
            currentWord.setText(selectedWord());
            wheelView.invalidate();
            updateUi("WORD IN PROGRESS · " + selectedLetters.size() + " LETTERS");
        }
    }

    private final class WordBoard extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private android.animation.ValueAnimator ambientAnimator;

        WordBoard(Context context) { super(context); }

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
            float phase = PrimeArcadeCanvas.phase();
            PrimeArcadeCanvas.backdrop(canvas, paint, getWidth(), getHeight(),
                    0xFF09182B, 0xFF123C51, 0xFF35DDBB, 0xFF62B8FF, phase);
            float pad = PrimeGameUi.dp(getContext(), 7);
            rect.set(pad, pad, getWidth() - pad, getHeight() - pad);
            PrimeArcadeCanvas.woodFrame(canvas,paint,rect,PrimeGameUi.dp(getContext(),14),
                    getResources().getDisplayMetrics().density,PrimeArcadeCanvas.phase());
            int columns = 2;
            int rows = (engine.words.length + 1) / 2;
            float colWidth = (getWidth() - pad * 3) / 2f;
            float rowHeight = (getHeight() - pad * 2) / (float) Math.max(1, rows);
            for (int i = 0; i < engine.words.length; i++) {
                String word = engine.words[i];
                boolean found = engine.found.contains(word);
                int row = i / columns;
                int col = i % columns;
                float x = pad * 2 + col * colWidth;
                float y = pad + row * rowHeight;
                float tileWidth = colWidth - pad * .55f;
                float tileH = Math.min(PrimeGameUi.dp(getContext(), 30), rowHeight - pad * .3f);
                rect.set(x, y + (rowHeight - tileH) / 2, x + tileWidth, y + (rowHeight + tileH) / 2);
                paint.setStyle(Paint.Style.FILL);
                paint.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
                        found ? 0xFF2CCFA0 : 0xFF2D6A89,
                        found ? 0xFF105B55 : 0xFF173A58, Shader.TileMode.CLAMP));
                canvas.drawRoundRect(rect, PrimeGameUi.dp(getContext(), 7), PrimeGameUi.dp(getContext(), 7), paint);
                paint.setShader(null);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(PrimeGameUi.dp(getContext(), .8f));
                paint.setColor(found ? 0xAA9FFFF0 : 0x557DCDF0);
                canvas.drawRoundRect(rect, PrimeGameUi.dp(getContext(), 7), PrimeGameUi.dp(getContext(), 7), paint);
                paint.setStyle(Paint.Style.FILL);

                float gap = PrimeGameUi.dp(getContext(), 2);
                float box = Math.min(PrimeGameUi.dp(getContext(), 16),
                        (tileWidth - PrimeGameUi.dp(getContext(), 10) - gap * (word.length() - 1)) / word.length());
                float fullW = word.length() * box + (word.length() - 1) * gap;
                float startX = x + (tileWidth - fullW) / 2;
                for (int k = 0; k < word.length(); k++) {
                    float bx = startX + k * (box + gap);
                    rect.set(bx, y + (rowHeight - box) / 2, bx + box,
                            y + (rowHeight + box) / 2);
                    paint.setColor(found ? 0xFF2BC99A : 0xFF2A5876);
                    canvas.drawRoundRect(rect, PrimeGameUi.dp(getContext(), 3), PrimeGameUi.dp(getContext(), 3), paint);
                    paint.setColor(found ? Color.WHITE : 0xFFBBD1E0);
                    paint.setTextAlign(Paint.Align.CENTER);
                    paint.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD));
                    paint.setTextSize(Math.max(PrimeGameUi.dp(getContext(), 8), box * .67f));
                    String letter = found ? String.valueOf(word.charAt(k)) : "•";
                    canvas.drawText(letter, bx + box / 2, rect.centerY() + box * .23f, paint);
                }
            }
            rect.set(pad, pad, getWidth() - pad, getHeight() - pad);
            PrimeArcadeCanvas.neonFrame(canvas, paint, rect, PrimeGameUi.dp(getContext(), 14),
                    0xFF43E5C4, 0xFF72C8FF, phase);
        }
    }

    private final class LetterWheel extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final ArrayList<float[]> centers = new ArrayList<>();
        private android.animation.ValueAnimator ambientAnimator;

        LetterWheel(Context context) {
            super(context);
            setFocusable(true);
            setClickable(true);
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (ambientAnimator == null) ambientAnimator = PrimeArcadeCanvas.startAmbient(this);
        }

        @Override protected void onDetachedFromWindow() {
            if (ambientAnimator != null) { ambientAnimator.cancel(); ambientAnimator = null; }
            super.onDetachedFromWindow();
        }

        private float tokenSize() {
            return Math.min(PrimeGameUi.dp(getContext(), 50), getWidth() * .145f);
        }

        private void calculateCenters() {
            centers.clear();
            int count = engine.wheel.size();
            float centerX = getWidth() / 2f;
            float centerY = getHeight() / 2f;
            float radius = Math.min(getWidth() * .33f, getHeight() * .34f);
            radius = Math.max(PrimeGameUi.dp(getContext(), 62), radius);
            for (int i = 0; i < count; i++) {
                double angle = -Math.PI / 2 + (Math.PI * 2 * i / count);
                centers.add(new float[]{centerX + (float) Math.cos(angle) * radius,
                        centerY + (float) Math.sin(angle) * radius});
            }
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float phase = PrimeArcadeCanvas.phase();
            PrimeArcadeCanvas.backdrop(canvas, paint, getWidth(), getHeight(),
                    0xFF071A2A, 0xFF103D50, 0xFF20D9B6, 0xFF63B7FF, phase);
            calculateCenters();
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            float radius = Math.min(getWidth() * .33f, getHeight() * .34f);
            radius = Math.max(PrimeGameUi.dp(getContext(), 62), radius);
            PrimeArcadeCanvas.orbit(canvas, paint, cx, cy, radius * 1.12f,
                    0xFF45E8C2, 0xFF8BCFFF, phase);
            paint.setShader(new android.graphics.RadialGradient(cx, cy, radius * 1.6f,
                    new int[]{0x5526BBA8, 0x1120B4AC, 0x0010A0A0}, null, Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, radius * 1.6f, paint);
            paint.setShader(null);

            // Connected letter trail is drawn before the glossy letter tokens.
            if (selectedLetters.size() > 1) {
                Path path = new Path();
                for (int i = 0; i < selectedLetters.size(); i++) {
                    float[] point = centers.get(selectedLetters.get(i));
                    if (i == 0) path.moveTo(point[0], point[1]);
                    else path.lineTo(point[0], point[1]);
                }
                if (pointerActive) path.lineTo(pointerX, pointerY);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeJoin(Paint.Join.ROUND);
                paint.setStrokeWidth(PrimeGameUi.dp(getContext(), 15));
                paint.setColor(0x334AE2C1);
                canvas.drawPath(path, paint);
                paint.setStrokeWidth(PrimeGameUi.dp(getContext(), 8));
                paint.setColor(0xAA38E7C2);
                canvas.drawPath(path, paint);
                paint.setStrokeWidth(PrimeGameUi.dp(getContext(), 3));
                paint.setColor(0xFFE4FFF8);
                canvas.drawPath(path, paint);
                paint.setStyle(Paint.Style.FILL);
            }

            float token = tokenSize();
            for (int i = 0; i < centers.size(); i++) {
                float x = centers.get(i)[0], y = centers.get(i)[1];
                boolean selected = selectedLetters.contains(i);
                if (selected) {
                    float halo = token * (.73f + .06f * (float) Math.sin(phase * 6.28318f + i));
                    PrimeArcadeCanvas.glow(canvas, paint, x, y, halo,
                            0xFF42F2C9, 100);
                    paint.setColor(0x553EE7C4);
                    canvas.drawCircle(x, y, token * .72f, paint);
                } else {
                    PrimeArcadeCanvas.glow(canvas, paint, x, y, token * .62f, 0xFF66BFFF, 24);
                }
                rect.set(x - token / 2, y - token / 2, x + token / 2, y + token / 2);
                float coinRadius=token*.48f;
                paint.setColor(0x7720170B);
                canvas.drawOval(x-coinRadius,y-coinRadius+PrimeGameUi.dp(getContext(),3),
                        x+coinRadius,y+coinRadius+PrimeGameUi.dp(getContext(),3),paint);
                paint.setShader(new RadialGradient(x-coinRadius*.32f,y-coinRadius*.42f,
                        coinRadius*1.8f,
                        selected?new int[]{0xFFFFFFF0,0xFFD4AC56,0xFF80501C}
                                :new int[]{0xFFFFFBE7,0xFFE9CF8B,0xFF9B672B},
                        null,Shader.TileMode.CLAMP));
                canvas.drawCircle(x,y,coinRadius,paint);paint.setShader(null);
                paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(PrimeGameUi.dp(getContext(),1.5f));
                paint.setColor(selected?0xFFFFF0B5:0xFFD8B46E);canvas.drawCircle(x,y,coinRadius*.94f,paint);
                paint.setStrokeWidth(PrimeGameUi.dp(getContext(),.7f));
                paint.setColor(0x99FFFFFF);canvas.drawCircle(x,y,coinRadius*.80f,paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setShader(new LinearGradient(x-coinRadius*.7f,y-coinRadius*.7f,
                        x+coinRadius*.25f,y,
                        new int[]{0x88FFFFFF,0x22FFFFFF,0x00FFFFFF},null,Shader.TileMode.CLAMP));
                canvas.drawOval(x-coinRadius*.58f,y-coinRadius*.72f,
                        x+coinRadius*.10f,y-coinRadius*.34f,paint);paint.setShader(null);
                paint.setColor(selected ? 0xFF083D37 : 0xFF24415A);
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD));
                paint.setTextSize(token * .45f);
                canvas.drawText(engine.wheel.get(i), x, y + token * .16f, paint);
            }
            paint.setColor(0xFFB8D2E1);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD));
            paint.setTextSize(PrimeGameUi.dp(getContext(), 8));
            canvas.drawText("TAP LETTERS  ·  OR SWIPE TO CONNECT", cx,
                    cy + PrimeGameUi.dp(getContext(), 5), paint);
        }

        private float gestureStartX, gestureStartY, lastTouchX, lastTouchY;
        private float pointerX, pointerY;
        private int downLetter = -1;
        private boolean pointerActive;

        private int hitLetter(float x, float y) {
            if (centers.size() != engine.wheel.size()) calculateCenters();
            float hit = Math.max(PrimeGameUi.dp(getContext(), 30), tokenSize() * .62f);
            int bestIndex = -1;
            float bestDistance = hit * hit;
            for (int i = 0; i < centers.size(); i++) {
                float dx = centers.get(i)[0] - x;
                float dy = centers.get(i)[1] - y;
                float distance = dx * dx + dy * dy;
                if (distance <= bestDistance) {
                    bestDistance = distance;
                    bestIndex = i;
                }
            }
            return bestIndex;
        }

        private void addLettersAlongSegment(float x1, float y1, float x2, float y2) {
            if (centers.size() != engine.wheel.size()) calculateCenters();
            float dx = x2 - x1;
            float dy = y2 - y1;
            float lengthSquared = dx * dx + dy * dy;
            if (lengthSquared < 1f) return;
            float hit = Math.max(PrimeGameUi.dp(getContext(), 30), tokenSize() * .62f);
            float hitSquared = hit * hit;
            float[] progress = new float[centers.size()];
            ArrayList<Integer> crossed = new ArrayList<>();
            for (int i = 0; i < centers.size(); i++) {
                if (selectedLetters.contains(i)) continue;
                float[] point = centers.get(i);
                float t = ((point[0] - x1) * dx + (point[1] - y1) * dy) / lengthSquared;
                t = Math.max(0f, Math.min(1f, t));
                float nearestX = x1 + t * dx;
                float nearestY = y1 + t * dy;
                float px = point[0] - nearestX;
                float py = point[1] - nearestY;
                if (px * px + py * py <= hitSquared) {
                    progress[i] = t;
                    crossed.add(i);
                }
            }
            Collections.sort(crossed, (a, b) -> Float.compare(progress[a], progress[b]));
            for (int index : crossed) touchLetter(index);
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (engine.isComplete()) return true;
            int action = event.getActionMasked();
            float x = event.getX();
            float y = event.getY();

            if (action == MotionEvent.ACTION_DOWN) {
                calculateCenters();
                wheelGesture = true;
                wheelSwipeGesture = false;
                gestureStartX = lastTouchX = x;
                gestureStartY = lastTouchY = y;
                pointerX = x;
                pointerY = y;
                pointerActive = false;
                downLetter = hitLetter(x, y);
                if (downLetter >= 0) touchLetter(downLetter);
                android.view.ViewParent parent = getParent();
                if (parent != null) parent.requestDisallowInterceptTouchEvent(true);
                invalidate();
                return true;
            }

            if (action == MotionEvent.ACTION_MOVE && wheelGesture) {
                float fromStartX = x - gestureStartX;
                float fromStartY = y - gestureStartY;
                float slop = android.view.ViewConfiguration.get(getContext()).getScaledTouchSlop();
                if (!wheelSwipeGesture && fromStartX * fromStartX + fromStartY * fromStartY > slop * slop) {
                    wheelSwipeGesture = true;
                }
                if (wheelSwipeGesture) {
                    addLettersAlongSegment(lastTouchX, lastTouchY, x, y);
                    pointerX = x;
                    pointerY = y;
                    pointerActive = true;
                    invalidate();
                }
                lastTouchX = x;
                lastTouchY = y;
                return true;
            }

            if (action == MotionEvent.ACTION_UP && wheelGesture) {
                if (wheelSwipeGesture) addLettersAlongSegment(lastTouchX, lastTouchY, x, y);
                boolean wasSwipe = wheelSwipeGesture;
                wheelGesture = false;
                wheelSwipeGesture = false;
                pointerActive = false;
                android.view.ViewParent parent = getParent();
                if (parent != null) parent.requestDisallowInterceptTouchEvent(false);
                if (wasSwipe) {
                    acceptWord(selectedWord());
                } else if (downLetter >= 0) {
                    updateUi("LETTER ADDED · TAP MORE LETTERS, THEN SUBMIT");
                }
                invalidate();
                return true;
            }

            if (action == MotionEvent.ACTION_CANCEL) {
                wheelGesture = false;
                wheelSwipeGesture = false;
                pointerActive = false;
                android.view.ViewParent parent = getParent();
                if (parent != null) parent.requestDisallowInterceptTouchEvent(false);
                invalidate();
                return true;
            }
            return true;
        }
    }
}
