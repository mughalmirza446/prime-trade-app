package com.primetrade.official;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;

/**
 * Native Android entry to the same private, server-validated friendly-match service
 * used by PRIME TRADE Web Game Zone. The server remains authoritative for all moves.
 */
final class PrimeFriendlyArenaView extends LinearLayout {
    private static final String API = "/api/game-zone-matches";
    private static final String[] GAME_CODES = {"chess", "checkers", "connect", "tictactoe"};
    private static final String[] GAME_LABELS = {"Chess Pro", "Checkers Pro", "Connect Four", "Tic-Tac-Toe Arena"};
    private final NativeWorkspaceView.RemoteAction remote;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final TextView status, roomTitle, roomCode, turnInfo, opponentInfo, playerSeatInfo, chatStatus;
    private final EditText joinCode, chatInput;
    private final Spinner gamePicker;
    private final Button createButton, joinButton, quickMatchButton, rankedMatchButton, tournamentButton, refreshButton, resignButton, cancelButton, shareButton, chatSendButton;
    private android.net.ConnectivityManager connectivityManager;
    private android.net.ConnectivityManager.NetworkCallback networkCallback;
    private boolean networkValidated = true;
    private final ArenaBoard board;
    private final LinearLayout heroPanel, pickerPanel, matchPanel, roomActions, chatPanel, chatMessages;
    private final ScrollView chatScroll;
    private final java.util.ArrayList<JSONObject> chatHistory = new java.util.ArrayList<>();
    private JSONObject match;
    private boolean requestBusy;
    private boolean pollBusy;
    private boolean chatBusy;
    private boolean chatHistoryLoaded;
    private boolean destroyed;
    private boolean everAttached;
    private boolean hostPaused;
    private boolean recoveryPending = true;
    private boolean queueRetryBusy;
    private long lastQueueRetryAt;

    private int selectedRow = -1, selectedCol = -1;
    private int lastChatMessageId = 0;
    private long pollIntervalMs = 1600L;
    private PrimeGameViewport.Tracker viewportTracker;
    private long lastLatencyMs = -1L;
    private String chatMatchId = "";
    private final Runnable poll = new Runnable() {
        @Override public void run() {
            if (destroyed || hostPaused || match == null || !networkValidated) return;
            if (requestBusy || pollBusy) {
                handler.postDelayed(this, 600L);
                return;
            }
            String state = match.optString("status", "");
            if (!"waiting".equals(state) && !"active".equals(state)) return;
            pollBusy = true;
            long startedAt = android.os.SystemClock.elapsedRealtime();
            String url = API + "?match_id=" + android.net.Uri.encode(match.optString("match_id", ""))
                    + "&after_chat_id=" + (chatHistoryLoaded ? lastChatMessageId : 0);
            remote.request(url, "GET", null, (data, error) -> {
                pollBusy = false;
                if (destroyed) return;
                if (error == null && data != null && data.optJSONObject("match") != null) {
                    lastLatencyMs = Math.max(0L, android.os.SystemClock.elapsedRealtime() - startedAt);
                    // Keep Android data use predictable on slower handsets while still
                    // reacting quickly to turns. The poll delay is reduced by request latency.
                    pollIntervalMs = nextPollIntervalMs(lastLatencyMs);
                    acceptChatMessages(data.optJSONArray("chat_messages"));
                    chatHistoryLoaded = true;
                    acceptMatch(data.optJSONObject("match"));
                    retryMatchmakingQueueIfDue();
                } else if (error != null) {
                    pollIntervalMs = nextPollBackoffMs(pollIntervalMs);
                    turnInfo.setText("RECONNECTING · " + shortText(error, 90));
                    chatStatus.setText("RECONNECTING · MESSAGES WILL RETRY");
                }
                schedulePoll();
            });
        }
    };

    PrimeFriendlyArenaView(Context context, NativeWorkspaceView.RemoteAction remote, Runnable backAction) {
        super(context);
        if (remote == null) throw new IllegalArgumentException("The secure PRIME TRADE API connection is unavailable.");
        this.remote = remote;
        PrimeArcadeCanvas.configure(context);
        setOrientation(VERTICAL);
        setPadding(dp(3), dp(4), dp(3), dp(14));
        setBackgroundColor(Color.TRANSPARENT);

        heroPanel = new LinearLayout(context);
        heroPanel.setOrientation(VERTICAL);
        heroPanel.setPadding(dp(17), dp(16), dp(17), dp(15));
        heroPanel.setBackground(PrimeGameUi.arcadeSurfaceDrawable(context,
                0xFF081A2C,0xFF155D60,0xFF3A9C9B,18,0xFF72E1CB));
        PrimeGameUi.attachArcadeMotion(heroPanel);
        TextView kicker = text("PRIME TRADE  /  LIVE PLAY", 9, 0xFF8EEBDD, true);
        kicker.setLetterSpacing(.12f);
        heroPanel.addView(kicker);
        TextView title = text("FRIENDLY ARENA", 23, Color.WHITE, true);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(-1, -2);
        titleLp.topMargin = dp(4);
        heroPanel.addView(title, titleLp);
        TextView subtitle = text("PRIVATE ROOMS · LIVE TURNS · VERIFIED RESULTS", 8, 0xFFD3E8F1, true);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(-1, -2);
        subLp.topMargin = dp(6);
        heroPanel.addView(subtitle, subLp);
        LayoutParams heroLp = new LayoutParams(-1, -2);
        heroLp.bottomMargin = dp(12);
        addView(heroPanel, heroLp);

        pickerPanel = panel(context);
        pickerPanel.setOrientation(VERTICAL);
        pickerPanel.addView(text("SELECT A LIVE HEAD-TO-HEAD GAME", 9, 0xFF577286, true));
        gamePicker = new Spinner(context);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(context, android.R.layout.simple_spinner_item, GAME_LABELS);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        gamePicker.setAdapter(adapter);
        LayoutParams pickerLp = new LayoutParams(-1, dp(48));
        pickerLp.topMargin = dp(5);
        pickerPanel.addView(gamePicker, pickerLp);

        LinearLayout quickButtons = new LinearLayout(context);
        quickButtons.setOrientation(HORIZONTAL);
        quickButtons.setGravity(Gravity.CENTER);
        quickMatchButton = button(context, "⚡ QUICK MATCH", true);
        rankedMatchButton = button(context, "🏆 RANKED MATCH", false);
        quickMatchButton.setContentDescription("Quick Match. Find the fastest available PRIME TRADE opponent for the selected game.");
        rankedMatchButton.setContentDescription("Ranked Match. Find a PRIME TRADE opponent with a closer skill rating.");
        quickButtons.addView(quickMatchButton, new LinearLayout.LayoutParams(0, dp(46), 1f));
        LinearLayout.LayoutParams rankedLp = new LinearLayout.LayoutParams(0, dp(46), 1f);
        rankedLp.leftMargin = dp(8);
        quickButtons.addView(rankedMatchButton, rankedLp);
        LayoutParams quickLp = new LayoutParams(-1, -2);
        quickLp.topMargin = dp(8);
        pickerPanel.addView(quickButtons, quickLp);

        tournamentButton = button(context, "🏆  TOURNAMENT HUB", false);
        tournamentButton.setContentDescription("Open PRIME TRADE Tournament Hub to create tournaments, join events and manage round brackets.");
        LayoutParams tournamentLp = new LayoutParams(-1, dp(44));
        tournamentLp.topMargin = dp(8);
        pickerPanel.addView(tournamentButton, tournamentLp);

        LinearLayout buttons = new LinearLayout(context);
        buttons.setOrientation(HORIZONTAL);
        buttons.setGravity(Gravity.CENTER_VERTICAL);
        createButton = button(context, "CREATE ROOM", true);
        joinButton = button(context, "JOIN ROOM", false);
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, dp(48), 1f);
        half.rightMargin = dp(5);
        buttons.addView(createButton, half);
        LinearLayout.LayoutParams half2 = new LinearLayout.LayoutParams(0, dp(48), 1f);
        half2.leftMargin = dp(5);
        buttons.addView(joinButton, half2);
        LayoutParams buttonsLp = new LayoutParams(-1, -2);
        buttonsLp.topMargin = dp(9);
        pickerPanel.addView(buttons, buttonsLp);

        joinCode = new EditText(context);
        joinCode.setSingleLine(true);
        joinCode.setTextSize(14);
        joinCode.setLetterSpacing(.18f);
        joinCode.setHint("ENTER SIX-CHARACTER ROOM CODE");
        joinCode.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        joinCode.setTextColor(0xFF142E43);
        joinCode.setHintTextColor(0xFF8DA0AE);
        joinCode.setPadding(dp(12), 0, dp(12), 0);
        joinCode.setBackground(rounded(0xFFF4F8FB, 10, 0xFFD3E0E8));
        LayoutParams codeLp = new LayoutParams(-1, dp(48));
        codeLp.topMargin = dp(8);
        pickerPanel.addView(joinCode, codeLp);

        status = text("Sign in with an approved PRIME TRADE account to start a private match.", 11, 0xFF456175, false);
        status.setPadding(dp(10), dp(10), dp(10), dp(10));
        status.setBackground(rounded(0xFFEAF3F7, 10, 0xFFD8E6ED));
        LayoutParams statusLp = new LayoutParams(-1, -2);
        statusLp.topMargin = dp(9);
        pickerPanel.addView(status, statusLp);
        LayoutParams panelLp = new LayoutParams(-1, -2);
        panelLp.bottomMargin = dp(11);
        addView(pickerPanel, panelLp);

        matchPanel = panel(context);
        matchPanel.setOrientation(VERTICAL);
        roomTitle = text("NO ACTIVE ROOM", 11, 0xFF527084, true);
        matchPanel.addView(roomTitle);
        roomCode = text("------", 22, 0xFF183A55, true);
        roomCode.setLetterSpacing(.14f);
        roomCode.setGravity(Gravity.CENTER);
        roomCode.setPadding(0, dp(5), 0, dp(5));
        matchPanel.addView(roomCode);
        opponentInfo = text("Create a room and share its code with another PRIME TRADE player.", 10, 0xFF698091, false);
        opponentInfo.setGravity(Gravity.CENTER);
        matchPanel.addView(opponentInfo);
        roomActions = new LinearLayout(context);
        roomActions.setOrientation(HORIZONTAL);
        roomActions.setGravity(Gravity.CENTER);
        shareButton = button(context, "SHARE INVITE", false);
        cancelButton = button(context, "CANCEL", false);
        refreshButton = button(context, "SYNC", false);
        roomActions.addView(shareButton, new LinearLayout.LayoutParams(0, dp(40), 1));
        LinearLayout.LayoutParams roomBtnLp = new LinearLayout.LayoutParams(0, dp(40), 1);
        roomBtnLp.leftMargin = dp(5);
        roomActions.addView(cancelButton, roomBtnLp);
        LinearLayout.LayoutParams refreshLp = new LinearLayout.LayoutParams(0, dp(40), 1);
        refreshLp.leftMargin = dp(5);
        roomActions.addView(refreshButton, refreshLp);
        LayoutParams roomActionsLp = new LayoutParams(-1, -2);
        roomActionsLp.topMargin = dp(7);
        matchPanel.addView(roomActions, roomActionsLp);
        LayoutParams matchPanelLp = new LayoutParams(-1, -2);
        matchPanelLp.bottomMargin = dp(10);
        addView(matchPanel, matchPanelLp);

        board = new ArenaBoard(context, this::onBoardTap);
        board.setVisibility(GONE);
        addView(board, new LayoutParams(-1, responsiveBoardHeightPx()));

        playerSeatInfo = text("YOU · PLAYER POSITION", 10, 0xFF85E1C1, true);
        playerSeatInfo.setGravity(Gravity.CENTER);
        playerSeatInfo.setPadding(dp(10), dp(8), dp(10), dp(8));
        playerSeatInfo.setBackground(rounded(0xFF0C3940, 12, 0x8873D9B5));
        playerSeatInfo.setVisibility(GONE);
        addView(playerSeatInfo, new LayoutParams(-1, dp(42)));

        turnInfo = text("", 11, 0xFF21465F, true);
        turnInfo.setGravity(Gravity.CENTER);
        turnInfo.setPadding(dp(8), dp(10), dp(8), dp(10));
        turnInfo.setVisibility(GONE);
        addView(turnInfo, new LayoutParams(-1, -2));

        resignButton = button(context, "RESIGN MATCH", false);
        resignButton.setVisibility(GONE);
        addView(resignButton, new LayoutParams(-1, dp(42)));
        chatPanel = panel(context);
        chatPanel.setContentDescription("Private two-player match text chat. Only invited players can view and send messages.");
        chatPanel.setOrientation(VERTICAL);
        chatPanel.setPadding(dp(12), dp(11), dp(12), dp(11));
        chatStatus = text("PRIVATE ROOM · TWO INVITED PLAYERS ONLY", 8, 0xFF51A98D, true);
        chatPanel.addView(chatStatus);
        chatScroll = new ScrollView(context);
        chatScroll.setFillViewport(false);
        chatScroll.setVerticalScrollBarEnabled(true);
        chatMessages = new LinearLayout(context);
        chatMessages.setOrientation(VERTICAL);
        chatMessages.setPadding(0, dp(7), 0, dp(7));
        TextView emptyChat = text("Your private match chat will appear here.", 10, 0xFF7891A3, false);
        emptyChat.setGravity(Gravity.CENTER);
        chatMessages.addView(emptyChat, new LinearLayout.LayoutParams(-1, dp(50)));
        chatScroll.addView(chatMessages, new ScrollView.LayoutParams(-1, -2));
        LayoutParams chatScrollLp = new LayoutParams(-1, dp(160));
        chatScrollLp.topMargin = dp(5);
        chatPanel.addView(chatScroll, chatScrollLp);

        // Fast, one-tap chat phrases shared with the PRIME TRADE web arena.
        android.widget.HorizontalScrollView quickMessageScroll = new android.widget.HorizontalScrollView(context);
        quickMessageScroll.setHorizontalScrollBarEnabled(false);
        quickMessageScroll.setFillViewport(false);
        LinearLayout quickMessageRow = new LinearLayout(context);
        quickMessageRow.setOrientation(HORIZONTAL);
        quickMessageRow.setGravity(Gravity.CENTER_VERTICAL);
        String[] quickMessages = {
                "Your turn", "Hello!", "Hi!", "How are you?", "What is your name?",
                "Follow me", "Nice move!", "Good game!", "Wait please"
        };
        for (String phrase : quickMessages) {
            Button quick = button(context, phrase.toUpperCase(Locale.ROOT), false);
            quick.setTextSize(8);
            quick.setMinWidth(dp(54));
            quick.setPadding(dp(10), 0, dp(10), 0);
            LinearLayout.LayoutParams quickMessageChipLp = new LinearLayout.LayoutParams(-2, dp(36));
            quickMessageChipLp.rightMargin = dp(6);
            quickMessageRow.addView(quick, quickMessageChipLp);
            quick.setOnClickListener(v -> sendQuickChat(phrase));
        }
        quickMessageScroll.addView(quickMessageRow, new android.widget.HorizontalScrollView.LayoutParams(-2, -2));
        LayoutParams quickMessageLp = new LayoutParams(-1, dp(42));
        quickMessageLp.topMargin = dp(5);
        chatPanel.addView(quickMessageScroll, quickMessageLp);

        LinearLayout chatComposer = new LinearLayout(context);
        chatComposer.setOrientation(HORIZONTAL);
        chatComposer.setGravity(Gravity.CENTER_VERTICAL);
        chatInput = new EditText(context);
        chatInput.setSingleLine(true);
        chatInput.setContentDescription("Write a private message to your match opponent.");
        chatInput.setTextSize(12);
        chatInput.setMaxLines(1);
        chatInput.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(500)});
        chatInput.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEND);
        chatInput.setHint("Message your opponent…");
        chatInput.setTextColor(0xFF15364A);
        chatInput.setHintTextColor(0xFF8197A8);
        chatInput.setPadding(dp(11), 0, dp(11), 0);
        chatInput.setBackground(rounded(0xFFF4F8FB, 10, 0xFFD1E1E9));
        chatComposer.addView(chatInput, new LinearLayout.LayoutParams(0, dp(44), 1f));
        chatSendButton = button(context, "SEND", true);
        chatSendButton.setContentDescription("Send a private message to the opponent in this match.");
        LinearLayout.LayoutParams chatSendLp = new LinearLayout.LayoutParams(dp(82), dp(44));
        chatSendLp.leftMargin = dp(7);
        chatComposer.addView(chatSendButton, chatSendLp);
        LayoutParams composerLp = new LayoutParams(-1, -2);
        composerLp.topMargin = dp(8);
        chatPanel.addView(chatComposer, composerLp);
        TextView chatFoot = text("Messages are stored securely and visible only to this room's two players.", 8, 0xFF7891A3, false);
        LayoutParams chatFootLp = new LayoutParams(-1, -2);
        chatFootLp.topMargin = dp(6);
        chatPanel.addView(chatFoot, chatFootLp);
        chatPanel.setVisibility(GONE);
        LayoutParams chatPanelLp = new LayoutParams(-1, -2);
        chatPanelLp.topMargin = dp(8);
        addView(chatPanel, chatPanelLp);

        Button back = button(context, "←  BACK TO GAME ZONE", false);
        LayoutParams backLp = new LayoutParams(-1, dp(44));
        backLp.topMargin = dp(10);
        addView(back, backLp);
        back.setOnClickListener(v -> {
            if (hasProtectedMatch()) {
                status.setText("MATCH IN PROGRESS · Cancel or complete the match before leaving this arena.");
                Toast.makeText(getContext(), "Your live match is saved. Cancel the match first to leave.", Toast.LENGTH_LONG).show();
                return;
            }
            stopPolling();
            if (backAction != null) backAction.run();
        });

        createButton.setOnClickListener(v -> createRoom());
        joinButton.setOnClickListener(v -> joinRoom());
        quickMatchButton.setOnClickListener(v -> startMatchmaking("quick"));
        rankedMatchButton.setOnClickListener(v -> startMatchmaking("ranked"));
        tournamentButton.setOnClickListener(v -> PrimeNativeTournamentHub.open(getContext(), remote));
        shareButton.setOnClickListener(v -> copyRoomCode());
        cancelButton.setOnClickListener(v -> cancelRoom());
        refreshButton.setOnClickListener(v -> {
            if (match == null) restoreCurrentMatch();
            else refreshMatch();
        });
        resignButton.setOnClickListener(v -> resign());
        chatSendButton.setOnClickListener(v -> sendChat());
        chatInput.setOnEditorActionListener((view, actionId, event) -> {
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEND
                    || (event != null && event.getKeyCode() == android.view.KeyEvent.KEYCODE_ENTER
                    && event.getAction() == android.view.KeyEvent.ACTION_DOWN)) {
                sendChat();
                return true;
            }
            return false;
        });

        cancelButton.setEnabled(false);
        shareButton.setEnabled(false);
        refreshButton.setEnabled(false);
        chatSendButton.setEnabled(false);
        chatInput.setEnabled(false);
        fetchProfile();
        viewportTracker = new PrimeGameViewport.Tracker(this, this::applyResponsiveBoardSize);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        boolean reattached = everAttached;
        everAttached = true;
        destroyed = false;
        registerNetworkMonitor();
        if (reattached && !hostPaused) {
            handler.postDelayed(() -> {
                if (destroyed || hostPaused) return;
                if (match != null) refreshMatch();
                else if (recoveryPending) restoreCurrentMatch();
            }, 250L);
        }
    }

    void onHostPause() {
        hostPaused = true;
        stopPolling();
        setKeepScreenOn(false);
    }

    void onHostResume() {
        hostPaused = false;
        if (destroyed || !isAttachedToWindow() || !networkValidated) return;
        if (match != null) {
            if ("active".equals(match.optString("status", ""))) setKeepScreenOn(true);
            refreshMatch();
        } else if (recoveryPending) {
            restoreCurrentMatch();
        }
    }

    private void registerNetworkMonitor() {
        if (networkCallback != null) return;
        Object service = getContext().getSystemService(Context.CONNECTIVITY_SERVICE);
        if (!(service instanceof android.net.ConnectivityManager)) return;
        connectivityManager = (android.net.ConnectivityManager) service;
        networkCallback = new android.net.ConnectivityManager.NetworkCallback() {
            @Override public void onLost(android.net.Network network) {
                handler.post(() -> {
                    if (destroyed) return;
                    networkValidated = false;
                    quickMatchButton.setEnabled(false);
                    rankedMatchButton.setEnabled(false);
                    tournamentButton.setEnabled(false);
                    stopPolling();
                    status.setText("INTERNET LOST · Your current room is saved. Reconnecting automatically…");
                    if (match != null) {
                        turnInfo.setText("OFFLINE · RECONNECTING");
                        chatStatus.setText("OFFLINE · MESSAGES WILL RETRY");
                    }
                });
            }

            @Override public void onCapabilitiesChanged(android.net.Network network,
                    android.net.NetworkCapabilities capabilities) {
                boolean validated = capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
                        && capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED);
                handler.post(() -> {
                    if (destroyed) return;
                    boolean wasValidated = networkValidated;
                    networkValidated = validated;
                    quickMatchButton.setEnabled(validated && match == null && !requestBusy);
                    rankedMatchButton.setEnabled(validated && match == null && !requestBusy);
                    tournamentButton.setEnabled(validated && !requestBusy);
                    if (validated && !wasValidated) {
                        pollIntervalMs = 1600L;
                        status.setText("INTERNET RESTORED · Restoring your current room…");
                        if (match != null) refreshMatch(); else restoreCurrentMatch();
                    } else if (!validated) {
                        stopPolling();
                        status.setText("NETWORK FOUND · Waiting for validated internet access…");
                    }
                });
            }
        };
        try {
            connectivityManager.registerDefaultNetworkCallback(networkCallback);
        } catch (RuntimeException error) {
            networkCallback = null;
            connectivityManager = null;
            // Keep the existing request-and-retry path if the OS does not expose network callbacks.
        }
    }

    private void fetchProfile() {
        remote.request("/api/staff/profile", "GET", null, (data, error) -> {
            if (destroyed) return;
            if (error != null) {
                status.setText("Account verification could not be refreshed. " + shortText(error, 100));
            } else {
                status.setText("SECURE ACCOUNT LINK READY · Your Owner-approved Game Zone access is checked on every server request.");
            }
            restoreCurrentMatch();
        });
    }

    private void restoreCurrentMatch() {
        if (destroyed) return;
        if (!networkValidated) {
            recoveryPending = true;
            status.setText("OFFLINE · Your unfinished match will be restored when the connection returns.");
            return;
        }
        if (requestBusy || pollBusy) {
            handler.postDelayed(this::restoreCurrentMatch, 350L);
            return;
        }
        recoveryPending = true;
        setLobbyBusy(true);
        refreshButton.setEnabled(false);
        status.setText("RESTORING YOUR SAVED MATCH · Checking PRIME TRADE server…");
        requestBusy = true;
        remote.request(API + "?current=1", "GET", null, (data, error) -> {
            requestBusy = false;
            if (destroyed) return;
            if (error != null || data == null) {
                recoveryPending = false;
                setLobbyBusy(false);
                refreshButton.setEnabled(true);
                status.setText("MATCH RESTORE NEEDS A RETRY · " + shortText(error, 110));
                return;
            }
            JSONObject restored = data.optJSONObject("current_match");
            if (restored != null && ("waiting".equals(restored.optString("status"))
                    || "active".equals(restored.optString("status")))) {
                acceptMatch(restored);
                chatHistoryLoaded = true;
                acceptChatMessages(data.optJSONArray("chat_messages"));
                status.setText("✓  SAVED MATCH RESTORED · " + restored.optString("game_code", "GAME").toUpperCase(Locale.ROOT));
                return;
            }
            recoveryPending = false;
            setLobbyBusy(false);
            refreshButton.setEnabled(true);
            status.setText("NO UNFINISHED MATCH · Choose a game and start a new room or Quick Match.");
        });
    }

    private void createRoom() {
        if (requestBusy) return;
        JSONObject body = new JSONObject();
        try { body.put("action", "create"); body.put("game_code", selectedGameCode()); }
        catch (Exception ignored) {}
        requestBusy = true;
        setLobbyBusy(true);
        status.setText("Creating your private invitation room…");
        remote.request(API, "POST", body, (data, error) -> {
            requestBusy = false;
            setLobbyBusy(false);
            if (destroyed) return;
            if (error != null || data == null || data.optJSONObject("match") == null) {
                status.setText("Room could not be created · " + shortText(error, 130));
                return;
            }
            acceptMatch(data.optJSONObject("match"));
            status.setText("ROOM CREATED · Share the six-character code with your opponent.");
        });
    }

    private void startMatchmaking(String mode) {
        if (requestBusy || match != null) return;
        if (!networkValidated) {
            status.setText("Internet is reconnecting. Quick Match will be available when the connection is validated.");
            return;
        }
        JSONObject body = new JSONObject();
        try {
            body.put("action", "matchmake");
            body.put("game_code", selectedGameCode());
            body.put("mode", "ranked".equals(mode) ? "ranked" : "quick");
        } catch (Exception ignored) {}
        requestBusy = true;
        setLobbyBusy(true);
        status.setText(matchmakingWaitingMessage());
        remote.request(API, "POST", body, (data, error) -> {
            requestBusy = false;
            setLobbyBusy(false);
            if (destroyed) return;
            if (error != null || data == null || data.optJSONObject("match") == null) {
                status.setText("Matchmaking could not start · " + shortText(error, 130)
                        + " · You can retry without losing your account or game progress.");
                return;
            }
            acceptMatch(data.optJSONObject("match"));
            if (data.optBoolean("matched", false)) {
                JSONObject matched = data.optJSONObject("match");
                boolean aiOpponent = data.optBoolean("ai_match", false)
                        || (matched != null && matched.optBoolean("ai_opponent", false));
                status.setText(matchmakingReadyMessage(mode, aiOpponent));
            } else {
                status.setText(matchmakingWaitingMessage());
            }
        });
    }

    private void joinRoom() {
        if (requestBusy) return;
        String code = joinCode.getText().toString().trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
        if (code.length() != 6) {
            status.setText("Enter the full six-character invitation code.");
            return;
        }
        JSONObject body = new JSONObject();
        try { body.put("action", "join"); body.put("room_code", code); }
        catch (Exception ignored) {}
        requestBusy = true;
        setLobbyBusy(true);
        status.setText("Checking invitation and joining the private room…");
        remote.request(API, "POST", body, (data, error) -> {
            requestBusy = false;
            setLobbyBusy(false);
            if (destroyed) return;
            if (error != null || data == null || data.optJSONObject("match") == null) {
                status.setText("Could not join room · " + shortText(error, 130));
                return;
            }
            acceptMatch(data.optJSONObject("match"));
            status.setText("CONNECTED · Both players are synchronised through PRIME TRADE.");
            joinCode.setText("");
        });
    }

    private String selectedGameCode() {
        int index = Math.max(0, Math.min(GAME_CODES.length - 1, gamePicker.getSelectedItemPosition()));
        return GAME_CODES[index];
    }

    private boolean isHost() {
        if (match == null) return false;
        JSONObject host = match.optJSONObject("host");
        String mine = match.optString("player_color", "");
        if ("white".equals(mine)) return true;
        mine = match.optString("player_side", "");
        if ("w".equals(mine)) return true;
        mine = match.optString("player_mark", "");
        return host != null && !mine.isEmpty() && mine.equals(host.optString("mark", ""));
    }

    private String myUserId() {
        if (match == null) return "";
        JSONObject host = match.optJSONObject("host");
        JSONObject guest = match.optJSONObject("guest");
        if (isHost()) return host == null ? "" : host.optString("user_id", "");
        return guest == null ? "" : guest.optString("user_id", "");
    }

    private boolean myTurn() {
        return match != null && !myUserId().isEmpty()
                && myUserId().equals(match.optString("turn_user_id", ""));
    }

    private void acceptMatch(JSONObject value) {
        if (value == null) return;
        String incomingId = value.optString("match_id", "");
        if (match != null && incomingId.equals(match.optString("match_id", ""))
                && value.optInt("version", 0) < match.optInt("version", 0)) return;
        boolean boardChanged = boardStateChanged(match, value);
        if (!incomingId.equals(chatMatchId)) {
            chatMatchId = incomingId;
            lastChatMessageId = 0;
            chatHistoryLoaded = false;
            chatHistory.clear();
            chatMessages.removeAllViews();
        }
        match = value;
        recoveryPending = false;
        String restoredGame = match.optString("game_code", "");
        for (int i = 0; i < GAME_CODES.length; i++) {
            if (GAME_CODES[i].equals(restoredGame)) {
                gamePicker.setSelection(i, false);
                break;
            }
        }
        if (boardChanged) {
            // A new authoritative version can contain an opponent move; clear an old selection
            // only then. Repeated 900 ms polls of the same version must not cancel piece picking.
            selectedRow = selectedCol = -1;
            board.clearSelection();
            board.setMatch(match);
        } else {
            board.updateMatch(match);
        }
        boolean waiting = "waiting".equals(match.optString("status", ""));
        boolean matchmaking = waiting && match.optBoolean("is_matchmaking", false);
        boolean active = "active".equals(match.optString("status", ""));
        boolean completed = "completed".equals(match.optString("status", ""));
        setKeepScreenOn(active);
        heroPanel.setVisibility(active || completed ? GONE : VISIBLE);
        pickerPanel.setVisibility(active || completed ? GONE : VISIBLE);
        matchPanel.setVisibility(VISIBLE);
        board.setVisibility(active || completed ? VISIBLE : GONE);
        android.view.ViewGroup.LayoutParams boardLp = board.getLayoutParams();
        int targetBoardHeight = responsiveBoardHeightPx();
        if (boardLp.height != targetBoardHeight) {
            boardLp.height = targetBoardHeight;
            board.setLayoutParams(boardLp);
        }
        chatPanel.setVisibility(active || completed ? VISIBLE : GONE);
        chatInput.setEnabled(active);
        chatSendButton.setEnabled(active);
        String code = match.optString("room_code", "------");
        roomTitle.setText(match.optString("game_code", "GAME").toUpperCase(Locale.ROOT)
                + "  ·  " + match.optString("status", "").toUpperCase(Locale.ROOT));
        roomCode.setText(code);
        roomCode.setVisibility(waiting && !matchmaking ? VISIBLE : GONE);
        roomActions.setVisibility(waiting || active ? VISIBLE : GONE);
        shareButton.setVisibility(waiting && !matchmaking ? VISIBLE : GONE);
        cancelButton.setText(active ? "CANCEL MATCH" : matchmaking ? "CANCEL SEARCH" : "CANCEL ROOM");
        JSONObject host = match.optJSONObject("host");
        JSONObject guest = match.optJSONObject("guest");
        String hostName = host == null ? "Player 1" : host.optString("display_name", "Player 1");
        String guestName = guest == null ? "Waiting for opponent" : guest.optString("display_name", "Player 2");
        if (active || completed) {
            boolean localIsHost = isHost();
            String ownName = localIsHost ? hostName : guestName;
            String farName = localIsHost ? guestName : hostName;
            String gameCode = match.optString("game_code", "");
            String color = match.optString("player_color", match.optString("player_side", ""));
            boolean localBlack = "black".equalsIgnoreCase(color) || "b".equalsIgnoreCase(color);
            boolean boardGame = "chess".equals(gameCode) || "checkers".equals(gameCode);
            String ownSide = boardGame ? (localBlack ? "BLACK" : "WHITE") : "YOUR SEAT";
            String farSide = boardGame ? (localBlack ? "WHITE" : "BLACK") : "OPPONENT";
            opponentInfo.setText("OPPONENT · " + farSide + " · " + farName);
            playerSeatInfo.setText("YOU · " + ownSide + " · " + ownName);
            playerSeatInfo.setVisibility(VISIBLE);
            playerSeatInfo.setContentDescription("Your near-side seat. " + ownSide + ". " + ownName);
            opponentInfo.setContentDescription("Opponent's far-side seat. " + farSide + ". " + farName);
        } else {
            opponentInfo.setText(hostName + "   VS   " + guestName);
            playerSeatInfo.setVisibility(GONE);
        }
        String statusText;
        if ("waiting".equals(match.optString("status"))) statusText = matchmaking
                ? matchmakingWaitingMessage()
                : "WAITING FOR OPPONENT · Share the private room code above.";
        else if ("completed".equals(match.optString("status"))) statusText = match.optString("result", "MATCH COMPLETE");
        else if ("active".equals(match.optString("status"))) statusText = myTurn() ? "YOUR TURN · Make a move on the board." : "OPPONENT'S TURN · Waiting for the other player.";
        else statusText = "ROOM " + match.optString("status", "").toUpperCase(Locale.ROOT);
        String quality = lastLatencyMs < 0 ? "CHECKING"
                : lastLatencyMs < 120 ? "EXCELLENT"
                : lastLatencyMs < 250 ? "GOOD"
                : lastLatencyMs < 500 ? "FAIR" : "SLOW";
        String latency = !networkValidated ? "OFFLINE · RECONNECTING"
                : lastLatencyMs < 0 ? "LINK READY"
                : "SYNC RTT · " + lastLatencyMs + " ms · " + quality;
        turnInfo.setText(statusText + "   ·   " + latency);
        turnInfo.setContentDescription(statusText + ". " + latency);
        turnInfo.setTextColor(!networkValidated ? 0xFFB94A4A
                : lastLatencyMs >= 500 ? 0xFFC17D24
                : lastLatencyMs >= 0 ? 0xFF167C68 : 0xFF3F6178);
        turnInfo.setVisibility(VISIBLE);
        status.setText(statusText);
        chatStatus.setText(active ? "PRIVATE CHAT · AUTO SYNC · QUICK MESSAGES READY"
                : completed ? "MATCH CLOSED · CHAT READ ONLY" : "WAITING FOR SECOND PLAYER");
        boolean occupied = waiting || active;
        gamePicker.setEnabled(!occupied);
        createButton.setEnabled(!occupied);
        joinButton.setEnabled(!occupied);
        quickMatchButton.setEnabled(!occupied && networkValidated);
        rankedMatchButton.setEnabled(!occupied && networkValidated);
        tournamentButton.setEnabled(!occupied && networkValidated);
        joinCode.setEnabled(!occupied);
        cancelButton.setVisibility((waiting && isHost()) || active ? VISIBLE : GONE);
        cancelButton.setEnabled((waiting && isHost()) || active);
        shareButton.setEnabled(waiting || active);
        refreshButton.setEnabled(waiting || active);
        resignButton.setVisibility(active ? VISIBLE : GONE);
        resignButton.setEnabled(active);
        board.setEnabled(active && myTurn());
        chatInput.setEnabled(active);
        chatSendButton.setEnabled(active);
        schedulePoll();
    }

    static boolean boardStateChanged(JSONObject current, JSONObject incoming) {
        if (current == null || incoming == null) return true;
        return !current.optString("match_id", "").equals(incoming.optString("match_id", ""))
                || current.optInt("version", 0) != incoming.optInt("version", 0)
                || !current.optString("game_code", "").equals(incoming.optString("game_code", ""))
                || !current.optString("status", "").equals(incoming.optString("status", ""))
                || !current.optString("turn_user_id", "").equals(incoming.optString("turn_user_id", ""))
                || !jsonField(current, "fen").equals(jsonField(incoming, "fen"))
                || !jsonField(current, "board").equals(jsonField(incoming, "board"));
    }

    private static String jsonField(JSONObject value, String key) {
        Object field = value.opt(key);
        return field == null ? "" : field.toString();
    }

    private void schedulePoll() {
        handler.removeCallbacks(poll);
        if (destroyed || hostPaused || match == null || !networkValidated) return;
        String state = match.optString("status", "");
        if (!networkValidated) return;
        if (hostPaused) return;
        if ("waiting".equals(state)) handler.postDelayed(poll, Math.max(2800L, pollIntervalMs));
        else if ("active".equals(state)) handler.postDelayed(poll, Math.max(1200L, pollIntervalMs));
    }

    static boolean shouldRetryMatchmaking(boolean waiting, boolean matchmaking,
            boolean network, boolean requestBusy, boolean retryBusy,
            long nowMs, long lastAttemptMs) {
        return waiting && matchmaking && network && !requestBusy && !retryBusy
                && nowMs - lastAttemptMs >= 6500L;
    }

    static String matchmakingReadyMessage(String mode, boolean aiOpponent) {
        String label = "ranked".equalsIgnoreCase(mode) ? "Ranked" : "Quick";
        return aiOpponent
                ? "PRIME TRADE AI READY · Your " + label + " Match is ready."
                : "OPPONENT FOUND · " + label + " Match is ready.";
    }

    static String matchmakingWaitingMessage() {
        return "HUMAN-FIRST SEARCH · Live players are checked first. PRIME TRADE AI joins automatically after about 10 seconds.";
    }

    private void retryMatchmakingQueueIfDue() {
        if (destroyed || match == null) return;
        String state = match.optString("status", "");
        if (!shouldRetryMatchmaking("waiting".equals(state),
                match.optBoolean("is_matchmaking", false), networkValidated,
                requestBusy, queueRetryBusy, android.os.SystemClock.elapsedRealtime(),
                lastQueueRetryAt)) return;

        final String requestedMatchId = match.optString("match_id", "");
        final String gameCode = match.optString("game_code", "chess");
        final String mode = match.optString("matchmaking_mode", "quick");
        JSONObject body = new JSONObject();
        try {
            body.put("action", "matchmake");
            body.put("game_code", gameCode);
            body.put("mode", mode);
        } catch (Exception ignored) {}

        lastQueueRetryAt = android.os.SystemClock.elapsedRealtime();
        queueRetryBusy = true;
        requestBusy = true;
        status.setText(matchmakingWaitingMessage());
        remote.request(API, "POST", body, (data, error) -> {
            queueRetryBusy = false;
            requestBusy = false;
            if (destroyed) return;
            if (match == null || !requestedMatchId.equals(match.optString("match_id", ""))) {
                schedulePoll();
                return;
            }
            JSONObject updated = data == null ? null : data.optJSONObject("match");
            if (error != null || updated == null) {
                status.setText("MATCH SEARCH RETRY · " + shortText(error, 100));
                schedulePoll();
                return;
            }
            boolean found = data.optBoolean("matched", false);
            acceptMatch(updated);
            if (found) {
                boolean aiOpponent = data.optBoolean("ai_match", false)
                        || updated.optBoolean("ai_opponent", false);
                status.setText(matchmakingReadyMessage(mode, aiOpponent));
            } else if ("waiting".equals(updated.optString("status", ""))) {
                status.setText(matchmakingWaitingMessage());
            }
            schedulePoll();
        });
    }

    private void stopPolling() { handler.removeCallbacks(poll); }

    private void refreshMatch() {
        if (match == null || requestBusy || pollBusy) return;
        requestBusy = true;
        String url = API + "?match_id=" + android.net.Uri.encode(match.optString("match_id", ""))
                + "&after_chat_id=" + (chatHistoryLoaded ? lastChatMessageId : 0);
        remote.request(url, "GET", null, (data, error) -> {
                    requestBusy = false;
                    if (destroyed) return;
                    if (error != null || data == null || data.optJSONObject("match") == null) {
                        status.setText("Sync could not complete · " + shortText(error, 100));
                        schedulePoll();
                        return;
                    }
                    acceptChatMessages(data.optJSONArray("chat_messages"));
                    chatHistoryLoaded = true;
                    acceptMatch(data.optJSONObject("match"));
                });
    }

    private void cancelRoom() {
        if (match == null || requestBusy || pollBusy) return;
        String state = match.optString("status", "");
        if ("waiting".equals(state)) {
            if (!isHost()) return;
            new android.app.AlertDialog.Builder(getContext())
                    .setTitle(match.optBoolean("is_matchmaking", false) ? "Cancel Quick Match search?" : "Cancel this waiting room?")
                    .setMessage("The invitation/search will close. No game result or ranking change will be recorded.")
                    .setNegativeButton("KEEP WAITING", null)
                    .setPositiveButton("CANCEL", (dialog, which) -> sendAction("cancel", null))
                    .show();
        } else if ("active".equals(state)) {
            new android.app.AlertDialog.Builder(getContext())
                    .setTitle("Cancel the live match?")
                    .setMessage("Both players will see that the match was cancelled. The saved move history remains available; no winner or loss will be awarded.")
                    .setNegativeButton("KEEP PLAYING", null)
                    .setPositiveButton("CANCEL MATCH", (dialog, which) -> sendAction("cancel_match", null))
                    .show();
        }
    }

    static boolean shouldProtectExit(String state, boolean recoveryPending) {
        return recoveryPending || "waiting".equals(state) || "active".equals(state);
    }

    static boolean shouldBlockArenaNavigation(String currentSection, String requestedSection,
            boolean protectedMatch) {
        return protectedMatch && "game_online".equals(currentSection)
                && !"game_online".equals(requestedSection);
    }

    static boolean shouldReuseArenaView(String currentSection, String requestedSection,
            boolean protectedMatch) {
        return protectedMatch && "game_online".equals(currentSection)
                && "game_online".equals(requestedSection);
    }

    static long nextPollIntervalMs(long latencyMs) {
        long safeLatency = Math.max(0L, latencyMs);
        // The server now returns board + chat in one DB query; stay responsive
        // without creating an aggressive poll loop on mobile networks.
        return Math.max(1200L, 1600L - Math.min(400L, safeLatency / 2L));
    }

    static long nextPollBackoffMs(long currentIntervalMs) {
        return Math.min(12000L, Math.max(2500L, Math.max(0L, currentIntervalMs) * 2L));
    }

    boolean hasProtectedMatch() {
        String state = match == null ? "" : match.optString("status", "");
        return shouldProtectExit(state, recoveryPending);
    }

    private void resign() {
        if (match == null || requestBusy || pollBusy || !"active".equals(match.optString("status"))) return;
        if (!myTurn()) return;
        sendAction("resign", null);
    }

    private void sendAction(String action, JSONObject fields) {
        JSONObject body = new JSONObject();
        try {
            body.put("action", action);
            body.put("match_id", match.optString("match_id", ""));
            body.put("expected_version", match.optInt("version", 0));
            if (fields != null) {
                JSONArray names = fields.names();
                if (names != null) for (int i = 0; i < names.length(); i++) {
                    String key = names.optString(i);
                    body.put(key, fields.opt(key));
                }
            }
        } catch (Exception ignored) {}
        requestBusy = true;
        remote.request(API, "POST", body, (data, error) -> {
            requestBusy = false;
            if (destroyed) return;
            if (error != null || data == null || data.optJSONObject("match") == null) {
                status.setText("Action was not saved · " + shortText(error, 120));
                refreshMatch();
                return;
            }
            acceptMatch(data.optJSONObject("match"));
        });
    }

    private void sendMove(JSONObject fields) {
        if (match == null || requestBusy || !"active".equals(match.optString("status")) || !myTurn()) return;
        turnInfo.setText("MOVE SENT · WAITING FOR SECURE SERVER CONFIRMATION");
        sendAction("move", fields);
    }

    private void onBoardTap(int row, int col) {
        if (match == null || !"active".equals(match.optString("status")) || !myTurn() || requestBusy) return;
        String game = match.optString("game_code", "");
        JSONObject fields = new JSONObject();
        try {
            if ("tictactoe".equals(game)) {
                JSONArray cells = match.optJSONArray("board");
                int index = row * 3 + col;
                if (cells != null && index < cells.length() && cells.isNull(index)) {
                    fields.put("cell", index);
                    sendMove(fields);
                }
                return;
            }
            if ("connect".equals(game)) {
                int actualCol = "Y".equals(match.optString("player_mark")) ? 6 - col : col;
                fields.put("column", actualCol);
                sendMove(fields);
                return;
            }
            int actualRow = row, actualCol = col;
            if ("black".equals(match.optString("player_color")) || "b".equals(match.optString("player_side"))) {
                actualRow = 7 - row;
                actualCol = 7 - col;
            }
            char piece = board.pieceAt(actualRow, actualCol);
            if (selectedRow < 0) {
                if (ownsPiece(game, piece)) {
                    selectedRow = actualRow;
                    selectedCol = actualCol;
                    board.setSelection(row, col);
                    if ("chess".equals(game) && board.hasChessRules()) {
                        turnInfo.setText("YOUR TURN · " + board.legalMoveHintText(actualRow, actualCol));
                    }
                }
                return;
            }
            if (ownsPiece(game, piece)) {
                selectedRow = actualRow;
                selectedCol = actualCol;
                board.setSelection(row, col);
                if ("chess".equals(game) && board.hasChessRules()) {
                    turnInfo.setText("YOUR TURN · " + board.legalMoveHintText(actualRow, actualCol));
                }
                return;
            }
            if ("chess".equals(game)) {
                if (board.hasChessRules()
                        && !board.isLegalChessMove(selectedRow, selectedCol, actualRow, actualCol)) {
                    turnInfo.setText("NOT A LEGAL SQUARE · "
                            + board.legalMoveHintText(selectedRow, selectedCol));
                    return;
                }
                fields.put("from", squareName(selectedRow, selectedCol));
                fields.put("to", squareName(actualRow, actualCol));
                fields.put("promotion", "q");
            } else if ("checkers".equals(game)) {
                JSONArray from = new JSONArray(); from.put(selectedRow); from.put(selectedCol);
                JSONArray to = new JSONArray(); to.put(actualRow); to.put(actualCol);
                fields.put("from", from); fields.put("to", to);
            }
            selectedRow = selectedCol = -1;
            board.clearSelection();
            sendMove(fields);
        } catch (Exception ignored) {
            status.setText("That move could not be prepared. Select your piece and destination again.");
        }
    }

    // LayoutParams heights are physical pixels; convert the screen-width-derived dp size here.
    private int responsiveBoardHeightPx() {
        int widthDp = PrimeGameViewport.widthDp(this);
        int heightDp = PrimeGameViewport.heightDp(this);
        // Keep the online arena board at a usable minimum while still adapting to larger screens.
        int adaptiveDp = PrimeGameViewport.adaptiveSquareDp(widthDp, heightDp, 320, 700, 430);
        return dp(Math.max(320, adaptiveDp));
    }

    private void applyResponsiveBoardSize() {
        if (board == null) return;
        android.view.ViewGroup.LayoutParams params = board.getLayoutParams();
        int target = responsiveBoardHeightPx();
        if (params != null && params.height != target) {
            params.height = target;
            board.setLayoutParams(params);
        }
    }

    private void acceptChatMessages(JSONArray items) {
        if (match == null || items == null || items.length() == 0) return;
        String activeId = match.optString("match_id", "");
        if (!activeId.equals(chatMatchId)) {
            chatMatchId = activeId;
            lastChatMessageId = 0;
            chatHistoryLoaded = false;
            chatHistory.clear();
            chatMessages.removeAllViews();
        }
        java.util.ArrayList<JSONObject> added = new java.util.ArrayList<>();
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item == null) continue;
            int id = item.optInt("id", 0);
            if (id <= 0) continue;
            boolean exists = false;
            for (JSONObject previous : chatHistory) {
                if (previous.optInt("id", 0) == id) { exists = true; break; }
            }
            if (!exists) added.add(item);
            lastChatMessageId = Math.max(lastChatMessageId, id);
        }
        if (added.isEmpty()) return;
        added.sort((left, right) -> Integer.compare(
                left.optInt("id", 0), right.optInt("id", 0)));
        for (JSONObject item : added) {
            chatHistory.add(item);
            appendChatBubble(item);
            while (chatHistory.size() > 40) {
                chatHistory.remove(0);
                if (chatMessages.getChildCount() > 0) chatMessages.removeViewAt(0);
            }
        }
        // Do not destroy/recreate the chat tree on every empty poll; only follow new messages.
        chatScroll.post(() -> chatScroll.fullScroll(View.FOCUS_DOWN));
    }

    private void appendChatBubble(JSONObject item) {
        String senderId = item.optString("user_id", "");
        boolean mine = !senderId.isEmpty() && senderId.equals(myUserId());
        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(HORIZONTAL);
        row.setGravity(mine ? Gravity.END : Gravity.START);
        LinearLayout bubble = new LinearLayout(getContext());
        bubble.setOrientation(VERTICAL);
        bubble.setPadding(dp(10), dp(7), dp(10), dp(7));
        bubble.setBackground(rounded(mine ? 0xFF164E4C : 0xFF173651, 12,
                mine ? 0xFF49BCA3 : 0xFF3A7899));
        TextView meta = text((mine ? "YOU" : item.optString("display_name", "OPPONENT"))
                + "  ·  " + chatTime(item.optString("created_at", "")),
                7, mine ? 0xFF8CE2CF : 0xFF94CFEC, true);
        TextView message = text(item.optString("message", ""), 11, Color.WHITE, false);
        message.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams messageLp = new LinearLayout.LayoutParams(-1, -2);
        messageLp.topMargin = dp(3);
        bubble.addView(meta);
        bubble.addView(message, messageLp);
        row.addView(bubble, new LayoutParams(-2, -2));
        LayoutParams rowLp = new LayoutParams(-1, -2);
        rowLp.bottomMargin = dp(5);
        chatMessages.addView(row, rowLp);
    }

    private String chatTime(String value) {
        try {
            java.text.SimpleDateFormat input = new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US);
            java.util.Date date = input.parse(value);
            if (date == null) return "";
            return new java.text.SimpleDateFormat("hh:mm a", Locale.US).format(date);
        } catch (Exception ignored) {
            return "";
        }
    }

    private void sendQuickChat(String phrase) {
        if (destroyed || match == null || !"active".equals(match.optString("status", "")) || chatBusy) return;
        chatInput.setText(phrase);
        chatInput.setSelection(chatInput.length());
        // Reuse the same acknowledged send path as manually composed messages.
        sendChat();
    }

    private void sendChat() {
        if (match == null || chatBusy || !"active".equals(match.optString("status"))) return;
        String message = chatInput.getText().toString().trim();
        if (message.isEmpty()) return;
        JSONObject payload = new JSONObject();
        try {
            payload.put("action", "chat");
            payload.put("match_id", match.optString("match_id", ""));
            payload.put("message", message);
        } catch (Exception ignored) {}
        chatBusy = true;
        chatSendButton.setEnabled(false);
        chatStatus.setText("SENDING SECURELY…");
        remote.request(API, "POST", payload, (data, error) -> {
            chatBusy = false;
            if (destroyed) return;
            chatSendButton.setEnabled("active".equals(match == null ? "" : match.optString("status", "")));
            JSONObject saved = data == null ? null : data.optJSONObject("message");
            if (error != null || data == null || !data.optBoolean("ok", false)
                    || saved == null || saved.optInt("id", 0) <= 0
                    || saved.optString("message", "").trim().isEmpty()) {
                chatStatus.setText(error == null
                        ? "MESSAGE NOT CONFIRMED · YOUR TEXT IS KEPT · RETRY"
                        : "MESSAGE NOT SENT · " + shortText(error, 80));
                return;
            }
            JSONArray one = new JSONArray();
            one.put(saved);
            acceptChatMessages(one);
            chatInput.setText("");
            chatStatus.setText("SENT · OPPONENT SYNCING");
        });
    }

    private boolean ownsPiece(String game, char piece) {
        if (piece == 0) return false;
        if ("chess".equals(game)) return "white".equals(match.optString("player_color"))
                ? Character.isUpperCase(piece) : Character.isLowerCase(piece);
        if ("checkers".equals(game)) return String.valueOf(piece).equalsIgnoreCase(match.optString("player_side"));
        return false;
    }

    private static String squareName(int row, int col) {
        return String.valueOf((char) ('a' + col)) + (8 - row);
    }

    static String buildInvitationUrl(String roomCode, String gameCode) {
        String code = String.valueOf(roomCode == null ? "" : roomCode).trim()
                .toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
        if (!code.matches("^[A-Z0-9]{6}$")) return "";
        String game = String.valueOf(gameCode == null ? "" : gameCode).trim().toLowerCase(Locale.ROOT);
        boolean supported = false;
        for (String candidate : GAME_CODES) {
            if (candidate.equals(game)) { supported = true; break; }
        }
        if (!supported) game = "chess";
        return "https://prime-trade-v14.hatchable.site/games.html?invite=" + code + "&game=" + game;
    }

    private void copyRoomCode() {
        if (match == null) return;
        String code = match.optString("room_code", "");
        String gameCode = match.optString("game_code", "chess");
        String inviteUrl = buildInvitationUrl(code, gameCode);
        if (inviteUrl.isEmpty()) {
            status.setText("The room invitation is not ready yet. Sync the room and try again.");
            return;
        }
        String gameName = GAME_LABELS[gameIndex(gameCode)];
        String message = "Join my PRIME TRADE " + gameName + " match.\n"
                + "Open this secure invitation link: " + inviteUrl + "\n"
                + "Or enter room code: " + code + "\n"
                + "Sign in with your approved PRIME TRADE account to join.";
        ClipboardManager clipboard = (ClipboardManager) getContext().getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("PRIME TRADE match invitation", message));
            Toast.makeText(getContext(), "Invitation link and room code copied.", Toast.LENGTH_LONG).show();
        }
        try {
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(Intent.EXTRA_SUBJECT, "PRIME TRADE " + gameName + " invitation");
            send.putExtra(Intent.EXTRA_TEXT, message);
            getContext().startActivity(Intent.createChooser(send, "Share PRIME TRADE game invitation"));
        } catch (Exception error) {
            status.setText("Invitation copied. Share this link: " + inviteUrl);
        }
    }

    private static int gameIndex(String gameCode) {
        for (int i = 0; i < GAME_CODES.length; i++) if (GAME_CODES[i].equals(gameCode)) return i;
        return 0;
    }

    private void setLobbyBusy(boolean busy) {
        createButton.setEnabled(!busy && match == null);
        joinButton.setEnabled(!busy && match == null);
        quickMatchButton.setEnabled(!busy && match == null && networkValidated);
        rankedMatchButton.setEnabled(!busy && match == null && networkValidated);
        tournamentButton.setEnabled(!busy && match == null && networkValidated);
        gamePicker.setEnabled(!busy && match == null);
        joinCode.setEnabled(!busy && match == null);
    }

    private static String shortText(String value, int max) {
        String clean = String.valueOf(value == null ? "" : value).replace('\n', ' ').trim();
        return clean.length() > max ? clean.substring(0, max) + "…" : clean;
    }

    private TextView text(String value, float size, int color, boolean bold) {
        TextView view = new TextView(getContext());
        view.setText(value);
        view.setTextColor(color);
        view.setTextSize(size);
        if (bold) view.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        return view;
    }

    private Button button(Context context, String label, boolean primary) {
        Button b = new Button(context);
        b.setText(label);
        b.setTextSize(10);
        b.setAllCaps(false);
        b.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        b.setTextColor(primary ? 0xFF102E43 : 0xFF31536A);
        b.setBackground(rounded(primary ? 0xFFFFD783 : 0xFFEAF2F7, 10,
                primary ? 0xFFFFECC3 : 0xFFD1E1EA));
        b.setPadding(dp(6), 0, dp(6), 0);
        return b;
    }

    private LinearLayout panel(Context context) {
        LinearLayout p = new LinearLayout(context);
        p.setPadding(dp(13), dp(12), dp(13), dp(12));
        p.setBackground(rounded(Color.WHITE, 14, 0xFFE1EAF0));
        p.setElevation(dp(2));
        return p;
    }

    private GradientDrawable gradient(int start, int end, int stroke, float radius) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{start, end});
        d.setCornerRadius(dp(radius));
        if (stroke != 0) d.setStroke(dp(1), stroke);
        return d;
    }

    private GradientDrawable rounded(int fill, float radius, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(radius));
        if (stroke != 0) d.setStroke(dp(1), stroke);
        return d;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override protected void onDetachedFromWindow() {
        destroyed = true;
        hostPaused = true;
        setKeepScreenOn(false);
        handler.removeCallbacksAndMessages(null);
        if (connectivityManager != null && networkCallback != null) {
            try { connectivityManager.unregisterNetworkCallback(networkCallback); }
            catch (RuntimeException ignored) {}
            networkCallback = null;
            connectivityManager = null;
        }
        super.onDetachedFromWindow();
    }

    private interface BoardTap { void tap(int row, int col); }

    private static final class ArenaBoard extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private PrimeChessGameView.Engine chessRules;
        private android.animation.ValueAnimator arrivalAnimator;
        private float arrivalProgress = 1f;
        private int arrivalRow = -1, arrivalCol = -1;
        private final RectF rect = new RectF();
        private final Path tilePath = new Path();
        private final BoardTap tap;
        private JSONObject match;
        private int selectedRow = -1, selectedCol = -1;
        private float side, left, top, cell;
        private final float density;

        ArenaBoard(Context context, BoardTap tap) {
            super(context);
            this.tap = tap;
            density = getResources().getDisplayMetrics().density;
            setLayerType(View.LAYER_TYPE_HARDWARE, null);
            setContentDescription("Full-size PRIME TRADE head-to-head chess and board-game arena. The board scales to the phone screen width.");
        }

        void setMatch(JSONObject value) {
            boolean advanced = isNewVersion(value);
            match = value;
            refreshChessRules();
            if (advanced) animateLastMove();
            invalidate();
        }
        void updateMatch(JSONObject value) {
            boolean changed = PrimeFriendlyArenaView.boardStateChanged(match, value);
            boolean advanced = isNewVersion(value);
            match = value;
            if (changed) {
                refreshChessRules();
                if (advanced) animateLastMove();
                invalidate();
            }
        }
        private boolean isNewVersion(JSONObject value) {
            return match != null && value != null
                    && match.optString("match_id", "").equals(value.optString("match_id", ""))
                    && value.optInt("version", 0) > match.optInt("version", 0);
        }
        private void refreshChessRules() {
            chessRules = null;
            if (match == null || !"chess".equals(match.optString("game_code", ""))) return;
            PrimeChessGameView.Engine rules = new PrimeChessGameView.Engine();
            if (rules.loadFen(match.optString("fen", ""))) chessRules = rules;
        }
        boolean hasChessRules() { return chessRules != null; }
        boolean isLegalChessMove(int fromRow, int fromCol, int toRow, int toCol) {
            if (chessRules == null) return true;
            for (PrimeChessGameView.Move move : chessRules.legalMovesFrom(fromRow, fromCol))
                if (move.toRow == toRow && move.toCol == toCol) return true;
            return false;
        }
        String legalMoveHintText(int fromRow, int fromCol) {
            if (chessRules == null) return "LEGAL MOVE HINTS NOT AVAILABLE";
            java.util.List<PrimeChessGameView.Move> moves = chessRules.legalMovesFrom(fromRow, fromCol);
            if (moves.isEmpty()) return "NO LEGAL DESTINATIONS";
            StringBuilder text = new StringBuilder("POSSIBLE TARGETS · ");
            for (int i = 0; i < moves.size(); i++) {
                PrimeChessGameView.Move move = moves.get(i);
                boolean capture = chessRules.pieceAt(move.toRow, move.toCol) != 0 || move.enPassant;
                if (i > 0) text.append("  ·  ");
                text.append(capture ? "CAPTURE " : "MOVE ");
                text.append(PrimeFriendlyArenaView.squareName(move.toRow, move.toCol).toUpperCase(Locale.ROOT));
            }
            return text.toString();
        }
        void setSelection(int row, int col) { selectedRow = row; selectedCol = col; invalidate(); }
        void clearSelection() { selectedRow = selectedCol = -1; invalidate(); }
        private float d(float v) { return v * density; }

        char pieceAt(int row, int col) {
            if (match == null || row < 0 || col < 0 || row > 7 || col > 7) return 0;
            String game = match.optString("game_code", "");
            if ("chess".equals(game)) {
                String fen = match.optString("fen", "");
                String[] parts = fen.split(" ");
                if (parts.length == 0) return 0;
                String[] ranks = parts[0].split("/");
                if (row >= ranks.length) return 0;
                int current = 0;
                for (int i = 0; i < ranks[row].length(); i++) {
                    char ch = ranks[row].charAt(i);
                    if (Character.isDigit(ch)) current += Character.digit(ch, 10);
                    else {
                        if (current == col) return ch;
                        current++;
                    }
                }
            } else if ("checkers".equals(game)) {
                JSONArray rows = match.optJSONArray("board");
                JSONArray line = rows == null ? null : rows.optJSONArray(row);
                if (line == null) return 0;
                String value = line.optString(col, "");
                return value.isEmpty() || "null".equals(value) ? 0 : value.charAt(0);
            }
            return 0;
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0 || match == null) return;
            String game = match.optString("game_code", "");
            canvas.drawRoundRect(0, 0, w, h, d(18), d(18), fill(0xFF0A2034));
            rect.set(d(2), d(2), w - d(2), h - d(2));
            PrimeArcadeCanvas.woodFrame(canvas, paint, rect, d(16), density, PrimeArcadeCanvas.phase());
            side = Math.min(w - d(12), h - d(12));
            left = (w - side) / 2f;
            top = (h - side) / 2f;
            cell = side / ("tictactoe".equals(game) ? 3f : "connect".equals(game) ? 7f : 8f);
            if ("chess".equals(game)) drawChess(canvas);
            else if ("checkers".equals(game)) drawCheckers(canvas);
            else if ("connect".equals(game)) drawConnect(canvas);
            else drawTicTacToe(canvas);
        }

        private Paint fill(int color) { paint.setStyle(Paint.Style.FILL); paint.setColor(color); paint.clearShadowLayer(); return paint; }

        private void drawChess(Canvas canvas) {
            paint.setShadowLayer(d(2), 0, d(2), 0x66000000);
            for (int r = 0; r < 8; r++) for (int c = 0; c < 8; c++) {
                float x = left + c * cell, y = top + r * cell;
                boolean light = ((r + c) & 1) == 0;
                rect.set(x, y, x + cell, y + cell);
                tilePath.reset();tilePath.addRect(rect,Path.Direction.CW);
                PrimeArcadeCanvas.inlaySurface(canvas,paint,tilePath,rect,!light,d(.65f),PrimeArcadeCanvas.phase());
                paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(d(.55f));
                paint.setColor(light?0x88FFFFFF:0x99D2A66C);canvas.drawRect(rect,paint);paint.setStyle(Paint.Style.FILL);
                if (r == selectedRow && c == selectedCol) {
                    paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(d(3)); paint.setColor(0xFFFFD477);
                    canvas.drawRect(x + d(2), y + d(2), x + cell - d(2), y + cell - d(2), paint); paint.setStyle(Paint.Style.FILL);
                }
                int actualR = "black".equals(match.optString("player_color")) ? 7 - r : r;
                int actualC = "black".equals(match.optString("player_color")) ? 7 - c : c;
                char piece = pieceAt(actualR, actualC);
                if (piece != 0) drawChessPiece(canvas, piece, x + cell / 2, y + cell * .70f, cell);
            }
            paint.clearShadowLayer();
            drawChessLegalMarkers(canvas);
            drawLastMovePulse(canvas);
        }

        private void drawChessLegalMarkers(Canvas canvas) {
            if (chessRules == null || selectedRow < 0 || selectedCol < 0) return;
            boolean black = "black".equals(match.optString("player_color"))
                    || "b".equals(match.optString("player_side"));
            int fromRow = black ? 7 - selectedRow : selectedRow;
            int fromCol = black ? 7 - selectedCol : selectedCol;
            for (PrimeChessGameView.Move move : chessRules.legalMovesFrom(fromRow, fromCol)) {
                int row = black ? 7 - move.toRow : move.toRow;
                int col = black ? 7 - move.toCol : move.toCol;
                float cx = left + (col + .5f) * cell;
                float cy = top + (row + .5f) * cell;
                boolean capture = chessRules.pieceAt(move.toRow, move.toCol) != 0 || move.enPassant;
                if (capture) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(d(2.7f));
                    paint.setShadowLayer(d(3), 0, 0, 0xAAFFC45F);
                    paint.setColor(0xFFFFD37D);
                    canvas.drawCircle(cx, cy, cell * .39f, paint);
                    paint.clearShadowLayer();
                } else {
                    paint.setStyle(Paint.Style.FILL);
                    paint.setShadowLayer(d(4), 0, 0, 0xAA2DE2AE);
                    paint.setColor(0xCC2EDBA8);
                    canvas.drawCircle(cx, cy, cell * .16f, paint);
                    paint.clearShadowLayer();
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(d(1.1f));
                    paint.setColor(0xFFF0FFF8);
                    canvas.drawCircle(cx, cy, cell * .19f, paint);
                }
                paint.setStyle(Paint.Style.FILL);
                paint.setTypeface(Typeface.DEFAULT_BOLD);
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTextSize(Math.max(d(6f), cell * .17f));
                paint.setColor(capture ? 0xFFFFE9BA : 0xFFDFFFF3);
                canvas.drawText(PrimeFriendlyArenaView.squareName(move.toRow, move.toCol).toUpperCase(Locale.ROOT),
                        cx, cy + cell * .44f, paint);
                paint.setTextAlign(Paint.Align.LEFT);
            }
            paint.setStyle(Paint.Style.FILL);
        }

        private void animateLastMove() {
            if (arrivalAnimator != null) { arrivalAnimator.cancel(); arrivalAnimator = null; }
            arrivalRow = arrivalCol = -1;
            JSONArray moves = match == null ? null : match.optJSONArray("moves");
            if (moves == null || moves.length() == 0) return;
            JSONObject last = moves.optJSONObject(moves.length() - 1);
            if (last == null) return;
            String to = last.optString("to", "").toLowerCase(Locale.ROOT);
            if (to.length() != 2 || to.charAt(0) < 'a' || to.charAt(0) > 'h'
                    || to.charAt(1) < '1' || to.charAt(1) > '8') return;
            arrivalRow = 8 - (to.charAt(1) - '0');
            arrivalCol = to.charAt(0) - 'a';
            arrivalProgress = 0f;
            android.animation.ValueAnimator animator = android.animation.ValueAnimator.ofFloat(0f, 1f);
            arrivalAnimator = animator;
            animator.setDuration(340L);
            animator.setInterpolator(new android.view.animation.DecelerateInterpolator());
            animator.addUpdateListener(value -> {
                arrivalProgress = (float) value.getAnimatedValue();
                invalidate();
            });
            animator.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(android.animation.Animator animation) {
                    if (arrivalAnimator == animator) arrivalAnimator = null;
                }
            });
            animator.start();
        }

        private void drawLastMovePulse(Canvas canvas) {
            if (arrivalRow < 0 || arrivalCol < 0 || arrivalProgress >= 1f) return;
            boolean black = "black".equals(match.optString("player_color"))
                    || "b".equals(match.optString("player_side"));
            int row = black ? 7 - arrivalRow : arrivalRow;
            int col = black ? 7 - arrivalCol : arrivalCol;
            float cx = left + (col + .5f) * cell;
            float cy = top + (row + .5f) * cell;
            int alpha = Math.round(205f * (1f - arrivalProgress));
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(d(3f));
            paint.setColor(Color.argb(alpha, 73, 232, 191));
            float radius = cell * (.25f + .30f * arrivalProgress);
            canvas.drawCircle(cx, cy, radius, paint);
            paint.setStyle(Paint.Style.FILL);
        }

        private String chessGlyph(char piece) {
            switch (Character.toLowerCase(piece)) {
                case 'k': return Character.isUpperCase(piece) ? "♔" : "♚";
                case 'q': return Character.isUpperCase(piece) ? "♕" : "♛";
                case 'r': return Character.isUpperCase(piece) ? "♖" : "♜";
                case 'b': return Character.isUpperCase(piece) ? "♗" : "♝";
                case 'n': return Character.isUpperCase(piece) ? "♘" : "♞";
                default: return Character.isUpperCase(piece) ? "♙" : "♟";
            }
        }

        private void drawChessPiece(Canvas canvas, char piece, float cx, float baseline, float box) {
            float radius = box * .36f;
            float cy = baseline - box * .28f;
            
            paint.setShader(new RadialGradient(cx - radius * .32f, cy - radius * .45f, radius * 1.8f,
                    Character.isUpperCase(piece)
                            ? new int[]{0xFFFFFFFF, 0xFFF1E0BE, 0xFF9C7549}
                            : new int[]{0xFF8797AB, 0xFF34465E, 0xFF071321},
                    null, Shader.TileMode.CLAMP));
            canvas.drawOval(cx - radius, cy - radius * .40f, cx + radius, cy + radius * .55f, paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(d(1.4f));
            paint.setColor(Character.isUpperCase(piece) ? 0xFFE9D2A5 : 0xFF7C93AA);
            canvas.drawOval(cx - radius, cy - radius * .40f, cx + radius, cy + radius * .55f, paint);
            paint.setStyle(Paint.Style.FILL);
            String glyph = chessGlyph(piece);
            paint.setTypeface(Typeface.create("serif", Typeface.BOLD));
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(box * .78f);
            paint.setColor(Character.isUpperCase(piece) ? 0xFFFFF9E9 : 0xFF071725);
            paint.setShadowLayer(d(2), 0, d(2), Character.isUpperCase(piece) ? 0xCC5C4A32 : 0xCC000000);
            canvas.drawText(glyph, cx, baseline, paint);
            paint.clearShadowLayer();
        }

        private void drawCheckers(Canvas canvas) {
            for (int r = 0; r < 8; r++) for (int c = 0; c < 8; c++) {
                float x = left + c * cell, y = top + r * cell;
                boolean dark = ((r + c) & 1) == 1;
                rect.set(x,y,x+cell,y+cell);tilePath.reset();tilePath.addRect(rect,Path.Direction.CW);
                PrimeArcadeCanvas.inlaySurface(canvas,paint,tilePath,rect,dark,d(.55f),PrimeArcadeCanvas.phase());
                paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(d(.55f));
                paint.setColor(dark?0x995E3D25:0x88FFFFFF);canvas.drawRect(rect,paint);paint.setStyle(Paint.Style.FILL);
                if (r == selectedRow && c == selectedCol) {
                    paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(d(3)); paint.setColor(0xFFFFD477);
                    canvas.drawRect(x + d(2), y + d(2), x + cell - d(2), y + cell - d(2), paint); paint.setStyle(Paint.Style.FILL);
                }
                int actualR = "b".equals(match.optString("player_side")) ? 7 - r : r;
                int actualC = "b".equals(match.optString("player_side")) ? 7 - c : c;
                char piece = pieceAt(actualR, actualC);
                if (piece != 0) {
                    float radius = cell * .34f, cx = x + cell / 2f, cy = y + cell / 2f;
                    boolean pale=Character.isUpperCase(piece);
                    PrimeArcadeCanvas.polishedDisc(canvas,paint,cx,cy,radius,
                            pale?0xFFFFF8E8:0xFFFFC9CC,
                            pale?0xFFE0C38E:0xFFB34A55,
                            pale?0xFF73502C:0xFF5C1A2B,
                            0xCFEBD5BF,density,PrimeArcadeCanvas.phase());
                    if (Character.isUpperCase(piece)) {
                        paint.setTextAlign(Paint.Align.CENTER); paint.setTypeface(Typeface.DEFAULT_BOLD);
                        paint.setTextSize(cell * .45f); paint.setColor(0xFF6B451D);
                        canvas.drawText("♛", cx, cy + cell * .14f, paint);
                    }
                }
            }
        }

        private void drawConnect(Canvas canvas) {
            float width = getWidth(), height = getHeight();
            float gap = d(4), gridW = cell * 7f, gridH = Math.min(height - d(20), gridW * .88f);
            float x0 = (width - gridW) / 2f, y0 = (height - gridH) / 2f;
            paint.setShader(new LinearGradient(x0, y0, x0 + gridW, y0 + gridH,
                    new int[]{0xFF327EB7, 0xFF0C3C71, 0xFF08284E}, null, Shader.TileMode.CLAMP));
            rect.set(x0, y0, x0 + gridW, y0 + gridH);
            canvas.drawRoundRect(rect, d(13), d(13), paint);
            paint.setShader(null);
            JSONArray rows = match.optJSONArray("board");
            float hole = Math.min((gridW - gap * 8) / 7f, (gridH - gap * 7) / 6f) * .33f;
            for (int r = 0; r < 6; r++) for (int c = 0; c < 7; c++) {
                float cx = x0 + (c + .5f) * cell, cy = y0 + (r + .5f) * gridH / 6f;
                PrimeArcadeCanvas.polishedDisc(canvas,paint,cx,cy,hole,
                        0xFF365D7B,0xFF123653,0xFF041321,0xB77E9BB4,density,PrimeArcadeCanvas.phase());
                String v = "";
                JSONArray line = rows == null ? null : rows.optJSONArray(r);
                if (line != null) v = line.optString(c, "");
                if ("R".equals(v)) PrimeArcadeCanvas.polishedDisc(canvas,paint,cx,cy,hole*.82f,
                        0xFFFFD8C8,0xFFE64B3D,0xFF671C1A,0xFFFFC1A0,density,PrimeArcadeCanvas.phase());
                else if ("Y".equals(v)) PrimeArcadeCanvas.polishedDisc(canvas,paint,cx,cy,hole*.82f,
                        0xFFFFF5CE,0xFFE9B43F,0xFF69400F,0xFFFFE3A0,density,PrimeArcadeCanvas.phase());
            }
        }

        private void drawTicTacToe(Canvas canvas) {
            paint.setShader(new LinearGradient(left, top, left + side, top + side,
                    new int[]{0xFF2B6885, 0xFF0A2C4C}, null, Shader.TileMode.CLAMP));
            rect.set(left, top, left + side, top + side);
            canvas.drawRoundRect(rect, d(17), d(17), paint);
            paint.setShader(null);
            paint.setStrokeCap(Paint.Cap.ROUND); paint.setStrokeWidth(d(4)); paint.setColor(0xFFB9E7F0);
            for (int i = 1; i < 3; i++) {
                canvas.drawLine(left + cell * i, top + d(12), left + cell * i, top + side - d(12), paint);
                canvas.drawLine(left + d(12), top + cell * i, left + side - d(12), top + cell * i, paint);
            }
            JSONArray cells = match.optJSONArray("board");
            for (int i = 0; i < 9; i++) {
                String mark = cells == null ? "" : cells.optString(i, "");
                if (!"X".equals(mark) && !"O".equals(mark)) continue;
                float cx = left + (i % 3 + .5f) * cell, cy = top + (i / 3 + .5f) * cell;
                paint.setTextAlign(Paint.Align.CENTER); paint.setTextSize(cell * .66f);
                paint.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
                paint.setColor("X".equals(mark) ? 0xFFFFD477 : 0xFF72E6D3);
                canvas.drawText("X".equals(mark) ? "✕" : "◯", cx, cy + cell * .23f, paint);
            }
        }

        @Override protected void onDetachedFromWindow() {
            if (arrivalAnimator != null) { arrivalAnimator.cancel(); arrivalAnimator = null; }
            super.onDetachedFromWindow();
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (event.getAction() != MotionEvent.ACTION_UP || !isEnabled() || match == null) return true;
            String game = match.optString("game_code", "");
            int cols = "tictactoe".equals(game) ? 3 : "connect".equals(game) ? 7 : 8;
            int rows = "tictactoe".equals(game) ? 3 : "connect".equals(game) ? 6 : 8;
            float cellW = side / cols;
            float cellH = "connect".equals(game) ? side * .88f / rows : side / rows;
            float yOrigin = "connect".equals(game) ? (getHeight() - side * .88f) / 2f : top;
            float xOrigin = "connect".equals(game) ? (getWidth() - side) / 2f : left;
            int col = (int) ((event.getX() - xOrigin) / cellW);
            int row = (int) ((event.getY() - yOrigin) / cellH);
            if (row >= 0 && row < rows && col >= 0 && col < cols && tap != null) tap.tap(row, col);
            return true;
        }
    }
}
