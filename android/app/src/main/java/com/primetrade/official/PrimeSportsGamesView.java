package com.primetrade.official;

import android.content.Context;
import android.content.ClipData;
import android.content.ClipboardManager;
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
import android.text.InputFilter;
import android.view.MotionEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Locale;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.Random;

/**
 * Native sports arcade titles: Snooker Pro and Car Racing Pro.
 * The games are self-contained Canvas experiences, keep offline progress, and
 * feed verified results through the host's active Game Zone session.
 */
final class PrimeSportsGamesView extends LinearLayout {
    interface ResultListener {
        void onResult(String gameCode, String gameTitle, int score,
                      int levelReached, int unlockedTo, boolean won);
    }

    private static final String PREFS = "pt_expanded_game_progress_v1";
    private static final int NAVY = 0xFF0A1E32;
    private static final int GOLD = 0xFFE7C47E;
    private static final int SKY = 0xFF79DDF4;

    private final Context appContext;
    private final String gameCode;
    private final ResultListener resultListener;
    private final NativeWorkspaceView.RemoteAction remoteAction;
    private final SharedPreferences preferences;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private final ArenaCanvas arena;
    private final TextView levelValue, scoreValue, bestValue, tierValue, message;
    private final TextView primaryAction;
    private TextView challengeStatus, challengeChatFeed;
    private EditText challengeCodeInput, challengeChatInput;
    private TextView createChallengeButton, joinChallengeButton, sendChallengeButton, cancelChallengeButton;
    private final ArrayList<JSONObject> challengeMessages = new ArrayList<>();
    private JSONObject challengeMatch;
    private String challengeMatchId = "";
    private int lastChallengeChatId = 0;
    private boolean challengeBusy, challengeChatBusy, challengeScoreSubmitted, challengeScoreSubmitting;
    private boolean challengeRoundFinished;
    private int lastFinishedScore, lastFinishedLevel = 1;
    private final Runnable challengePoll = new Runnable() {
        @Override public void run() {
            if (destroyed || challengeMatchId.isEmpty() || remoteAction == null) return;
            refreshChallengeMatch();
        }
    };
    private SeekBar powerBar, sideSpinBar, followSpinBar;
    private TextView powerLabel, aimReadout, sideSpinLabel, followSpinLabel;
    private float cueSideSpin = 0f, cueFollowSpin = 0f;
    private int selectedTargetBallIndex = -1;
    private int selectedPocketIndex = -1;
    private boolean assistedAim;
    private float manualAimDistance;
    private AimSolution aimSolution;
    private static final float[][] SNOOKER_POCKETS = {
            {54f,58f},{450f,58f},{846f,58f},{54f,442f},{450f,442f},{846f,442f}
    };
    private int level, unlocked, best, score;
    private boolean finished, paused, moving;
    private boolean destroyed;
    private boolean stageWon;
    private float power = .68f;
    private float aimAngle = 0f;
    private int potted, shots, fouls, lives, coins, lane;
    private float distance, boost = 100f, roadOffset, spawnTimer, hitCooldown;
    private float cueX = 210f, cueY = 250f;
    private final ArrayList<Ball> balls = new ArrayList<>();
    private final ArrayList<SnookerPocketAnimation> pocketAnimations = new ArrayList<>();
    private final ArrayList<RoadObject> roadObjects = new ArrayList<>();
    private String assignedGroup = null;
    private long lastFrameAt;
    private final PrimeSnookerPhysicsEngine snookerPhysics = new PrimeSnookerPhysicsEngine();
    private float snookerRenderAlpha = 1f;

    private final Runnable frame = new Runnable() {
        @Override public void run() {
            if (destroyed || paused || (finished && pocketAnimations.isEmpty())
                    || (!moving && "snooker".equals(gameCode) && pocketAnimations.isEmpty())) return;
            if ("snooker".equals(gameCode)) {
                if (!finished && moving) updateSnooker();
            } else if (!finished) updateRace();
            arena.invalidate();
            if (!pocketAnimations.isEmpty() || (!finished && (moving || "racing".equals(gameCode)))) {
                handler.postDelayed(this, gameplayFrameIntervalMs());
            }
        }
    };

    PrimeSportsGamesView(Context context, String code, ResultListener listener, NativeWorkspaceView.RemoteAction remote) {
        super(context);
        if (!"snooker".equals(code) && !"racing".equals(code)) {
            throw new IllegalArgumentException("Unknown PRIME TRADE sports game: " + code);
        }
        appContext = context.getApplicationContext();
        gameCode = code;
        resultListener = listener;
        remoteAction = remote;
        preferences = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        level = clamp(preferences.getInt(code + "_level", 1), 1, maxLevel());
        unlocked = clamp(preferences.getInt(code + "_unlocked", level), 1, maxLevel());
        level = Math.max(level, unlocked);
        best = Math.max(0, preferences.getInt(code + "_best", 0));

        setOrientation(VERTICAL);
        setPadding(dp(3), dp(4), dp(3), dp(12));
        setBackground(PrimeGameUi.gradient(context, 0xFFF3F7FA, 0xFFE7EFF5, 0xFFD4E2EA, 18));

        LinearLayout hero = PrimeGameUi.panel(context, 0xFF0A2438, 0xFF102F49, 0xFFB68A4E, 18);
        hero.setPadding(dp(15), dp(14), dp(15), dp(13));
        TextView kicker = PrimeGameUi.text(context, "PRIME TRADE  /  ULTRA SPORTS ARENA", 8, 0xFF8FE5EA, true);
        kicker.setLetterSpacing(.14f);
        hero.addView(kicker);
        TextView title = PrimeGameUi.text(context, gameTitle(), 21, Color.WHITE, true);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(-1, -2);
        titleLp.topMargin = dp(5);
        hero.addView(title, titleLp);
        TextView subtitle = PrimeGameUi.text(context, gameDescription(), 10, 0xFFD5E6F0, false);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(-1, -2);
        subLp.topMargin = dp(5);
        hero.addView(subtitle, subLp);
        addView(hero, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout stats = new LinearLayout(context);
        stats.setOrientation(HORIZONTAL);
        stats.setWeightSum(3f);
        levelValue = PrimeGameUi.text(context, "", 18, Color.WHITE, true);
        scoreValue = PrimeGameUi.text(context, "", 18, Color.WHITE, true);
        bestValue = PrimeGameUi.text(context, "", 18, Color.WHITE, true);
        addStat(stats, "LEVEL", levelValue, GOLD);
        addStat(stats, "SCORE", scoreValue, SKY);
        addStat(stats, "BEST", bestValue, 0xFF78D8B2);
        LinearLayout.LayoutParams statsLp = new LinearLayout.LayoutParams(-1, -2);
        statsLp.topMargin = dp(9);
        addView(stats, statsLp);

        tierValue = PrimeGameUi.text(context, "", 9, 0xFF16435C, true);
        tierValue.setGravity(android.view.Gravity.CENTER);
        tierValue.setPadding(dp(10), dp(8), dp(10), dp(8));
        tierValue.setBackground(PrimeGameUi.gradient(context, 0xFFE6F4FA, 0xFFD7ECF4, 0xFFB9D7E4, 12));
        LinearLayout.LayoutParams tierLp = new LinearLayout.LayoutParams(-1, -2);
        tierLp.topMargin = dp(8);
        addView(tierValue, tierLp);

        arena = new ArenaCanvas(context);
        arena.setContentDescription(gameTitle() + " interactive sports game board.");
        int arenaWidthPx = Math.max(dp(280),
                getResources().getDisplayMetrics().widthPixels - dp(38));
        float arenaWorldHeight = "snooker".equals(gameCode) ? 500f : 520f;
        int arenaHeightPx = Math.max(dp(150),
                Math.min(dp(240), Math.round(arenaWidthPx * arenaWorldHeight / 900f)));
        LinearLayout.LayoutParams boardLp = new LinearLayout.LayoutParams(-1, arenaHeightPx);
        boardLp.topMargin = dp(9);
        addView(arena, boardLp);

        aimReadout = PrimeGameUi.text(context,
                "MANUAL AIM · Tap a coloured ball, then tap a pocket for precision guidance.",
                9, 0xFF17445E, true);
        aimReadout.setGravity(android.view.Gravity.CENTER);
        aimReadout.setPadding(dp(10), dp(9), dp(10), dp(9));
        aimReadout.setBackground(PrimeGameUi.gradient(context,
                0xFFE7F5F2, 0xFFDDEEF1, 0xFFB7D5D9, 11));
        LinearLayout.LayoutParams aimReadoutLp = new LinearLayout.LayoutParams(-1, -2);
        aimReadoutLp.topMargin = dp(5);
        addView(aimReadout, aimReadoutLp);
        if (!"snooker".equals(gameCode)) aimReadout.setVisibility(GONE);

        message = PrimeGameUi.text(context, "", 10, 0xFF31556D, true);
        message.setGravity(android.view.Gravity.CENTER);
        message.setPadding(dp(8), dp(8), dp(8), dp(8));
        addView(message, new LinearLayout.LayoutParams(-1, -2));

        primaryAction = PrimeGameUi.button(context, "START", 0xFF1AA981, Color.WHITE, this::primaryAction);
        primaryAction.setVisibility(GONE);
        LinearLayout.LayoutParams primaryLp = new LinearLayout.LayoutParams(-1, dp(44));
        primaryLp.topMargin = dp(6);
        addView(primaryAction, primaryLp);

        buildControls();
        buildChallengePanel();
        resetGame(false);
        updateHud();
    }


    private void buildChallengePanel() {
        LinearLayout panel = PrimeGameUi.panel(getContext(), 0xFF102F46, 0xFF082338, 0xFFB98D56, 16);
        panel.setPadding(dp(12), dp(12), dp(12), dp(12));
        TextView kicker = PrimeGameUi.text(getContext(), "FRIENDS  /  PRIVATE SPORTS CHALLENGE", 8, 0xFFE6C88C, true);
        panel.addView(kicker);
        TextView title = PrimeGameUi.text(getContext(), "Play together. Talk privately.", 15, Color.WHITE, true);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(-1, -2);
        titleLp.topMargin = dp(4);
        panel.addView(title, titleLp);
        TextView note = PrimeGameUi.text(getContext(), "Create a six-character room code and share it with a PRIME TRADE friend, or join their room. Chat is private to the two invited players.", 9, 0xFFC9DCE8, false);
        LinearLayout.LayoutParams noteLp = new LinearLayout.LayoutParams(-1, -2);
        noteLp.topMargin = dp(4);
        panel.addView(note, noteLp);

        createChallengeButton = PrimeGameUi.button(getContext(), "CREATE PRIVATE CHALLENGE ROOM", 0xFF1A947E, Color.WHITE, this::createChallengeRoom);
        LinearLayout.LayoutParams createLp = new LinearLayout.LayoutParams(-1, dp(42));
        createLp.topMargin = dp(9);
        panel.addView(createChallengeButton, createLp);

        LinearLayout joinRow = new LinearLayout(getContext());
        joinRow.setOrientation(HORIZONTAL);
        joinRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        challengeCodeInput = new EditText(getContext());
        challengeCodeInput.setSingleLine(true);
        challengeCodeInput.setHint("ROOM CODE · 6 CHARACTERS");
        challengeCodeInput.setTextSize(10);
        challengeCodeInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(6)});
        challengeCodeInput.setTextColor(Color.WHITE);
        challengeCodeInput.setHintTextColor(0xFF89A9BC);
        challengeCodeInput.setPadding(dp(10), 0, dp(10), 0);
        challengeCodeInput.setBackground(PrimeGameUi.solid(getContext(), 0xFF0B2032, 0xFF597A91, 9));
        joinRow.addView(challengeCodeInput, new LinearLayout.LayoutParams(0, dp(42), 1f));
        joinChallengeButton = PrimeGameUi.button(getContext(), "JOIN", 0xFF245573, Color.WHITE, this::joinChallengeRoom);
        LinearLayout.LayoutParams joinLp = new LinearLayout.LayoutParams(dp(82), dp(42));
        joinLp.leftMargin = dp(6);
        joinRow.addView(joinChallengeButton, joinLp);
        LinearLayout.LayoutParams joinRowLp = new LinearLayout.LayoutParams(-1, -2);
        joinRowLp.topMargin = dp(7);
        panel.addView(joinRow, joinRowLp);

        challengeStatus = PrimeGameUi.text(getContext(), "NO ACTIVE PRIVATE ROOM · Create or join a friend challenge.", 9, 0xFFB7D4E4, true);
        challengeStatus.setPadding(dp(8), dp(8), dp(8), dp(8));
        challengeStatus.setBackground(PrimeGameUi.solid(getContext(), 0xFF0A1D2E, 0xFF31546D, 9));
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(-1, -2);
        statusLp.topMargin = dp(8);
        panel.addView(challengeStatus, statusLp);

        ScrollView chatScroll = new ScrollView(getContext());
        chatScroll.setFillViewport(false);
        chatScroll.setVerticalScrollBarEnabled(true);
        challengeChatFeed = PrimeGameUi.text(getContext(), "Your private sports challenge chat will appear here after both players join.", 9, 0xFFD9E7EE, false);
        challengeChatFeed.setPadding(dp(9), dp(8), dp(9), dp(8));
        chatScroll.addView(challengeChatFeed, new ScrollView.LayoutParams(-1, -2));
        LinearLayout.LayoutParams chatScrollLp = new LinearLayout.LayoutParams(-1, dp(112));
        chatScrollLp.topMargin = dp(7);
        panel.addView(chatScroll, chatScrollLp);

        LinearLayout quickRow = new LinearLayout(getContext());
        quickRow.setOrientation(HORIZONTAL);
        String[] phrases = {"Your turn", "Nice shot! 🎯", "Great race! 🏁", "Good game!", "Good luck! 🍀", "Thank you! 😊"};
        for (String phrase : phrases) {
            TextView quick = PrimeGameUi.button(getContext(), phrase.toUpperCase(Locale.ROOT), 0xFF173E57, 0xFFF0D7A6,
                    () -> sendChallengeChat(phrase));
            quick.setTextSize(7);
            quick.setPadding(dp(5), 0, dp(5), 0);
            LinearLayout.LayoutParams quickLp = new LinearLayout.LayoutParams(0, dp(34), 1f);
            quickLp.setMargins(dp(2), dp(5), dp(2), dp(2));
            quickRow.addView(quick, quickLp);
        }
        panel.addView(quickRow, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout composer = new LinearLayout(getContext());
        composer.setOrientation(HORIZONTAL);
        challengeChatInput = new EditText(getContext());
        challengeChatInput.setSingleLine(true);
        challengeChatInput.setTextSize(10);
        challengeChatInput.setHint("Message your opponent…");
        challengeChatInput.setTextColor(Color.WHITE);
        challengeChatInput.setHintTextColor(0xFF89A9BC);
        challengeChatInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(500)});
        challengeChatInput.setPadding(dp(9), 0, dp(9), 0);
        challengeChatInput.setBackground(PrimeGameUi.solid(getContext(), 0xFF0B2032, 0xFF597A91, 9));
        composer.addView(challengeChatInput, new LinearLayout.LayoutParams(0, dp(40), 1f));
        sendChallengeButton = PrimeGameUi.button(getContext(), "SEND", 0xFF1A947E, Color.WHITE,
                () -> sendChallengeChat(challengeChatInput.getText().toString()));
        LinearLayout.LayoutParams sendLp = new LinearLayout.LayoutParams(dp(70), dp(40));
        sendLp.leftMargin = dp(6);
        composer.addView(sendChallengeButton, sendLp);
        LinearLayout.LayoutParams composerLp = new LinearLayout.LayoutParams(-1, -2);
        composerLp.topMargin = dp(6);
        panel.addView(composer, composerLp);

        LinearLayout copyRow = new LinearLayout(getContext());
        copyRow.setOrientation(HORIZONTAL);
        TextView copy = PrimeGameUi.button(getContext(), "COPY INVITE CODE", 0xFF294B64, Color.WHITE, this::copyChallengeCode);
        TextView refresh = PrimeGameUi.button(getContext(), "↻ SYNC CHAT", 0xFF294B64, Color.WHITE, this::refreshChallengeMatch);
        cancelChallengeButton = PrimeGameUi.button(getContext(), "CANCEL ROOM", 0xFF713B43, Color.WHITE, this::cancelChallengeRoom);
        LinearLayout.LayoutParams copyLp = new LinearLayout.LayoutParams(0, dp(36), 1f);
        copyLp.setMargins(dp(2), dp(7), dp(3), 0);
        LinearLayout.LayoutParams refreshLp = new LinearLayout.LayoutParams(0, dp(36), 1f);
        refreshLp.setMargins(dp(3), dp(7), dp(2), 0);
        copyRow.addView(copy, copyLp);
        copyRow.addView(refresh, refreshLp);
        panel.addView(copyRow, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams cancelLp = new LinearLayout.LayoutParams(-1, dp(35));
        cancelLp.topMargin = dp(6);
        panel.addView(cancelChallengeButton, cancelLp);

        LinearLayout.LayoutParams panelLp = new LinearLayout.LayoutParams(-1, -2);
        panelLp.topMargin = dp(12);
        addView(panel, panelLp);
        updateChallengeControls();
    }

    private void createChallengeRoom() {
        if (remoteAction == null || challengeBusy) {
            setMessage("Private challenge connection is not available right now.");
            return;
        }
        challengeBusy = true;
        challengeRoundFinished = false;
        challengeScoreSubmitted = false;
        updateChallengeControls();
        JSONObject body = new JSONObject();
        try { body.put("action", "create"); body.put("game_code", gameCode); }
        catch (Exception ignored) {}
        remoteAction.request("/api/game-zone-matches", "POST", body, (data,error) -> {
            challengeBusy = false;
            if (destroyed) return;
            if (error != null || data == null || data.optJSONObject("match") == null) {
                setMessage("Could not create the private room · " + shortError(error));
                updateChallengeControls();
                return;
            }
            acceptChallengeMatch(data.optJSONObject("match"));
            Toast.makeText(getContext(), "Private " + gameTitle() + " challenge room created.", Toast.LENGTH_LONG).show();
        });
    }

    private void joinChallengeRoom() {
        if (remoteAction == null || challengeBusy) return;
        String code = challengeCodeInput.getText().toString().trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
        if (code.length() != 6) {
            setMessage("Enter the full six-character room code.");
            return;
        }
        challengeBusy = true;
        challengeRoundFinished = false;
        challengeScoreSubmitted = false;
        updateChallengeControls();
        JSONObject body = new JSONObject();
        try { body.put("action", "join"); body.put("room_code", code); }
        catch (Exception ignored) {}
        remoteAction.request("/api/game-zone-matches", "POST", body, (data,error) -> {
            challengeBusy = false;
            if (destroyed) return;
            if (error != null || data == null || data.optJSONObject("match") == null) {
                setMessage("Could not join the private room · " + shortError(error));
                updateChallengeControls();
                return;
            }
            acceptChallengeMatch(data.optJSONObject("match"));
            Toast.makeText(getContext(), "Joined the private sports challenge.", Toast.LENGTH_LONG).show();
        });
    }

    private void acceptChallengeMatch(JSONObject incoming) {
        if (incoming == null) return;
        handler.removeCallbacks(challengePoll);
        challengeMatch = incoming;
        challengeMatchId = incoming.optString("match_id", "");
        lastChallengeChatId = 0;
        challengeMessages.clear();
        challengeScoreSubmitted = false;
        challengeScoreSubmitting = false;
        challengeCodeInput.setText(incoming.optString("room_code", ""));
        String state = incoming.optString("status", "");
        challengeStatus.setText("ROOM " + incoming.optString("room_code", "------")
                + "  ·  " + state.toUpperCase(Locale.ROOT)
                + ("active".equals(state) ? "  ·  PRIVATE CHAT OPEN" : "  ·  SHARE WITH YOUR FRIEND"));
        renderChallengeChat();
        if (!challengeMatchId.isEmpty()) {
            refreshChallengeMatch();
        }
        updateChallengeControls();
        submitChallengeScoreIfReady();
    }

    private void refreshChallengeMatch() {
        if (remoteAction == null || challengeMatchId.isEmpty() || destroyed) return;
        String requestedMatchId = challengeMatchId;
        String url = "/api/game-zone-matches?match_id=" + android.net.Uri.encode(requestedMatchId)
                + "&after_chat_id=" + lastChallengeChatId;
        remoteAction.request(url, "GET", null, (data,error) -> {
            if (destroyed || !requestedMatchId.equals(challengeMatchId)) return;
            if (error == null && data != null && data.optJSONObject("match") != null) {
                challengeMatch = data.optJSONObject("match");
                appendChallengeMessages(data.optJSONArray("chat_messages"));
                String state = challengeMatch.optString("status", "");
                challengeStatus.setText("ROOM " + challengeMatch.optString("room_code", "------")
                        + "  ·  " + state.toUpperCase(Locale.ROOT)
                        + ("active".equals(state) ? "  ·  PRIVATE CHAT OPEN"
                        : "completed".equals(state) ? "  ·  " + challengeMatch.optString("result", "RESULT SAVED")
                        : "  ·  WAITING FOR OPPONENT"));
                updateChallengeControls();
                submitChallengeScoreIfReady();
                if ("waiting".equals(state) || "active".equals(state)) handler.postDelayed(challengePoll, 2300L);
            } else if (error != null) {
                challengeStatus.setText("SYNC RETRY · " + shortError(error));
                handler.postDelayed(challengePoll, 3500L);
            }
        });
    }

    private void appendChallengeMessages(JSONArray items) {
        if (items == null) return;
        for (int i=0;i<items.length();i++) {
            JSONObject item = items.optJSONObject(i);
            if (item == null) continue;
            int id = item.optInt("id",0);
            if (id <= 0) continue;
            boolean exists = false;
            for (JSONObject saved : challengeMessages) {
                if (saved.optInt("id",0) == id) { exists=true; break; }
            }
            if (!exists) challengeMessages.add(item);
            lastChallengeChatId = Math.max(lastChallengeChatId,id);
        }
        renderChallengeChat();
    }

    private void renderChallengeChat() {
        if (challengeChatFeed == null) return;
        if (challengeMessages.isEmpty()) {
            challengeChatFeed.setText("Your private sports challenge chat will appear here after both players join.");
            return;
        }
        StringBuilder text = new StringBuilder();
        for (JSONObject item : challengeMessages) {
            if (text.length() > 0) text.append("\n\n");
            text.append(item.optString("display_name","OPPONENT")).append(": ")
                    .append(item.optString("message",""));
        }
        challengeChatFeed.setText(text.toString());
    }

    private void sendChallengeChat(String value) {
        String text = value == null ? "" : value.trim();
        if (text.isEmpty() || remoteAction == null || challengeChatBusy || challengeMatch == null
                || !"active".equals(challengeMatch.optString("status",""))) return;
        challengeChatBusy = true;
        updateChallengeControls();
        JSONObject body = new JSONObject();
        try { body.put("action","chat"); body.put("match_id",challengeMatchId); body.put("message",text); }
        catch (Exception ignored) {}
        remoteAction.request("/api/game-zone-matches","POST",body,(data,error)->{
            challengeChatBusy = false;
            if (destroyed) return;
            if (error == null && data != null && data.optJSONObject("message") != null) {
                JSONArray one = new JSONArray();
                one.put(data.optJSONObject("message"));
                appendChallengeMessages(one);
                challengeChatInput.setText("");
            } else {
                challengeStatus.setText("MESSAGE NOT SENT · " + shortError(error));
            }
            updateChallengeControls();
        });
    }

    private void submitChallengeScoreIfReady() {
        if (!challengeRoundFinished || challengeScoreSubmitted || challengeScoreSubmitting || challengeMatch == null
                || !"active".equals(challengeMatch.optString("status","")) || remoteAction == null) return;
        challengeScoreSubmitting = true;
        JSONObject body = new JSONObject();
        try {
            body.put("action","submit_score");
            body.put("match_id",challengeMatchId);
            body.put("score",lastFinishedScore);
            body.put("level",lastFinishedLevel);
        } catch (Exception ignored) {}
        challengeStatus.setText("SCORE READY · SUBMITTING YOUR RESULT TO THE PRIVATE CHALLENGE…");
        remoteAction.request("/api/game-zone-matches","POST",body,(data,error)->{
            challengeScoreSubmitting = false;
            if (destroyed) return;
            if (error == null && data != null && data.optBoolean("ok",false)) {
                challengeScoreSubmitted = true;
                if (data.optJSONObject("match") != null) challengeMatch=data.optJSONObject("match");
                challengeStatus.setText(data.optBoolean("waiting_for_opponent",false)
                        ? "YOUR SCORE IS LOCKED · WAITING FOR YOUR FRIEND'S RESULT."
                        : "CHALLENGE RESULT · " + challengeMatch.optString("result","MATCH COMPLETE"));
                updateChallengeControls();
            } else if (error != null && error.toLowerCase(Locale.ROOT).contains("already been submitted")) {
                challengeScoreSubmitted = true;
                updateChallengeControls();
            } else {
                challengeStatus.setText("SCORE SYNC FAILED · " + shortError(error));
            }
        });
    }

    private void copyChallengeCode() {
        String code = challengeMatch == null ? "" : challengeMatch.optString("room_code","");
        if (code.isEmpty()) {
            setMessage("Create a private challenge room before copying its invitation code.");
            return;
        }
        try {
            ClipboardManager manager=(ClipboardManager)getContext().getSystemService(Context.CLIPBOARD_SERVICE);
            if(manager!=null)manager.setPrimaryClip(ClipData.newPlainText("PRIME TRADE Challenge Code",code));
            Toast.makeText(getContext(),"Room code copied: "+code,Toast.LENGTH_LONG).show();
        } catch(Exception error) {
            Toast.makeText(getContext(),"Room code: "+code,Toast.LENGTH_LONG).show();
        }
    }

    private void cancelChallengeRoom() {
        if (remoteAction == null || challengeMatch == null || challengeBusy) return;
        String state = challengeMatch.optString("status", "");
        if (!"waiting".equals(state) && !"active".equals(state)) return;
        challengeBusy = true;
        updateChallengeControls();
        JSONObject body = new JSONObject();
        try {
            body.put("action", "waiting".equals(state) ? "cancel" : "cancel_match");
            body.put("match_id", challengeMatchId);
            body.put("expected_version", challengeMatch.optInt("version", 0));
        } catch (Exception ignored) {}
        remoteAction.request("/api/game-zone-matches", "POST", body, (data,error) -> {
            challengeBusy = false;
            if (destroyed) return;
            if (error == null && data != null && data.optJSONObject("match") != null) {
                challengeMatch = data.optJSONObject("match");
                handler.removeCallbacks(challengePoll);
                challengeStatus.setText("ROOM CANCELLED · NO WIN OR LOSS WAS AWARDED.");
                updateChallengeControls();
            } else {
                challengeStatus.setText("ROOM NOT CANCELLED · " + shortError(error));
                updateChallengeControls();
            }
        });
    }

    private void updateChallengeControls() {
        boolean active = challengeMatch != null && "active".equals(challengeMatch.optString("status",""));
        boolean waiting = challengeMatch != null && "waiting".equals(challengeMatch.optString("status",""));
        boolean occupied = challengeMatch != null && ("waiting".equals(challengeMatch.optString("status","")) || active);
        if (createChallengeButton != null) createChallengeButton.setEnabled(!challengeBusy && !occupied);
        if (joinChallengeButton != null) joinChallengeButton.setEnabled(!challengeBusy && !occupied);
        if (challengeCodeInput != null) challengeCodeInput.setEnabled(!challengeBusy && !occupied);
        if (challengeChatInput != null) challengeChatInput.setEnabled(active && !challengeChatBusy);
        if (sendChallengeButton != null) sendChallengeButton.setEnabled(active && !challengeChatBusy);
        if (cancelChallengeButton != null) { cancelChallengeButton.setVisibility(waiting || active ? VISIBLE : GONE); cancelChallengeButton.setEnabled((waiting || active) && !challengeBusy); }
    }

    private String shortError(String error) {
        String value = error == null || error.trim().isEmpty() ? "Please reconnect and retry." : error.trim();
        return value.length() > 100 ? value.substring(0,100) : value;
    }

    private int maxLevel() { return "snooker".equals(gameCode) ? 10 : 20; }
    private int dp(int value) { return PrimeGameUi.dp(getContext(), value); }

    private String gameTitle() {
        return "snooker".equals(gameCode) ? "SNOOKER PRO" : "CAR RACING PRO";
    }

    private String gameDescription() {
        return "snooker".equals(gameCode)
                ? "Precision cue control · 2.5D table · Strike power · Ten rising frames."
                : "Neon 2.5D track · Rival traffic · Boost · Coins · Twenty race stages.";
    }

    private void addStat(LinearLayout parent, String caption, TextView value, int accent) {
        LinearLayout tile = PrimeGameUi.stat(getContext(), caption, value, accent);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(70), 1f);
        lp.setMargins(dp(3), 0, dp(3), 0);
        parent.addView(tile, lp);
    }

    private void buildControls() {
        if ("snooker".equals(gameCode)) {
            powerLabel = PrimeGameUi.text(getContext(), "CUE POWER  ·  " + Math.round(power * 100) + "%", 8, 0xFF254E68, true);
            addView(powerLabel, new LinearLayout.LayoutParams(-1, -2));
            powerBar = new SeekBar(getContext());
            powerBar.setMax(100);
            powerBar.setProgress(68);
            powerBar.setProgressTintList(android.content.res.ColorStateList.valueOf(0xFFB58B4F));
            powerBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    power = clamp(progress / 100f, .25f, 1f);
                    powerLabel.setText("CUE POWER  ·  " + Math.round(power * 100) + "%");
                    updateAimReadout();
                    arena.invalidate();
                }
                @Override public void onStartTrackingTouch(SeekBar seekBar) {}
                @Override public void onStopTrackingTouch(SeekBar seekBar) {}
            });
            addView(powerBar, new LinearLayout.LayoutParams(-1, dp(36)));

            sideSpinLabel = PrimeGameUi.text(getContext(), "SIDE ENGLISH  ·  CENTRE", 8, 0xFF254E68, true);
            LinearLayout.LayoutParams sideLabelLp = new LinearLayout.LayoutParams(-1, -2);
            sideLabelLp.topMargin = dp(2);
            addView(sideSpinLabel, sideLabelLp);
            sideSpinBar = new SeekBar(getContext());
            sideSpinBar.setMax(200);
            sideSpinBar.setProgress(100);
            sideSpinBar.setProgressTintList(android.content.res.ColorStateList.valueOf(0xFF2E9A8D));
            sideSpinBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    cueSideSpin = (progress - 100) / 100f;
                    int amount = Math.abs(Math.round(cueSideSpin * 100f));
                    sideSpinLabel.setText(Math.abs(cueSideSpin) < .01f ? "SIDE ENGLISH  ·  CENTRE"
                            : "SIDE ENGLISH  ·  " + (cueSideSpin < 0 ? "LEFT " : "RIGHT ") + amount + "%");
                }
                @Override public void onStartTrackingTouch(SeekBar seekBar) {}
                @Override public void onStopTrackingTouch(SeekBar seekBar) {}
            });
            addView(sideSpinBar, new LinearLayout.LayoutParams(-1, dp(34)));

            followSpinLabel = PrimeGameUi.text(getContext(), "FOLLOW / DRAW  ·  CENTRE", 8, 0xFF254E68, true);
            LinearLayout.LayoutParams followLabelLp = new LinearLayout.LayoutParams(-1, -2);
            followLabelLp.topMargin = dp(1);
            addView(followSpinLabel, followLabelLp);
            followSpinBar = new SeekBar(getContext());
            followSpinBar.setMax(200);
            followSpinBar.setProgress(100);
            followSpinBar.setProgressTintList(android.content.res.ColorStateList.valueOf(0xFFB58B4F));
            followSpinBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    cueFollowSpin = (progress - 100) / 100f;
                    int amount = Math.abs(Math.round(cueFollowSpin * 100f));
                    followSpinLabel.setText(Math.abs(cueFollowSpin) < .01f ? "FOLLOW / DRAW  ·  CENTRE"
                            : "FOLLOW / DRAW  ·  " + (cueFollowSpin > 0 ? "FOLLOW " : "DRAW ") + amount + "%");
                }
                @Override public void onStartTrackingTouch(SeekBar seekBar) {}
                @Override public void onStopTrackingTouch(SeekBar seekBar) {}
            });
            addView(followSpinBar, new LinearLayout.LayoutParams(-1, dp(34)));
            TextView spinHint = PrimeGameUi.text(getContext(),
                    "Side English adjusts the cushion response; Follow / Draw changes cue-ball carry after contact.",
                    8, 0xFF607987, false);
            spinHint.setGravity(android.view.Gravity.CENTER);
            addView(spinHint, new LinearLayout.LayoutParams(-1, -2));

            addButtonRow(new String[]{"AIM −1°", "STRIKE", "AIM +1°", "RESET RACK"}, new Runnable[]{
                    () -> rotateAim((float)-Math.toRadians(1d)), this::strikeSnooker,
                    () -> rotateAim((float)Math.toRadians(1d)), () -> resetGame(false)
            });
        } else {
            addButtonRow(new String[]{"◀ LEFT", "⚡ BOOST", "RIGHT ▶", "Ⅱ PAUSE"}, new Runnable[]{
                    () -> moveLane(-1), this::toggleBoost, () -> moveLane(1), this::togglePause
            });
            TextView tip = PrimeGameUi.text(getContext(), "Swipe left/right or use the lane buttons. Tap BOOST to toggle turbo on a clear road.", 8, 0xFF506B7C, false);
            tip.setGravity(android.view.Gravity.CENTER);
            addView(tip, new LinearLayout.LayoutParams(-1, -2));
        }
        addButtonRow(new String[]{"RESTART STAGE"}, new Runnable[]{() -> resetGame(false)});
    }

    private void addButtonRow(String[] labels, Runnable[] actions) {
        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        for (int i = 0; i < labels.length; i++) {
            final Runnable action = actions[i];
            TextView button = PrimeGameUi.button(getContext(), labels[i],
                    i == 1 ? 0xFF178B81 : 0xFF183F5B, Color.WHITE, action);
            button.setTextSize(8);
            button.setPadding(dp(3), 0, dp(3), 0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(42), 1f);
            lp.setMargins(dp(2), dp(3), dp(2), dp(3));
            row.addView(button, lp);
        }
        addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    private void resetGame(boolean next) {
        handler.removeCallbacks(frame);
        finished = false;
        stageWon = false;
        paused = false;
        moving = false;
        score = 0;
        primaryAction.setVisibility(GONE);
        if ("snooker".equals(gameCode)) {
            potted = 0; shots = 0; fouls = 0;
            selectedTargetBallIndex = -1;
            selectedPocketIndex = -1;
            assistedAim = false;
            manualAimDistance = 0f;
            aimSolution = null;
            power = .68f;
            cueSideSpin = 0f;
            cueFollowSpin = 0f;
            if (powerBar != null) powerBar.setProgress(68);
            if (sideSpinBar != null) sideSpinBar.setProgress(100);
            if (followSpinBar != null) followSpinBar.setProgress(100);
            balls.clear();
            pocketAnimations.clear();
            assignedGroup = null;
            cueX = 210f; cueY = 250f;
            balls.add(new Ball(cueX, cueY, 11f, 0, 0xFFF9F5E8, true));
            // Complete 15-ball 8-Ball rack. The black 8 is centred; opposite rack corners
            // contain one solid and one stripe as on a regulation pool table.
            int[] rack = {1,9,2,3,8,10,11,4,12,5,6,14,7,15,13};
            int[] colorsByNumber = {
                    0xFFF9F5E8, 0xFFF1C83C,0xFF286FC7,0xFFCF3040,0xFF7548A5,
                    0xFFE9892D,0xFF248B53,0xFF762D36,0xFF171B22,0xFFF1C83C,
                    0xFF286FC7,0xFFCF3040,0xFF7548A5,0xFFE9892D,0xFF248B53,
                    0xFF762D36
            };
            int made = 0;
            for (int row=0; row<5; row++) {
                for (int col=0; col<=row; col++) {
                    int number=rack[made++];
                    balls.add(new Ball(565f + row*19.25f,
                            250f + (col-row/2f)*22.2f,
                            11f, number, colorsByNumber[number], false));
                }
            }
            snookerPhysics.reset(balls);
            snookerRenderAlpha = 1f;
            aimAngle = 0f;
            setMessage("8-BALL POOL · Choose a ball and pocket for precision ghost-ball guidance. Clear your group, then pocket the black 8.");
        } else {
            lane=1;distance=0f;coins=0;lives=3;boost=100f;roadOffset=0f;
            spawnTimer=0f;hitCooldown=0f;roadObjects.clear();
            lastFrameAt=android.os.SystemClock.elapsedRealtime();
            setMessage("Avoid traffic, collect coins and reach the finish line. Swipe or use the lane controls.");
            handler.post(frame);
        }
        updateHud();
        updateAimReadout();
        arena.invalidate();
    }

    private void primaryAction() {
        if (finished) {
            if (stageWon && level < maxLevel()) {
                level = Math.min(maxLevel(), level + 1);
                unlocked = Math.max(unlocked, level);
                preferences.edit().putInt(gameCode+"_level",level).putInt(gameCode+"_unlocked",unlocked).apply();
            }
            resetGame(false);
        } else if ("snooker".equals(gameCode)) strikeSnooker();
        else togglePause();
    }

    private void rotateAim(float by) {
        if (moving || finished) return;
        aimAngle += by;
        assistedAim = false;
        aimSolution = null;
        selectedTargetBallIndex = -1;
        selectedPocketIndex = -1;
        updateAimReadout();
        arena.invalidate();
    }

    static AimSolution calculateAimGeometry(float cueX, float cueY,
                                                     float targetX, float targetY,
                                                     float pocketX, float pocketY,
                                                     float ballRadius) {
        float objectDx = pocketX - targetX;
        float objectDy = pocketY - targetY;
        float objectDistance = (float)Math.hypot(objectDx, objectDy);
        if (objectDistance < 1f || ballRadius <= 0f) return null;

        float ux = objectDx / objectDistance;
        float uy = objectDy / objectDistance;
        float ghostX = targetX - ux * (ballRadius * 2f);
        float ghostY = targetY - uy * (ballRadius * 2f);
        float cueDx = ghostX - cueX;
        float cueDy = ghostY - cueY;
        float cueDistance = (float)Math.hypot(cueDx, cueDy);
        if (cueDistance < 1f) return null;

        float cueUx = cueDx / cueDistance;
        float cueUy = cueDy / cueDistance;
        float alignment = clamp(cueUx * ux + cueUy * uy, -1f, 1f);
        float cutAngle = (float)Math.toDegrees(Math.acos(alignment));
        float angle = (float)Math.atan2(cueDy, cueDx);
        float recommendedPower = clamp(.27f + (cueDistance + objectDistance) / 2600f,
                .30f, .72f);
        return new AimSolution(angle, ghostX, ghostY, cueDistance, objectDistance,
                cutAngle, recommendedPower, alignment > .03f, true, true);
    }

    static final class AimSolution {
        final float angle, ghostX, ghostY, cueDistance, objectDistance;
        final float cutAngleDegrees, recommendedPower;
        final boolean approachForward, cuePathClear, objectPathClear;

        AimSolution(float angle, float ghostX, float ghostY, float cueDistance,
                    float objectDistance, float cutAngleDegrees, float recommendedPower,
                    boolean approachForward, boolean cuePathClear, boolean objectPathClear) {
            this.angle = angle;
            this.ghostX = ghostX;
            this.ghostY = ghostY;
            this.cueDistance = cueDistance;
            this.objectDistance = objectDistance;
            this.cutAngleDegrees = cutAngleDegrees;
            this.recommendedPower = recommendedPower;
            this.approachForward = approachForward;
            this.cuePathClear = cuePathClear;
            this.objectPathClear = objectPathClear;
        }
    }

    private boolean isSegmentClear(float startX, float startY, float endX, float endY,
                                   int ignoreFirst, int ignoreSecond) {
        float dx = endX - startX;
        float dy = endY - startY;
        float lengthSquared = dx * dx + dy * dy;
        if (lengthSquared < 1f) return true;
        for (int i = 0; i < balls.size(); i++) {
            if (i == ignoreFirst || i == ignoreSecond) continue;
            Ball obstacle = balls.get(i);
            if (obstacle.pocketed) continue;
            float t = ((obstacle.x - startX) * dx + (obstacle.y - startY) * dy) / lengthSquared;
            t = clamp(t, 0f, 1f);
            float closestX = startX + t * dx;
            float closestY = startY + t * dy;
            float clearance = obstacle.r + 11f + 1.5f;
            if (Math.hypot(obstacle.x - closestX, obstacle.y - closestY) < clearance) return false;
        }
        return true;
    }

    private int nearestPocketIndex(float x, float y) {
        for (int i = 0; i < SNOOKER_POCKETS.length; i++) {
            float[] pocket = SNOOKER_POCKETS[i];
            if (Math.hypot(x - pocket[0], y - pocket[1]) <= 39f) return i;
        }
        return -1;
    }

    private int nearestObjectBallIndex(float x, float y) {
        int bestIndex = -1;
        float bestDistance = Float.MAX_VALUE;
        for (int i = 1; i < balls.size(); i++) {
            Ball ball = balls.get(i);
            if (ball.pocketed) continue;
            float d = (float)Math.hypot(x - ball.x, y - ball.y);
            if (d <= ball.r + 17f && d < bestDistance) {
                bestDistance = d;
                bestIndex = i;
            }
        }
        return bestIndex;
    }

    private int findBestTargetForPocket(int pocketIndex) {
        if (pocketIndex < 0 || pocketIndex >= SNOOKER_POCKETS.length || balls.isEmpty()) return -1;
        Ball cue = balls.get(0);
        float[] pocket = SNOOKER_POCKETS[pocketIndex];
        int bestIndex = -1;
        float bestScore = Float.MAX_VALUE;
        for (int i = 1; i < balls.size(); i++) {
            Ball target = balls.get(i);
            if (target.pocketed) continue;
            if (target.number == 8 && (assignedGroup == null || groupRemaining() > 0)) continue;
            AimSolution candidate = calculateAimGeometry(cue.x, cue.y, target.x, target.y,
                    pocket[0], pocket[1], target.r);
            if (candidate == null) continue;
            boolean cueClear = isSegmentClear(cue.x, cue.y, candidate.ghostX, candidate.ghostY, 0, i);
            boolean objectClear = isSegmentClear(target.x, target.y, pocket[0], pocket[1], 0, i);
            float scoreValue = candidate.cueDistance + candidate.objectDistance * .9f
                    + candidate.cutAngleDegrees * 3f
                    + (!candidate.approachForward ? 2200f : 0f)
                    + (!cueClear ? 900f : 0f) + (!objectClear ? 700f : 0f);
            if (scoreValue < bestScore) {
                bestScore = scoreValue;
                bestIndex = i;
            }
        }
        return bestIndex;
    }

    private void applyPocketAim(int ballIndex, int pocketIndex) {
        if (balls.isEmpty() || ballIndex <= 0 || ballIndex >= balls.size()
                || pocketIndex < 0 || pocketIndex >= SNOOKER_POCKETS.length) return;
        Ball cue = balls.get(0);
        Ball target = balls.get(ballIndex);
        if (cue.pocketed || target.pocketed) return;
        if (target.number == 8 && (assignedGroup == null || groupRemaining() > 0)) {
            setMessage("CLEAR YOUR SOLIDS / STRIPES FIRST · The black 8-ball is locked until your group is cleared.");
            return;
        }
        float[] pocket = SNOOKER_POCKETS[pocketIndex];
        AimSolution geometry = calculateAimGeometry(cue.x, cue.y, target.x, target.y,
                pocket[0], pocket[1], target.r);
        if (geometry == null) {
            setMessage("This ball and pocket do not form a valid aiming line. Choose another pocket.");
            return;
        }
        boolean cueClear = isSegmentClear(cue.x, cue.y, geometry.ghostX, geometry.ghostY, 0, ballIndex);
        boolean objectClear = isSegmentClear(target.x, target.y, pocket[0], pocket[1], 0, ballIndex);
        aimSolution = new AimSolution(geometry.angle, geometry.ghostX, geometry.ghostY,
                geometry.cueDistance, geometry.objectDistance, geometry.cutAngleDegrees,
                geometry.recommendedPower, geometry.approachForward, cueClear, objectClear);
        aimAngle = aimSolution.angle;
        selectedTargetBallIndex = ballIndex;
        selectedPocketIndex = pocketIndex;
        assistedAim = true;
        power = aimSolution.recommendedPower;
        if (powerBar != null) powerBar.setProgress(Math.round(power * 100f));
        updateAimReadout();
        if (!aimSolution.approachForward) {
            setMessage("HARD SHOT · The cue ball is approaching from the pocket side. Select a different ball or pocket.");
        } else if (!cueClear) {
            setMessage("BLOCKED CUE LINE · Another ball is between the cue ball and the calculated contact point.");
        } else if (!objectClear) {
            setMessage("BLOCKED POT LINE · Another ball is between the target ball and the selected pocket.");
        } else {
            setMessage("PRECISION AIM LOCKED · Ghost-ball contact point and pocket line calculated. Adjust power if needed, then strike.");
        }
        arena.invalidate();
    }

    private void updateAimReadout() {
        if (aimReadout == null || !"snooker".equals(gameCode)) return;
        if (assistedAim && aimSolution != null && selectedTargetBallIndex > 0) {
            Ball target = balls.get(selectedTargetBallIndex);
            String status = aimSolution.approachForward && aimSolution.cuePathClear
                    && aimSolution.objectPathClear ? "CLEAR LINE" : "CHECK LINE";
            String text = String.format(Locale.US,
                    "TARGET %s → POCKET %d  ·  CUE %.0f units  ·  POT %.0f units\nCUT %.1f°  ·  AIM %.1f°  ·  POWER %d%%  ·  %s",
                    ballColourName(target), selectedPocketIndex + 1,
                    aimSolution.cueDistance, aimSolution.objectDistance,
                    aimSolution.cutAngleDegrees, normalisedAimDegrees(aimAngle),
                    Math.round(power * 100f), status);
            aimReadout.setText(text);
            if (powerLabel != null) powerLabel.setText("CUE POWER  ·  " + Math.round(power * 100f)
                    + "%  ·  RECOMMENDED");
        } else if (selectedTargetBallIndex > 0 && selectedTargetBallIndex < balls.size()) {
            Ball target = balls.get(selectedTargetBallIndex);
            aimReadout.setText("TARGET " + ballColourName(target)
                    + " SELECTED  ·  Tap one of the six pockets to calculate the contact point.");
            if (powerLabel != null) powerLabel.setText("CUE POWER  ·  " + Math.round(power * 100f) + "%");
        } else {
            aimReadout.setText(String.format(Locale.US,
                    "MANUAL AIM %.1f°  ·  POWER %d%%  ·  Tap a coloured ball, then a pocket for exact pot guidance.",
                    normalisedAimDegrees(aimAngle), Math.round(power * 100f)));
            if (powerLabel != null) powerLabel.setText("CUE POWER  ·  " + Math.round(power * 100f) + "%");
        }
    }

    private static float normalisedAimDegrees(float angle) {
        float degrees = (float)Math.toDegrees(angle) % 360f;
        return degrees < 0f ? degrees + 360f : degrees;
    }

    private static String ballColourName(Ball ball) {
        if (ball == null) return "BALL";
        if (ball.number == 8) return "BLACK 8";
        if (ball.number >= 9) return "STRIPE " + ball.number;
        return "SOLID " + ball.number;
    }

    private int groupRemaining() {
        if (assignedGroup == null) return 7;
        int remaining=0;
        for (int i=1;i<balls.size();i++) {
            Ball ball=balls.get(i);
            if (ball.pocketed || ball.number==8) continue;
            boolean own="SOLIDS".equals(assignedGroup)
                    ? ball.number>=1 && ball.number<=7
                    : ball.number>=9 && ball.number<=15;
            if (own) remaining++;
        }
        return remaining;
    }

    private boolean isLegalEightBall() {
        return assignedGroup != null && groupRemaining() == 0;
    }

    private static int nearestPoolPocket(float x,float y) {
        int best=0;
        float bestDistance=Float.MAX_VALUE;
        for(int i=0;i<SNOOKER_POCKETS.length;i++){
            float dx=x-SNOOKER_POCKETS[i][0],dy=y-SNOOKER_POCKETS[i][1];
            float d=dx*dx+dy*dy;
            if(d<bestDistance){bestDistance=d;best=i;}
        }
        return best;
    }

    private void strikeSnooker() {
        if (!"snooker".equals(gameCode) || moving || finished) return;
        Ball cue = balls.isEmpty() ? null : balls.get(0);
        if (cue == null) return;
        cue.vx = (float)Math.cos(aimAngle) * (3.2f + power * 13.5f);
        cue.vy = (float)Math.sin(aimAngle) * (3.2f + power * 13.5f);
        cue.spinSide = cueSideSpin;
        cue.spinFollow = cueFollowSpin;
        shots++;
        moving = true;
        setMessage("SHOT " + shots + " · " + (Math.abs(cueSideSpin) < .01f ? "CENTRE" : cueSideSpin < 0 ? "LEFT ENGLISH" : "RIGHT ENGLISH")
                + " · " + (Math.abs(cueFollowSpin) < .01f ? "CENTRE HIT" : cueFollowSpin > 0 ? "FOLLOW" : "DRAW")
                + " · Follow the cue ball and plan your next angle.");
        lastFrameAt = android.os.SystemClock.elapsedRealtime();
        handler.removeCallbacks(frame);
        handler.post(frame);
    }

    private void updateSnooker() {
        long now = android.os.SystemClock.elapsedRealtime();
        float elapsedSeconds = Math.max(0f, (now - lastFrameAt) / 1000f);
        lastFrameAt = now;

        boolean hadGroupBeforeShot=assignedGroup!=null;
        int ownBallsBeforeShot=hadGroupBeforeShot?groupRemaining():-1;
        int wasPocketedMask=0;
        for(int i=0;i<balls.size();i++)if(balls.get(i).pocketed)wasPocketedMask|=(1<<i);

        PrimeSnookerPhysicsEngine.FrameResult result = snookerPhysics.advance(
                balls, elapsedSeconds, 54f, 846f, 58f, 442f,
                SNOOKER_POCKETS, cueX, cueY);
        snookerRenderAlpha = result.interpolationAlpha;
        float visualDelta = Math.min(.05f, elapsedSeconds);
        for (Ball ball : balls) {
            if (!ball.pocketed) {
                float speed = (float)Math.hypot(ball.vx, ball.vy);
                ball.rollAngle += speed * visualDelta * .085f;
            }
        }

        boolean eightPotted=false;
        boolean gotNewPot=false;
        for(int i=1;i<balls.size();i++){
            Ball ball=balls.get(i);
            if((wasPocketedMask&(1<<i))==0 && ball.pocketed){
                gotNewPot=true;
                Ball visual=new Ball(ball.x,ball.y,ball.r,ball.number,ball.color,false);
                visual.rollAngle=ball.rollAngle;
                int pocket=nearestPoolPocket(ball.x,ball.y);
                pocketAnimations.add(new SnookerPocketAnimation(visual,ball.x,ball.y,
                        SNOOKER_POCKETS[pocket][0],SNOOKER_POCKETS[pocket][1],now));
                if(ball.number==8)eightPotted=true;
                else if(assignedGroup==null){
                    assignedGroup=ball.number<=7?"SOLIDS":"STRIPES";
                }
            }
        }

        if(result.pottedCount>0){
            potted+=result.pottedCount;
            score+=result.pottedCount*80;
            updateHud();
        }
        if(result.cueScratched){
            fouls++;
            score=Math.max(0,score-50);
            setMessage("FOUL · Cue ball scratched · Ball in hand. Reposition and continue.");
        }

        moving=result.moving;
        if(eightPotted){
            // An 8-ball pocketed on the same shot as the last group ball is a loss;
            // the group must already have been clear before the black ball is played.
            finish(hadGroupBeforeShot && ownBallsBeforeShot==0);
            return;
        }
        if(assignedGroup!=null && groupRemaining()==0 && gotNewPot){
            setMessage("GROUP CLEARED · "+assignedGroup+" complete · The black 8-ball is now open.");
        }else if(gotNewPot && assignedGroup!=null){
            setMessage("GOOD POT · "+assignedGroup+" · "+groupRemaining()+" remaining · Keep control of the cue ball.");
        }
        if(!moving && pocketAnimations.isEmpty()){
            setMessage("Balls settled · "+(isLegalEightBall()?"BLACK 8-BALL OPEN · Line up the final pot.":"Adjust your angle and strike again."));
        }
    }

    private long gameplayFrameIntervalMs() {
        int tier=PrimeGamePerformanceProfile.tier(appContext);
        if(tier<=PrimeGamePerformanceProfile.LOW)return 33L;
        if(tier==PrimeGamePerformanceProfile.BALANCED)return 24L;
        return 16L;
    }

    private boolean nearPocket(float x,float y,float radius) {
        for(float[] p:SNOOKER_POCKETS)if(Math.hypot(x-p[0],y-p[1])<radius)return true;
        return false;
    }

    private void updateRace() {
        long now = android.os.SystemClock.elapsedRealtime();
        float dt = Math.min(.045f, Math.max(.006f, (now-lastFrameAt)/1000f));
        lastFrameAt=now;
        float speed=8f+level*.55f;
        distance+=speed*dt*2.8f*(boost>2?1f:1f);
        roadOffset=(roadOffset+dt*(speed*11f)*(boost>2&&paused?1f:1f))%64f;
        spawnTimer+=dt;
        if(spawnTimer>Math.max(.5f,1.3f-level*.025f)){
            spawnTimer=0f;
            int obstacleLane=random.nextInt(3);
            boolean coin=random.nextFloat()<.25f;
            roadObjects.add(new RoadObject(obstacleLane,-65f,coin,randomCarColour()));
        }
        for(RoadObject obj:roadObjects){
            obj.y+=dt*(300f+speed*11f);
            if(obj.lane==lane&&Math.abs(obj.y-420f)<42f&&!obj.hit){
                obj.hit=true;
                if(obj.coin){coins++;score+=150;setMessage("CREDIT COLLECTED · Keep your line clean.");}
                else if(hitCooldown<=0f){lives--;hitCooldown=1.0f;setMessage("COLLISION · Change lanes earlier to protect your lives.");}
            }
        }
        for(int i=roadObjects.size()-1;i>=0;i--)if(roadObjects.get(i).hit||roadObjects.get(i).y>600)roadObjects.remove(i);
        hitCooldown=Math.max(0f,hitCooldown-dt);
        if(boost>2f&&boosting){boost=Math.max(0f,boost-dt*35f);distance+=speed*dt*1.2f;}
        else boost=Math.min(100f,boost+dt*9f);
        score=(int)(distance*1.2f)+coins*150;
        updateHud();
        if(lives<=0){finish(false);return;}
        if(distance>=450f+level*70f){finish(true);return;}
    }

    private boolean boosting;
    private void toggleBoost(){if(finished||paused)return;boosting=!boosting;setMessage(boosting?"BOOST ACTIVE · Watch the remaining energy.":"BOOST RELEASED · Energy is recharging.");}
    private void moveLane(int direction){if(finished||paused)return;lane=clamp(lane+direction,0,2);arena.invalidate();}
    private void togglePause(){if(finished)return;paused=!paused;if(paused)handler.removeCallbacks(frame);else{lastFrameAt=android.os.SystemClock.elapsedRealtime();handler.post(frame);}setMessage(paused?"PAUSED · Resume when ready.":"Back on the track.");arena.invalidate();}

    private void finish(boolean won) {
        if(finished)return;
        finished=true;stageWon=won;moving=false;handler.removeCallbacks(frame);
        int finalScore="snooker".equals(gameCode)?Math.max(0,score+Math.max(0,100-level*5-shots*2-fouls*12))
                :Math.max(0,(int)(distance*1.2f)+coins*150);
        score=finalScore;
        challengeRoundFinished=true;
        lastFinishedScore=score;
        lastFinishedLevel=level;
        if(score>best){best=score;preferences.edit().putInt(gameCode+"_best",best).apply();}
        int next=won?Math.min(maxLevel(),level+1):level;
        if(won){
            unlocked=Math.max(unlocked,next);
            preferences.edit().putInt(gameCode+"_level",next).putInt(gameCode+"_unlocked",unlocked).apply();
        }else{
            preferences.edit().putInt(gameCode+"_level",level).putInt(gameCode+"_unlocked",unlocked).apply();
        }
        PrimeGameMemoryStore.capture(appContext,gameCode);
        PrimeGameMemorySync.enqueue(appContext);
        String detail=won?gameTitle()+" · stage "+level+" completed · score "+score
                :gameTitle()+" · stage "+level+" attempt · score "+score;
        PrimeGameActivityLog.record(appContext,gameTitle(),won?"Stage completed":"New score recorded",detail);
        if(resultListener!=null)resultListener.onResult(gameCode,gameTitle(),score,level,next,won);
        submitChallengeScoreIfReady();
        primaryAction.setText(won?(level<maxLevel()?"NEXT STAGE  →":"REPLAY FINAL STAGE"):"RETRY STAGE");
        primaryAction.setVisibility(VISIBLE);
        if ("snooker".equals(gameCode)) {
            setMessage(won
                    ? (level<maxLevel()?"8-BALL POOL WON · Frame "+next+" unlocked.":"8-BALL CAMPAIGN COMPLETE · All frames cleared.")
                    : "8-BALL FOUL · The black ball was pocketed before your group was clear. Retry this frame.");
        } else {
            setMessage(won?(level<maxLevel()?"STAGE CLEARED · Stage "+next+" unlocked.":"CAMPAIGN COMPLETE · All stages cleared.")
                    :"RACE ENDED · Your saved best score is safe. Retry to improve it.");
        }
        updateHud();arena.invalidate();
    }

    private void updateHud() {
        levelValue.setText(String.valueOf(level));
        scoreValue.setText(String.valueOf(score));
        bestValue.setText(String.valueOf(Math.max(best,score)));
        tierValue.setText((level<=5?"BASIC":level<=10?"INTERMEDIATE":level<=15?"EXPERT":"MASTER")
                +"  ·  "+(wonCampaign()?"CAMPAIGN CLEAR":"STAGE "+level+" / "+maxLevel()));
    }
    private boolean wonCampaign(){return finished&&level>=maxLevel();}
    private void setMessage(String value){message.setText(value);}
    private int randomCarColour(){int[] c={0xFFDE5E73,0xFFF2B84C,0xFF629BE6,0xFF9D7CE1,0xFF44C7A6};return c[random.nextInt(c.length)];}
    private static int clamp(int v,int min,int max){return Math.max(min,Math.min(max,v));}
    private static float clamp(float v,float min,float max){return Math.max(min,Math.min(max,v));}

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        destroyed=false;
        if (!challengeMatchId.isEmpty() && challengeMatch != null
                && ("waiting".equals(challengeMatch.optString("status","")) || "active".equals(challengeMatch.optString("status","")))) {
            handler.removeCallbacks(challengePoll);
            handler.post(challengePoll);
        }
        if ((!finished && !paused && ("racing".equals(gameCode) || moving))
                || !pocketAnimations.isEmpty()) {
            lastFrameAt=android.os.SystemClock.elapsedRealtime();
            handler.removeCallbacks(frame);
            handler.post(frame);
        }
    }

    @Override protected void onDetachedFromWindow() {
        destroyed=true;handler.removeCallbacks(frame);handler.removeCallbacks(challengePoll);super.onDetachedFromWindow();
    }

    static final class Ball {
        float x,y,r,vx,vy,previousX,previousY,spinSide,spinFollow,rollAngle;
        int color,number;
        boolean cue,pocketed;
        Ball(float x,float y,float r,int number,int color,boolean cue){
            this.x=x;this.y=y;this.r=r;this.number=number;this.color=color;this.cue=cue;
            this.previousX=x;this.previousY=y;
        }
    }
    private static final class SnookerPocketAnimation {
        final Ball ball;
        final float startX,startY,pocketX,pocketY;
        final long startedAtMs;
        SnookerPocketAnimation(Ball ball,float startX,float startY,float pocketX,float pocketY,long startedAtMs){
            this.ball=ball;this.startX=startX;this.startY=startY;
            this.pocketX=pocketX;this.pocketY=pocketY;this.startedAtMs=startedAtMs;
        }
    }
    private static final class RoadObject {
        int lane;float y;boolean coin,hit;int color;
        RoadObject(int lane,float y,boolean coin,int color){this.lane=lane;this.y=y;this.coin=coin;this.color=color;}
    }

    private final class ArenaCanvas extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private float downX,downY;
        private android.animation.ValueAnimator ambientAnimator;
        ArenaCanvas(Context context){
            super(context);
            // Both arenas are continuously animated; use the accelerated Canvas path for both.
            setLayerType(View.LAYER_TYPE_HARDWARE,null);
            paint.setDither(true);paint.setFilterBitmap(true);paint.setSubpixelText(true);
            if("snooker".equals(gameCode))ambientAnimator=PrimeArcadeCanvas.startAmbient(this);
        }
        @Override protected void onAttachedToWindow(){
            super.onAttachedToWindow();
            if("snooker".equals(gameCode)&&ambientAnimator==null)ambientAnimator=PrimeArcadeCanvas.startAmbient(this);
        }
        @Override protected void onDetachedFromWindow(){
            if(ambientAnimator!=null){ambientAnimator.cancel();ambientAnimator=null;}
            super.onDetachedFromWindow();
        }
        @Override protected void onMeasure(int widthMeasureSpec,int heightMeasureSpec){
            int width=MeasureSpec.getSize(widthMeasureSpec);
            if(width<=0)width=dp(320);
            float worldHeight="snooker".equals(gameCode)?500f:520f;
            int desired=(int)(width*worldHeight/900f);
            int mode=MeasureSpec.getMode(heightMeasureSpec),limit=MeasureSpec.getSize(heightMeasureSpec);
            int height=mode==MeasureSpec.AT_MOST?Math.min(desired,limit):mode==MeasureSpec.EXACTLY?limit:desired;
            setMeasuredDimension(width,Math.max(dp(150),height));
        }
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            if("snooker".equals(gameCode))drawSnooker(canvas);else drawRacing(canvas);
        }
        private void drawSnooker(Canvas canvas) {
            float sx = getWidth() / 900f;
            float sy = getHeight() / 500f;
            canvas.save();
            canvas.scale(sx, sy);

            // Cinematic arena surround and a soft overhead pool-hall light.
            paint.setShader(new LinearGradient(0, 0, 0, 500,
                    new int[]{0xFF1B3B50, 0xFF0B1D2B, 0xFF06111C}, null,
                    Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, 900, 500, paint);
            paint.setShader(new RadialGradient(450, 230, 520,
                    new int[]{0x3A8FD2C0, 0x1486B9AA, 0x00000000},
                    new float[]{0f, .58f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, 900, 500, paint);
            paint.setShader(null);
            // Slow moving overhead reflection keeps the cloth alive between shots.
            float lightPhase=PrimeArcadeCanvas.phase();
            float lightX=390f+(float)Math.sin(lightPhase*Math.PI*2f)*155f;
            paint.setShader(new RadialGradient(lightX,128f,360f,
                    new int[]{0x287DF3D0,0x1456D9B9,0x00000000},
                    new float[]{0f,.54f,1f},Shader.TileMode.CLAMP));
            canvas.drawRoundRect(new RectF(38,42,862,458),13,13,paint);
            paint.setShader(null);

            // Layered walnut cabinet, brass inlay and deep emerald cushions.
            paint.setShader(new RadialGradient(450, 255, 480,
                    new int[]{0xAA000000, 0x00000000}, null, Shader.TileMode.CLAMP));
            canvas.drawOval(new RectF(5, 28, 895, 492), paint);
            paint.setShader(null);
            paint.setShader(new LinearGradient(0, 15, 0, 485,
                    new int[]{0xFFC58A51, 0xFF744326, 0xFF321D15}, null,
                    Shader.TileMode.CLAMP));
            canvas.drawRoundRect(new RectF(12, 15, 888, 485), 28, 28, paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2.4f);
            paint.setColor(0xFFEBCB91);
            canvas.drawRoundRect(new RectF(18, 21, 882, 479), 24, 24, paint);
            paint.setStrokeWidth(1f);
            paint.setColor(0x88FFF0C5);
            canvas.drawRoundRect(new RectF(24, 27, 876, 473), 20, 20, paint);
            paint.setStyle(Paint.Style.FILL);

            // Cushions and tournament-grade cloth.
            paint.setShader(new LinearGradient(0, 31, 0, 469,
                    new int[]{0xFF174C3D, 0xFF06291F, 0xFF0D3C2E}, null,
                    Shader.TileMode.CLAMP));
            canvas.drawRoundRect(new RectF(29, 31, 871, 469), 17, 17, paint);
            paint.setShader(null);
            paint.setShader(new LinearGradient(0, 42, 0, 458,
                    new int[]{0xFF1B986D, 0xFF08714D, 0xFF03432F}, null,
                    Shader.TileMode.CLAMP));
            canvas.drawRoundRect(new RectF(38, 42, 862, 458), 13, 13, paint);
            paint.setShader(null);

            // Fine felt grain: low-contrast strokes add surface depth without busy noise.
            paint.setColor(0x1458E5B4);
            paint.setStrokeWidth(.75f);
            for (int i = 0; i < 43; i++) {
                float x = 47 + i * 19f;
                canvas.drawLine(x, 50, x - 7, 450, paint);
            }
            paint.setColor(0x1059E4B0);
            for (int i = 0; i < 17; i++) {
                float y = 64 + i * 23f;
                canvas.drawLine(47, y, 853, y + 2, paint);
            }

            // Directional overhead illumination and fine cross-woven tournament felt.
            paint.setShader(new RadialGradient(380f,118f,520f,
                    new int[]{0x2678F4D4,0x0F52D3BC,0x00000000},
                    new float[]{0f,.56f,1f},Shader.TileMode.CLAMP));
            canvas.drawRoundRect(new RectF(38,42,862,458),13,13,paint);
            paint.setShader(null);
            paint.setColor(0x0FDCFFF0);
            paint.setStrokeWidth(.55f);
            for(int i=0;i<55;i++){
                float y=48+i*7.3f;
                canvas.drawLine(45,y,855,y+1.4f,paint);
            }
            paint.setColor(0x0C00130D);
            for(int i=0;i<48;i++){
                float x=48+i*17f;
                canvas.drawLine(x,48,x-3.5f,452,paint);
            }

            // Inner table lip, baulk line, D and the traditional table spots.
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2.2f);
            paint.setColor(0xB9DCE7CB);
            canvas.drawRoundRect(new RectF(37, 41, 863, 459), 13, 13, paint);
            paint.setStrokeWidth(1.65f);
            paint.setColor(0x8FE7F0D8);
            canvas.drawLine(275, 50, 275, 450, paint);
            canvas.drawArc(new RectF(215, 190, 335, 310), 90, 180, false, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xD6E8E8D2);
            canvas.drawCircle(450, 250, 3.4f, paint);
            canvas.drawCircle(275, 250, 3.0f, paint);
            canvas.drawCircle(275, 190, 2.3f, paint);
            canvas.drawCircle(275, 310, 2.3f, paint);

            // Brass rail sights, with matching top/bottom alignment.
            paint.setColor(0xFFE7C58C);
            for (int i = 0; i < 5; i++) {
                float x = 155 + i * 147.5f;
                canvas.drawCircle(x, 26.5f, 2.5f, paint);
                canvas.drawCircle(x, 473.5f, 2.5f, paint);
            }
            for (int i = 0; i < 2; i++) {
                float y = 154 + i * 192f;
                canvas.drawCircle(25.5f, y, 2.5f, paint);
                canvas.drawCircle(874.5f, y, 2.5f, paint);
            }

            for (float[] pocket : SNOOKER_POCKETS) {
                drawSnookerPocket(canvas, pocket[0], pocket[1]);
            }
            for (Ball ball : balls) {
                if (!ball.pocketed) drawSnookerBall(canvas, ball);
            }
            drawPocketAnimations(canvas);

            if (!moving && !finished && !balls.isEmpty()) {
                Ball cue = balls.get(0);
                drawSnookerAimGuide(canvas, cue);
                drawSnookerCue(canvas, cue);
            }

            // Readable premium HUD, kept within the table's upper rail.
            paint.setColor(0xE9092030);
            canvas.drawRoundRect(new RectF(49, 5, 353, 34), 9, 9, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.15f);
            paint.setColor(0xA9E8C78C);
            canvas.drawRoundRect(new RectF(49, 5, 353, 34), 9, 9, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFFF2D49A);
            paint.setTextSize(13.5f);
            paint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            canvas.drawText("PRIME TRADE  /  8-BALL POOL PRO", 62, 24, paint);

            paint.setColor(0xE9092030);
            canvas.drawRoundRect(new RectF(654, 5, 851, 34), 9, 9, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.05f);
            paint.setColor(0x887FE3C2);
            canvas.drawRoundRect(new RectF(654, 5, 851, 34), 9, 9, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFFD4F5E6);
            paint.setTextSize(12f);
            canvas.drawText("FRAME " + level + "/10  ·  POTTED " + potted, 666, 24, paint);
            canvas.restore();
        }

        private void drawSnookerPocket(Canvas canvas, float x, float y) {
            paint.setShader(new RadialGradient(x - 5f, y - 6f, 27f,
                    new int[]{0xFFFFDCA4, 0xFFC28C52, 0xFF5B321D},
                    new float[]{0f, .68f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawCircle(x, y, 23.5f, paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.7f);
            paint.setColor(0xFFD7AD75);
            canvas.drawCircle(x, y, 20.5f, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new RadialGradient(x - 3f, y - 4f, 20f,
                    new int[]{0xFF000307, 0xFF02090C, 0xFF1A120E},
                    new float[]{0f, .72f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawCircle(x, y, 18.2f, paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.4f);
            paint.setColor(0xB8D6B17A);
            canvas.drawCircle(x,y,17.3f,paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new RadialGradient(x+2f,y+4f,16f,
                    new int[]{0xFF000000,0xFF010304,0xFF11191A},
                    new float[]{0f,.7f,1f},Shader.TileMode.CLAMP));
            canvas.drawCircle(x,y,15.4f,paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.0f);
            paint.setColor(0x77FFF0CC);
            canvas.drawArc(new RectF(x-20.2f,y-20.2f,x+20.2f,y+20.2f),205,112,false,paint);
            paint.setStyle(Paint.Style.FILL);
        }

        private void drawSnookerBall(Canvas canvas, Ball ball) {
            // Fuller visual shell only; the original collision radius remains untouched.
            float r = ball.r * 1.12f;
            float x = ball.previousX + (ball.x - ball.previousX) * snookerRenderAlpha;
            float y = ball.previousY + (ball.y - ball.previousY) * snookerRenderAlpha;
            float spin=ball.rollAngle;
            paint.setShader(new RadialGradient(x, y + r * .62f, r * 1.48f,
                    new int[]{0x8200060A, 0x4600060A, 0x0000060A},
                    new float[]{0f, .58f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawOval(new RectF(x - r * 1.32f, y + r * .25f,
                    x + r * 1.32f, y + r * 1.20f), paint);
            paint.setShader(null);

            int highlight = blendBallColor(ball.color, Color.WHITE, .72f);
            int shade = darkenBallColor(ball.color, .30f);
            paint.setShader(new RadialGradient(x - r * (.40f-(float)Math.cos(spin)*.04f),
                    y - r * (.46f-(float)Math.sin(spin)*.04f), r * 1.7f,
                    new int[]{0xFFFFFFFF, highlight, ball.color, shade},
                    new float[]{0f, .20f, .61f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawCircle(x, y, r, paint);
            paint.setShader(null);

            canvas.save();
            Path ballClip=new Path();
            ballClip.addCircle(x,y,r,Path.Direction.CW);
            canvas.clipPath(ballClip);
            if(ball.number>=9){
                canvas.save();
                canvas.rotate((float)Math.toDegrees(spin*.48f),x,y);
                paint.setShader(new LinearGradient(x-r,y-r*.4f,x+r,y+r*.4f,
                        new int[]{0xFFFCFCF8,0xFFEEECE4,0xFFFFFFFF},
                        null,Shader.TileMode.CLAMP));
                canvas.drawRect(x-r*1.3f,y-r*.38f,x+r*1.3f,y+r*.38f,paint);
                paint.setShader(null);
                paint.setColor(0x5A252B31);
                paint.setStrokeWidth(Math.max(.45f,r*.035f));
                canvas.drawLine(x-r,y-r*.38f,x+r,y-r*.38f,paint);
                canvas.drawLine(x-r,y+r*.38f,x+r,y+r*.38f,paint);
                canvas.restore();
            }
            if(!ball.cue && ball.number>0){
                paint.setShader(new RadialGradient(x-r*.18f,y-r*.22f,r*.65f,
                        new int[]{0xFFFFFFFF,0xFFF3F0E6,0xFFD2D0C7},
                        null,Shader.TileMode.CLAMP));
                canvas.drawCircle(x,y,r*.43f,paint);
                paint.setShader(null);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Math.max(.55f,r*.035f));
                paint.setColor(0xA94A5055);
                canvas.drawCircle(x,y,r*.43f,paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0xFF18222C);
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTypeface(android.graphics.Typeface.create("sans-serif-condensed",android.graphics.Typeface.BOLD));
                paint.setTextSize(r*.82f);
                Paint.FontMetrics fm=paint.getFontMetrics();
                canvas.drawText(String.valueOf(ball.number),x,y-(fm.ascent+fm.descent)*.5f,paint);
                paint.setTextAlign(Paint.Align.LEFT);
            }
            canvas.restore();

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(.65f,r*.055f));
            paint.setColor(0xBFFFFFFF);
            canvas.drawCircle(x,y,r-.35f,paint);
            paint.setStrokeWidth(Math.max(.5f,r*.025f));
            paint.setColor(0x6AFFFFFF);
            canvas.drawArc(new RectF(x-r*.78f,y-r*.78f,x+r*.78f,y+r*.78f),
                    196f+(float)Math.atan2(ball.vy,ball.vx)*18f+(float)Math.toDegrees(spin*.16f),
                    64f,false,paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xEFFFFFFF);
            canvas.drawCircle(x-r*(.34f-(float)Math.cos(spin)*.05f),
                    y-r*(.39f-(float)Math.sin(spin)*.05f),r*.16f,paint);
            paint.setColor(0x70FFFFFF);
            canvas.drawOval(new RectF(x-r*.49f,y-r*.66f,x+r*.02f,y-r*.51f),paint);
            paint.setColor(0x2AFFFFFF);
            canvas.drawCircle(x+r*.40f,y+r*.33f,r*.11f,paint);
        }

        private void drawPocketAnimations(Canvas canvas) {
            long now=android.os.SystemClock.uptimeMillis();
            for(int i=pocketAnimations.size()-1;i>=0;i--){
                SnookerPocketAnimation fx=pocketAnimations.get(i);
                float t=Math.max(0f,Math.min(1f,(now-fx.startedAtMs)/380f));
                if(t>=1f){pocketAnimations.remove(i);continue;}
                float eased=t*t*(3f-2f*t);
                fx.ball.x=fx.startX+(fx.pocketX-fx.startX)*eased;
                fx.ball.y=fx.startY+(fx.pocketY-fx.startY)*eased;
                fx.ball.previousX=fx.ball.x;fx.ball.previousY=fx.ball.y;
                fx.ball.r=11f*(1f-.84f*eased);
                drawSnookerBall(canvas,fx.ball);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2.1f*(1f-t));
                paint.setColor(fx.ball.number==8?0xBFF2D28D:0x7F8CF3CB);
                canvas.drawCircle(fx.pocketX,fx.pocketY,22f+9f*eased,paint);
                paint.setStyle(Paint.Style.FILL);
            }
        }

        private int blendBallColor(int base, int overlay, float amount) {
            float keep = 1f - amount;
            return Color.rgb(
                    Math.round(Color.red(base) * keep + Color.red(overlay) * amount),
                    Math.round(Color.green(base) * keep + Color.green(overlay) * amount),
                    Math.round(Color.blue(base) * keep + Color.blue(overlay) * amount));
        }

        private int darkenBallColor(int color, float factor) {
            return Color.rgb(Math.round(Color.red(color) * factor),
                    Math.round(Color.green(color) * factor),
                    Math.round(Color.blue(color) * factor));
        }

        private void drawSnookerCue(Canvas canvas, Ball cue) {
            float dx = (float) Math.cos(aimAngle);
            float dy = (float) Math.sin(aimAngle);
            float nx = -dy;
            float ny = dx;
            float backX = cue.x - dx * 158f;
            float backY = cue.y - dy * 158f;
            float tipX = cue.x - dx * 17f;
            float tipY = cue.y - dy * 17f;

            Path shaft = new Path();
            shaft.moveTo(backX + nx * 4.7f, backY + ny * 4.7f);
            shaft.lineTo(tipX + nx * 1.55f, tipY + ny * 1.55f);
            shaft.lineTo(tipX - nx * 1.55f, tipY - ny * 1.55f);
            shaft.lineTo(backX - nx * 4.7f, backY - ny * 4.7f);
            shaft.close();
            paint.setShader(new LinearGradient(backX, backY, tipX, tipY,
                    new int[]{0xFF3D2114, 0xFFB9854C, 0xFFE6D0A4, 0xFF9D693C},
                    new float[]{0f, .36f, .7f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawPath(shaft, paint);
            paint.setShader(null);

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(1f);
            paint.setColor(0xAFFFF4D8);
            canvas.drawLine(backX + nx * 2f, backY + ny * 2f,
                    tipX + nx * .6f, tipY + ny * .6f, paint);
            paint.setStrokeWidth(5.5f);
            paint.setColor(0xFF442A1C);
            canvas.drawLine(backX, backY, backX - dx * 9f, backY - dy * 9f, paint);
            paint.setStrokeWidth(2.2f);
            paint.setColor(0xFFC8A36B);
            canvas.drawLine(cue.x - dx * 23f, cue.y - dy * 23f,
                    cue.x - dx * 17f, cue.y - dy * 17f, paint);
            paint.setStrokeCap(Paint.Cap.BUTT);
            paint.setStyle(Paint.Style.FILL);
        }

        private void drawSnookerAimGuide(Canvas canvas, Ball cue) {
            float dx = (float) Math.cos(aimAngle);
            float dy = (float) Math.sin(aimAngle);
            int guideColor = 0xFF65F0C1;
            paint.setStrokeCap(Paint.Cap.ROUND);

            if (assistedAim && aimSolution != null && selectedTargetBallIndex > 0
                    && selectedTargetBallIndex < balls.size()
                    && selectedPocketIndex >= 0 && selectedPocketIndex < SNOOKER_POCKETS.length) {
                Ball target = balls.get(selectedTargetBallIndex);
                boolean clear = aimSolution.approachForward && aimSolution.cuePathClear
                        && aimSolution.objectPathClear;
                guideColor = clear ? 0xFF62F0B8 : 0xFFFF6D72;
                float pocketX = SNOOKER_POCKETS[selectedPocketIndex][0];
                float pocketY = SNOOKER_POCKETS[selectedPocketIndex][1];

                // Soft luminous underlay plus a crisp dashed centre line for both shot segments.
                paint.setColor(clear ? 0x405FFFC5 : 0x40FF6068);
                paint.setStrokeWidth(8f);
                canvas.drawLine(cue.x + dx * 14f, cue.y + dy * 14f,
                        aimSolution.ghostX, aimSolution.ghostY, paint);
                paint.setColor(guideColor);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2.4f);
                paint.setPathEffect(new android.graphics.DashPathEffect(new float[]{8f, 5f}, 0));
                canvas.drawLine(cue.x + dx * 14f, cue.y + dy * 14f,
                        aimSolution.ghostX, aimSolution.ghostY, paint);
                paint.setColor(aimSolution.objectPathClear ? 0xFF72F0B6 : 0xFFFF7777);
                paint.setStrokeWidth(2.6f);
                canvas.drawLine(target.x, target.y, pocketX, pocketY, paint);
                paint.setPathEffect(null);
                paint.setStyle(Paint.Style.FILL);

                // Ghost-ball contact circle, crosshair and target/pocket focus rings.
                paint.setColor(0x2CEBFFF6);
                canvas.drawCircle(aimSolution.ghostX, aimSolution.ghostY, target.r + 5f, paint);
                paint.setColor(0xFFE9FFF8);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2.2f);
                canvas.drawCircle(aimSolution.ghostX, aimSolution.ghostY, target.r + 1.2f, paint);
                canvas.drawLine(aimSolution.ghostX - 5f, aimSolution.ghostY,
                        aimSolution.ghostX + 5f, aimSolution.ghostY, paint);
                canvas.drawLine(aimSolution.ghostX, aimSolution.ghostY - 5f,
                        aimSolution.ghostX, aimSolution.ghostY + 5f, paint);
                paint.setColor(guideColor);
                paint.setStrokeWidth(2.8f);
                canvas.drawCircle(target.x, target.y, target.r + 6.2f, paint);
                paint.setColor(0xFFFFE2A5);
                paint.setStrokeWidth(3f);
                canvas.drawCircle(pocketX, pocketY, 25f, paint);
                paint.setStyle(Paint.Style.FILL);

                float arrowAngle = (float) Math.atan2(pocketY - target.y, pocketX - target.x);
                drawAimArrow(canvas, pocketX, pocketY, arrowAngle, 12f, 6f, 0xFFFFE2A5);

                paint.setColor(0xFFF5F8F4);
                paint.setTextSize(10.5f);
                paint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                canvas.drawText("GHOST CONTACT", aimSolution.ghostX + 13f,
                        aimSolution.ghostY - 10f, paint);
                canvas.drawText("POCKET " + (selectedPocketIndex + 1), pocketX + 15f,
                        pocketY + 12f, paint);
            } else {
                float distance = rayDistanceToFirstContact(cue, dx, dy);
                float endX = cue.x + dx * distance;
                float endY = cue.y + dy * distance;
                paint.setColor(0x33F9EACD);
                paint.setStrokeWidth(7f);
                canvas.drawLine(cue.x + dx * 15f, cue.y + dy * 15f, endX, endY, paint);
                paint.setColor(0xE8F9EACD);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2f);
                paint.setPathEffect(new android.graphics.DashPathEffect(new float[]{7f, 6f}, 0));
                canvas.drawLine(cue.x + dx * 15f, cue.y + dy * 15f, endX, endY, paint);
                paint.setPathEffect(null);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0xFFFFE0A2);
                canvas.drawCircle(endX, endY, 4f, paint);
                paint.setColor(0x88FFE0A2);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1.7f);
                canvas.drawCircle(endX, endY, 8f, paint);
                paint.setStyle(Paint.Style.FILL);
                if (selectedTargetBallIndex > 0 && selectedTargetBallIndex < balls.size()) {
                    Ball target = balls.get(selectedTargetBallIndex);
                    paint.setColor(0xFFFFE0A2);
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(2.8f);
                    canvas.drawCircle(target.x, target.y, target.r + 6f, paint);
                    paint.setStyle(Paint.Style.FILL);
                }
            }
            paint.setStrokeCap(Paint.Cap.BUTT);
        }

        private void drawAimArrow(Canvas canvas, float x, float y, float angle,
                                  float length, float halfWidth, int color) {
            float ux = (float) Math.cos(angle);
            float uy = (float) Math.sin(angle);
            float nx = -uy;
            float ny = ux;
            Path arrow = new Path();
            arrow.moveTo(x, y);
            arrow.lineTo(x - ux * length + nx * halfWidth,
                    y - uy * length + ny * halfWidth);
            arrow.lineTo(x - ux * length - nx * halfWidth,
                    y - uy * length - ny * halfWidth);
            arrow.close();
            paint.setColor(color);
            canvas.drawPath(arrow, paint);
        }

        private float rayDistanceToFirstContact(Ball cue, float dx, float dy) {
            float limit = Float.MAX_VALUE;
            float minX = 54f + cue.r, maxX = 846f - cue.r;
            float minY = 58f + cue.r, maxY = 442f - cue.r;
            if (dx > .0001f) limit = Math.min(limit, (maxX - cue.x) / dx);
            else if (dx < -.0001f) limit = Math.min(limit, (minX - cue.x) / dx);
            if (dy > .0001f) limit = Math.min(limit, (maxY - cue.y) / dy);
            else if (dy < -.0001f) limit = Math.min(limit, (minY - cue.y) / dy);

            for (int i = 1; i < balls.size(); i++) {
                Ball other = balls.get(i);
                if (other.pocketed) continue;
                float rx = other.x - cue.x, ry = other.y - cue.y;
                float projection = rx * dx + ry * dy;
                if (projection <= 0f) continue;
                float perpendicularSquared = rx * rx + ry * ry - projection * projection;
                float radius = cue.r + other.r;
                if (perpendicularSquared >= radius * radius) continue;
                float entry = projection - (float)Math.sqrt(Math.max(0f,
                        radius * radius - perpendicularSquared));
                if (entry > 0f) limit = Math.min(limit, entry);
            }
            if (!Float.isFinite(limit) || limit < 0f) return 175f;
            return clamp(limit, 24f, 790f);
        }

        private void drawRacing(Canvas canvas){
            float sx=getWidth()/900f,sy=getHeight()/520f;
            float phase=PrimeArcadeCanvas.phase();
            canvas.save();
            canvas.scale(sx,sy);

            // Night-time international street circuit: depth, skyline, floodlights and asphalt.
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(0,0,0,520,
                    new int[]{0xFF07152C,0xFF153B59,0xFF0C273B,0xFF061522},
                    new float[]{0f,.36f,.72f,1f},Shader.TileMode.CLAMP));
            canvas.drawRect(0,0,900,520,paint);paint.setShader(null);
            paint.setShader(new RadialGradient(450,155,560,
                    new int[]{0x6655BFEA,0x2232A5BA,0x00000000},
                    new float[]{0f,.58f,1f},Shader.TileMode.CLAMP));
            canvas.drawRect(0,0,900,520,paint);paint.setShader(null);

            // City skyline silhouettes and animated glass-window reflections.
            for(int i=0;i<19;i++){
                float x=i*51f-12f;
                float bw=29+(i%4)*7;
                float bh=75+(i*37%112);
                paint.setShader(new LinearGradient(0,180-bh,0,185,
                        new int[]{0xFF142B42,0xFF0B1C30},null,Shader.TileMode.CLAMP));
                canvas.drawRect(x,180-bh,x+bw,188,paint);paint.setShader(null);
                for(int row=0;row<4;row++)for(int col=0;col<2;col++){
                    int alpha=42+((i*7+row*11+col*17)%50);
                    paint.setColor((alpha<<24)|(i%3==0?0x00EBCB83:i%3==1?0x0075DDF2:0x0084D8C3));
                    canvas.drawRoundRect(new RectF(x+5+col*11,180-bh+12+row*17,
                            x+9+col*11,180-bh+18+row*17),1.5f,1.5f,paint);
                }
            }

            // Tall circuit barriers behind the road.
            paint.setShader(new LinearGradient(0,0,0,520,
                    new int[]{0xFF1C526A,0xFF0C2B40,0xFF081C2A},null,Shader.TileMode.CLAMP));
            canvas.drawRect(0,178,900,520,paint);paint.setShader(null);
            for(int i=0;i<14;i++){
                float y=190+i*25f;
                paint.setColor(i%2==0?0xFF23647C:0xFF12394E);
                canvas.drawRect(0,y,900,y+2,paint);
            }

            // Broad three-lane circuit with dark tarmac, lane reflectors and race kerbs.
            Path road=new Path();
            road.moveTo(292,0);road.lineTo(608,0);road.lineTo(884,520);road.lineTo(16,520);road.close();
            paint.setShader(new LinearGradient(0,0,0,520,
                    new int[]{0xFF303E4D,0xFF202C39,0xFF151F2B},null,Shader.TileMode.CLAMP));
            canvas.drawPath(road,paint);paint.setShader(null);

            Path leftShoulder=new Path();leftShoulder.moveTo(292,0);leftShoulder.lineTo(310,0);leftShoulder.lineTo(69,520);leftShoulder.lineTo(16,520);leftShoulder.close();
            Path rightShoulder=new Path();rightShoulder.moveTo(590,0);rightShoulder.lineTo(608,0);rightShoulder.lineTo(884,520);rightShoulder.lineTo(831,520);rightShoulder.close();
            paint.setShader(new LinearGradient(0,0,0,520,new int[]{0xFF1A3547,0xFF0D1D2B},null,Shader.TileMode.CLAMP));
            canvas.drawPath(leftShoulder,paint);canvas.drawPath(rightShoulder,paint);paint.setShader(null);

            // Luminous edge strips and segmented red/ivory kerb paint.
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(5f);paint.setColor(0xFF8CD5E4);
            canvas.drawLine(292,0,16,520,paint);canvas.drawLine(608,0,884,520,paint);
            paint.setStrokeWidth(1.3f);paint.setColor(0xA8F4D18A);
            canvas.drawLine(299,0,26,520,paint);canvas.drawLine(601,0,874,520,paint);
            paint.setStyle(Paint.Style.FILL);
            for(int i=0;i<28;i++){
                float y=(i*28f+roadOffset*1.15f)%560f;
                float t=y/520f;
                float leftX=292-276*t,rightX=608+276*t;
                float width=3.2f+t*5.2f;
                paint.setColor(i%2==0?0xFFE5E9E4:0xFFD34D54);
                canvas.drawRoundRect(new RectF(leftX-width,y,leftX,y+11+t*7),1,1,paint);
                canvas.drawRoundRect(new RectF(rightX,y,rightX+width,y+11+t*7),1,1,paint);
            }

            // Broken lane marks grow toward the player to reinforce forward speed.
            for(int laneIndex=0;laneIndex<2;laneIndex++){
                float topX=397+laneIndex*106;
                float bottomX=450;
                for(int i=0;i<17;i++){
                    float y=(i*45f+roadOffset*1.32f)%570f;
                    float z=y/520f;
                    float x=topX+(bottomX-topX)*z;
                    float half=1.1f+z*2.2f;
                    float len=13+z*18;
                    paint.setColor(0x668DD6E7);
                    canvas.drawRoundRect(new RectF(x-half,y,x+half,Math.min(520,y+len)),half,half,paint);
                }
            }

            // Asphalt microtexture and lateral light trails; density is bounded for the device renderer.
            for(int i=0;i<64;i++){
                float y=(i*17f+roadOffset*2.4f)%520f;
                float z=y/520f;
                float x=450+((i*97)%121-60)*(0.45f+z*.72f);
                paint.setColor(i%3==0?0x227DA3B2:0x126F8995);
                paint.setStrokeWidth(.6f+z*.7f);
                canvas.drawLine(x,y,x+(i%2==0?1:-1)*(3+z*5),y+2+z*4,paint);
            }

            // Overhead gantries, spotlights and distant race marshals.
            for(int i=0;i<4;i++){
                float y=54+i*36f;
                float half=74+i*29;
                paint.setColor(0x667DB9CF);paint.setStrokeWidth(2.2f+i*.6f);
                canvas.drawLine(450-half,y,450+half,y,paint);
                paint.setShader(new RadialGradient(450-half,y+2,22+i*5,
                        new int[]{0x44B8F6FF,0x00B8F6FF},null,Shader.TileMode.CLAMP));
                canvas.drawCircle(450-half,y+2,22+i*5,paint);
                canvas.drawCircle(450+half,y+2,22+i*5,paint);paint.setShader(null);
            }

            // Rival traffic and credits, scaled by perspective.
            float[] laneX={292,450,608};
            for(RoadObject obj:roadObjects){
                float scale=.55f+Math.max(0,obj.y/520f)*.55f;
                float x=laneX[obj.lane];
                if(obj.coin){
                    float pulse=.84f+.16f*(float)Math.sin(phase*6.28318f+obj.y*.02f);
                    float radius=13*scale*pulse;
                    paint.setShader(new RadialGradient(x-radius*.24f,obj.y-radius*.28f,radius*1.45f,
                            new int[]{0xFFFFF4B8,0xFFFFC94F,0xFFD47C25,0x803D230A},
                            new float[]{0f,.34f,.76f,1f},Shader.TileMode.CLAMP));
                    canvas.drawCircle(x,obj.y,radius,paint);paint.setShader(null);
                    paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2f*scale);paint.setColor(0xFFFFE7A0);
                    canvas.drawCircle(x,obj.y,radius*.78f,paint);paint.setStyle(Paint.Style.FILL);
                    paint.setColor(0xFF63451A);paint.setTextSize(9*scale);paint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                    paint.setTextAlign(Paint.Align.CENTER);canvas.drawText("PT",x,obj.y+3.2f*scale,paint);paint.setTextAlign(Paint.Align.LEFT);
                }else drawCar(canvas,x,obj.y,obj.color,false,scale);
            }
            drawCar(canvas,laneX[lane],423,0xFF13BCE9,true,1.12f);

            // Boost reserve is shown as atmospheric speed ribbons; input/physics stays unchanged.
            for(int i=0;i<7;i++){
                float x=115+i*102f+(float)Math.sin(phase*6.28318f+i)*9f;
                float y=(i*83f+roadOffset*3.2f)%520f;
                paint.setColor(boost>25?0x2638D9F1:0x1238D9F1);
                paint.setStrokeWidth(boost>25?2f:1f);
                canvas.drawLine(x,y,x+(lane-1)*5,y+16,paint);
            }

            // Glass HUD plates with level, distance, score, lives and boost meter.
            paint.setShader(new LinearGradient(18,14,315,108,
                    new int[]{0xEF07182B,0xD9183D55,0xEF061728},null,Shader.TileMode.CLAMP));
            canvas.drawRoundRect(new RectF(18,14,320,112),17,17,paint);paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.3f);paint.setColor(0x9B88D9E5);
            canvas.drawRoundRect(new RectF(18,14,320,112),17,17,paint);paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFF9CE7EA);paint.setTextSize(10);paint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            canvas.drawText("PRIME TRADE  /  NIGHT CIRCUIT",34,35,paint);
            paint.setColor(Color.WHITE);paint.setTextSize(17);canvas.drawText("STAGE "+level+" / 20",34,62,paint);
            paint.setColor(0xFFF2D18B);paint.setTextSize(12);canvas.drawText("DISTANCE "+(int)distance+" m",34,83,paint);
            paint.setColor(0xFFAAC7D4);paint.setTextSize(9);canvas.drawText("SCORE "+score,34,99,paint);

            paint.setShader(new LinearGradient(680,14,880,108,
                    new int[]{0xEF07182B,0xD9183D55,0xEF061728},null,Shader.TileMode.CLAMP));
            canvas.drawRoundRect(new RectF(680,14,882,112),17,17,paint);paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.3f);paint.setColor(0x887BD7E5);
            canvas.drawRoundRect(new RectF(680,14,882,112),17,17,paint);paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFFD8EAF1);paint.setTextSize(10);paint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            canvas.drawText("RACE TELEMETRY",696,35,paint);
            paint.setColor(Color.WHITE);paint.setTextSize(14);canvas.drawText("LIVES  "+lives,696,57,paint);
            paint.setColor(0xFFFFE08B);canvas.drawText("CREDITS  "+coins,696,78,paint);
            paint.setColor(0xFFB8E9FF);canvas.drawText("BOOST  "+(int)boost+"%",696,99,paint);
            paint.setColor(0xFF19394B);canvas.drawRoundRect(new RectF(786,89,865,98),4,4,paint);
            paint.setColor(0xFF59D9E9);canvas.drawRoundRect(new RectF(786,89,786+79*clamp(boost,0,100)/100f,98),4,4,paint);

            paint.setColor(0xFFB7E0E7);paint.setTextSize(8);paint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("THREE-LANE STREET CIRCUIT",450,18,paint);
            paint.setTextAlign(Paint.Align.LEFT);

            if(finished){
                paint.setColor(0xE506121F);canvas.drawRoundRect(new RectF(185,166,715,352),23,23,paint);
                paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.7f);paint.setColor(0xFFE8CC91);
                canvas.drawRoundRect(new RectF(185,166,715,352),23,23,paint);paint.setStyle(Paint.Style.FILL);
                paint.setColor(GOLD);paint.setTextSize(28);paint.setTextAlign(Paint.Align.CENTER);paint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                canvas.drawText(lives>0?"STAGE COMPLETE":"RACE OVER",450,231,paint);
                paint.setColor(Color.WHITE);paint.setTextSize(17);canvas.drawText("SCORE  "+score+"  ·  "+(int)distance+" M",450,270,paint);
                paint.setColor(0xFFBBD4DF);paint.setTextSize(10);canvas.drawText(lives>0?"PRO DRIVER · NEXT CIRCUIT UNLOCKED":"REPAIR YOUR CAR · RETRY THE STAGE",450,300,paint);
                paint.setTextAlign(Paint.Align.LEFT);
            }
            if(paused){
                paint.setColor(0xDA06121F);canvas.drawRoundRect(new RectF(250,190,650,320),20,20,paint);
                paint.setColor(GOLD);paint.setTextSize(28);paint.setTextAlign(Paint.Align.CENTER);canvas.drawText("PAUSED",450,255,paint);paint.setTextAlign(Paint.Align.LEFT);
            }
            canvas.restore();
        }

        private void drawCar(Canvas canvas,float x,float y,int color,boolean player,float scale){
            canvas.save();
            canvas.translate(x,y);
            canvas.scale(scale,scale);

            // Ground contact, tyres and diffuse underglow.
            paint.setShader(new RadialGradient(0,13,55,
                    new int[]{player?0x8860E8FF:0x665CAFCB,0x33000815,0x00000815},
                    new float[]{0f,.55f,1f},Shader.TileMode.CLAMP));
            canvas.drawOval(new RectF(-48,-40,48,47),paint);paint.setShader(null);
            paint.setColor(0xAA020A12);canvas.drawOval(new RectF(-41,17,41,48),paint);

            // Four wide tyres with animated tread and machined metal hubs.
            float wheelSpin=(distance*7.5f)%360f;
            for(int side:new int[]{-1,1})for(int axle:new int[]{-1,1}){
                float tx=side*32,ty=axle*17;
                canvas.save();canvas.rotate(wheelSpin*(side<0?-1:1),tx,ty);
                paint.setColor(0xFF050A10);canvas.drawRoundRect(new RectF(tx-7,ty-11,tx+7,ty+11),4,4,paint);
                paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.2f);paint.setColor(0xFF697B88);
                canvas.drawRoundRect(new RectF(tx-5.2f,ty-8.5f,tx+5.2f,ty+8.5f),3,3,paint);
                paint.setStyle(Paint.Style.FILL);paint.setColor(0xFFB9CBD1);canvas.drawCircle(tx,ty,3.4f,paint);
                paint.setColor(0xFF44535D);paint.setStrokeWidth(.8f);
                for(int spoke=0;spoke<6;spoke++){
                    double a=spoke*Math.PI/3d;
                    canvas.drawLine(tx,ty,tx+(float)Math.cos(a)*2.9f,ty+(float)Math.sin(a)*2.9f,paint);
                }
                paint.setColor(0xFF44535D);canvas.drawCircle(tx,ty,1.35f,paint);
                canvas.restore();
            }

            // Sculpted aerodynamic body shell with a pronounced nose and rear deck.
            Path shell=new Path();
            shell.moveTo(-17,-50);shell.quadTo(0,-57,17,-50);
            shell.lineTo(29,-34);shell.quadTo(36,-19,34,4);
            shell.lineTo(29,37);shell.quadTo(0,45,-29,37);
            shell.lineTo(-34,4);shell.quadTo(-36,-19,-29,-34);shell.close();
            paint.setShader(new LinearGradient(-30,-48,31,40,
                    new int[]{player?0xFFE1FCFF:Color.WHITE,color,
                            player?0xFF047EAF:0xFF21364A,0xFF07121F},
                    new float[]{0f,.22f,.72f,1f},Shader.TileMode.CLAMP));
            canvas.drawPath(shell,paint);paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.3f);
            paint.setColor(player?0xCCB8F7FF:0x99FFFFFF);canvas.drawPath(shell,paint);paint.setStyle(Paint.Style.FILL);

            // Shoulder/fender contour, bonnet highlights and central racing stripe.
            paint.setColor(0x3AFFFFFF);paint.setStrokeWidth(2.4f);paint.setStyle(Paint.Style.STROKE);
            canvas.drawLine(-25,-29,-28,14,paint);canvas.drawLine(25,-29,28,14,paint);paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(-18,-42,18,-5,
                    new int[]{0xAAFFFFFF,0x44FFFFFF,0x00FFFFFF},null,Shader.TileMode.CLAMP));
            Path bonnet=new Path();bonnet.moveTo(-18,-43);bonnet.quadTo(0,-49,18,-43);
            bonnet.lineTo(21,-12);bonnet.quadTo(0,-4,-21,-12);bonnet.close();canvas.drawPath(bonnet,paint);paint.setShader(null);

            // Panoramic blue-tinted glass, divided windscreen and a rear window.
            paint.setShader(new LinearGradient(-22,-31,20,23,
                    new int[]{0xFFE2F7FF,0xFF5D99B2,0xFF122D44,0xFF081625},
                    new float[]{0f,.25f,.68f,1f},Shader.TileMode.CLAMP));
            Path windscreen=new Path();windscreen.moveTo(-20,-31);windscreen.quadTo(0,-39,20,-31);
            windscreen.lineTo(18,-7);windscreen.quadTo(0,-2,-18,-7);windscreen.close();canvas.drawPath(windscreen,paint);
            Path rearGlass=new Path();rearGlass.moveTo(-17,12);rearGlass.quadTo(0,5,17,12);
            rearGlass.lineTo(14,27);rearGlass.quadTo(0,31,-14,27);rearGlass.close();canvas.drawPath(rearGlass,paint);
            paint.setShader(null);
            paint.setColor(0xAAE8F7F5);paint.setStrokeWidth(1.2f);paint.setStyle(Paint.Style.STROKE);
            canvas.drawLine(0,-32,0,-8,paint);canvas.drawLine(0,13,0,27,paint);paint.setStyle(Paint.Style.FILL);

            // Front splitter, rear diffuser, side mirrors and LED lamps.
            paint.setColor(0xFF0A1724);canvas.drawRoundRect(new RectF(-28,-48,28,-42),3,3,paint);
            paint.setColor(0xFF192733);canvas.drawRoundRect(new RectF(-28,36,28,43),3,3,paint);
            for(int side:new int[]{-1,1}){
                paint.setColor(0xFFD9F6FF);canvas.drawRoundRect(new RectF(side*18-5,-46,side*18+5,-42),2,2,paint);
                paint.setColor(0xFFFF5264);canvas.drawRoundRect(new RectF(side*18-5,34,side*18+5,39),2,2,paint);
                paint.setColor(0xFF25394B);canvas.drawRoundRect(new RectF(side*29-3,-24,side*29+4,-12),2,2,paint);
            }
            if(player){
                paint.setColor(0xFFFFD78B);paint.setTextSize(6.5f);paint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                paint.setTextAlign(Paint.Align.CENTER);canvas.drawText("PRIME GT",0,8,paint);paint.setTextAlign(Paint.Align.LEFT);
                paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.6f);paint.setColor(0xAAE4FAFF);
                canvas.drawRoundRect(new RectF(-33,-52,33,46),12,12,paint);paint.setStyle(Paint.Style.FILL);
                paint.setShader(new RadialGradient(0,-49,43,
                        new int[]{0x50D9F8FF,0x1B7ED7F4,0x00000000},
                        new float[]{0f,.48f,1f},Shader.TileMode.CLAMP));
                canvas.drawOval(new RectF(-35,-89,35,-37),paint);paint.setShader(null);
                if(moving && boost<99.5f && boost>0f && !finished){
                    float pulse=.78f+.22f*(float)Math.sin(PrimeArcadeCanvas.phase()*Math.PI*8f);
                    paint.setShader(new RadialGradient(0,48,31,
                            new int[]{0xBB72E8FF,0x6663CFF4,0x00000000},
                            new float[]{0f,.42f,1f},Shader.TileMode.CLAMP));
                    canvas.drawOval(new RectF(-17,37,17,65*pulse),paint);paint.setShader(null);
                    Path flame=new Path();flame.moveTo(-9,39);flame.quadTo(-2,47*pulse,0,65*pulse);
                    flame.quadTo(3,48*pulse,9,39);flame.close();
                    paint.setShader(new LinearGradient(0,39,0,65,
                            new int[]{0xFFE7FFFF,0xFF5EE5FF,0x002A85CF},
                            null,Shader.TileMode.CLAMP));
                    canvas.drawPath(flame,paint);paint.setShader(null);
                }
            }
            canvas.restore();
        }

        @Override public boolean onTouchEvent(MotionEvent event){
            if("snooker".equals(gameCode)){
                if(event.getAction()==MotionEvent.ACTION_UP&&!moving&&!finished){
                    float x=event.getX()*900f/Math.max(1,getWidth());
                    float y=event.getY()*500f/Math.max(1,getHeight());
                    Ball cue=balls.isEmpty()?null:balls.get(0);
                    if(cue==null||cue.pocketed)return true;

                    int pocketIndex=nearestPocketIndex(x,y);
                    if(pocketIndex>=0){
                        int targetIndex=selectedTargetBallIndex>0
                                ? selectedTargetBallIndex : findBestTargetForPocket(pocketIndex);
                        if(targetIndex>0){
                            applyPocketAim(targetIndex,pocketIndex);
                        }else{
                            setMessage("No available target ball. Reset the rack or choose another pocket.");
                        }
                        invalidate();
                        return true;
                    }

                    int targetIndex=nearestObjectBallIndex(x,y);
                    if(targetIndex>0){
                        Ball tapped=balls.get(targetIndex);
                        if(tapped.number==8 && !isLegalEightBall()){
                            setMessage("BLACK 8-BALL LOCKED · Clear your assigned group before aiming at the black.");
                            invalidate();
                            return true;
                        }
                        selectedTargetBallIndex=targetIndex;
                        selectedPocketIndex=-1;
                        assistedAim=false;
                        aimSolution=null;
                        updateAimReadout();
                        setMessage("TARGET "+ballColourName(balls.get(targetIndex))
                                +" SELECTED · Now tap one of the six pockets.");
                        invalidate();
                        return true;
                    }

                    selectedTargetBallIndex=-1;
                    selectedPocketIndex=-1;
                    assistedAim=false;
                    aimSolution=null;
                    aimAngle=(float)Math.atan2(y-cue.y,x-cue.x);
                    manualAimDistance=(float)Math.hypot(x-cue.x,y-cue.y);
                    updateAimReadout();
                    setMessage("Manual aim set · Tap a coloured ball and a pocket for calculated pot guidance.");
                    invalidate();
                    return true;
                }
            }else{
                if(event.getAction()==MotionEvent.ACTION_DOWN){downX=event.getX();downY=event.getY();return true;}
                if(event.getAction()==MotionEvent.ACTION_UP){float dx=event.getX()-downX;if(Math.abs(dx)>dp(24))moveLane(dx<0?-1:1);return true;}
            }
            return true;
        }
    }
}
