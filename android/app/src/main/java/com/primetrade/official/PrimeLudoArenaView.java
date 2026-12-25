package com.primetrade.official;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PointF;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Native 2–4 player Ludo room. Dice rolls, turns, captures and exact finishes
 * are accepted only when the Official Game Zone server validates them.
 * The board is a native Canvas renderer with layered gradients and tactile tokens.
 */
final class PrimeLudoArenaView extends LinearLayout {
    private static final String API = "/api/game-zone-ludo";
    private static final int[] COLORS = {0xFFEF476F, 0xFF00B889, 0xFFFFC857, 0xFF438DFF};
    private static final int[] TRACK_COLORS = {0xFFFFFFFF,0xFFF0F7FF,0xFFFFF5DF,0xFFEAFBF4};
    private static final int[][] TRACK = {
            {6,1},{6,2},{6,3},{6,4},{6,5},
            {5,6},{4,6},{3,6},{2,6},{1,6},
            {0,6},{0,7},{0,8},
            {1,8},{2,8},{3,8},{4,8},{5,8},
            {6,9},{6,10},{6,11},{6,12},{6,13},
            {6,14},{7,14},{8,14},
            {8,13},{8,12},{8,11},{8,10},{8,9},
            {9,8},{10,8},{11,8},{12,8},{13,8},
            {14,8},{14,7},{14,6},
            {13,6},{12,6},{11,6},{10,6},{9,6},
            {8,5},{8,4},{8,3},{8,2},{8,1},
            {8,0},{7,0},{6,0}
    };
    private static final int[][] START_OFFSETS = {{0,0},{13,0},{26,0},{39,0}};
    private static final int[][][] HOME_LANES = {
            {{7,1},{7,2},{7,3},{7,4},{7,5},{7,6}},
            {{1,7},{2,7},{3,7},{4,7},{5,7},{6,7}},
            {{7,13},{7,12},{7,11},{7,10},{7,9},{7,8}},
            {{13,7},{12,7},{11,7},{10,7},{9,7},{8,7}}
    };
    private static final int[][] SAFE_CELLS = {{6,1},{0,8},{8,13},{13,6},{2,6},{6,12},{8,2},{12,8}};
    private static final int[][] YARD_SPOTS = {{2,2},{4,2},{2,4},{4,4}};

    private final Context context;
    private final NativeWorkspaceView.RemoteAction remote;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable poll = new Runnable() {
        @Override public void run() {
            if (!attached || currentRoom == null || !roomInProgress()) return;
            loadCurrentRoom(false);
            handler.postDelayed(this, 3500L);
        }
    };

    private LinearLayout root;
    private LinearLayout roomHost;
    private LinearLayout roomsHost;
    private TextView status;
    private TextView roomCodeLabel;
    private TextView turnLabel;
    private TextView diceLabel;
    private Button rollButton;
    private Button startButton;
    private Button refreshButton;
    private EditText joinCode;
    private BoardView board;
    private JSONObject currentRoom;
    private JSONArray rooms = new JSONArray();
    private JSONArray currentPlayers = new JSONArray();
    private JSONArray legalPawns = new JSONArray();
    private String matchId = "";
    private int mySeat = -1;
    private int currentTurnSeat = -1;
    private Integer pendingDie;
    private boolean myTurn;
    private boolean requestBusy;
    private boolean attached;
    private boolean offlineMatch;
    private boolean offlineAiPending;
    private final Random offlineRandom=new Random();
    private DiceView diceView;
    private Integer lastDiceValue;
    private boolean animateNextDice;
    private final int[][] lastPawnProgress={{-2,-2,-2,-2},{-2,-2,-2,-2},{-2,-2,-2,-2},{-2,-2,-2,-2}};

    PrimeLudoArenaView(Context context, NativeWorkspaceView.RemoteAction remote) {
        super(context);
        this.context = context;
        this.remote = remote;
        setOrientation(VERTICAL);
        setPadding(dp(2), dp(3), dp(2), dp(12));
        setBackgroundColor(Color.TRANSPARENT);
        buildUi();
        refreshRooms();
    }

    private void buildUi() {
        LinearLayout hero = new LinearLayout(context);
        hero.setOrientation(VERTICAL);
        hero.setPadding(dp(15), dp(15), dp(15), dp(15));
        hero.setBackground(PrimeGameUi.arcadeSurfaceDrawable(context,0xFF103A57,0xFF061A30,0xFF4ED3C4,18,0xFFFFC857));
        hero.setElevation(dp(4));
        TextView tag = text("PRIME TRADE GAME ZONE  /  MULTIPLAYER CLASSICS", 8, 0xFF91DFD0, true);
        tag.setLetterSpacing(.13f);
        hero.addView(tag);
        TextView title = text("LUDO NATIVE ARENA", 22, Color.WHITE, true);
        LayoutParams titleLp = new LayoutParams(-1, -2);
        titleLp.topMargin = dp(6);
        hero.addView(title, titleLp);
        TextView sub = text("Offline PRIME TRADE AI · Live 2 / 3 / 4-player private rooms", 9, 0xFFC9DBE3, false);
        LayoutParams subLp = new LayoutParams(-1, -2);
        subLp.topMargin = dp(5);
        hero.addView(sub, subLp);
        addView(hero, new LayoutParams(-1, -2));

        status = text(remote==null?"OFFLINE MODE · Native Ludo ready":"Connecting to Ludo Arena…", 9, 0xFF668091, false);
        status.setPadding(dp(4), dp(9), dp(4), dp(7));
        addView(status);

        LinearLayout offlineCard=panel();
        offlineCard.addView(text("OFFLINE QUICK PLAY",9,0xFF1E6670,true));
        TextView offlineNote=text("No internet or sign-in required. Play a complete local match against PRIME TRADE AI. Live private rooms support 2, 3 or 4 approved players.",9,0xFF718691,false);
        LayoutParams offlineNoteLp=new LayoutParams(-1,-2);offlineNoteLp.topMargin=dp(4);
        offlineCard.addView(offlineNote,offlineNoteLp);
        Button offlineStart=button("▶  PLAY OFFLINE · 1 VS PRIME TRADE AI",true);
        LayoutParams offlineStartLp=new LayoutParams(-1,dp(45));offlineStartLp.topMargin=dp(8);
        offlineCard.addView(offlineStart,offlineStartLp);
        LayoutParams offlineCardLp=new LayoutParams(-1,-2);offlineCardLp.topMargin=dp(4);
        addView(offlineCard,offlineCardLp);
        offlineStart.setOnClickListener(v->startOfflineMatch());

        LinearLayout createCard = panel();
        createCard.addView(text("CREATE A PRIVATE TABLE", 9, 0xFF1E6670, true));
        addCreateButton(createCard, "CREATE 2-PLAYER ARENA", 2, false);
        addCreateButton(createCard, "CREATE 3-PLAYER ARENA", 3, false);
        addCreateButton(createCard, "CREATE 4-PLAYER ARENA", 4, false);
        addCreateButton(createCard, "CREATE 3-PLAYER TOURNAMENT TABLE", 3, true);
        addCreateButton(createCard, "CREATE 4-PLAYER TOURNAMENT TABLE", 4, true);
        LayoutParams createLp = new LayoutParams(-1, -2);
        createLp.topMargin = dp(9);
        addView(createCard, createLp);

        LinearLayout joinCard = panel();
        joinCard.addView(text("JOIN WITH ROOM CODE", 9, 0xFF1E6670, true));
        joinCode = new EditText(context);
        joinCode.setSingleLine(true);
        joinCode.setTextSize(16);
        joinCode.setLetterSpacing(.15f);
        joinCode.setHint("6-CHARACTER CODE");
        joinCode.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        joinCode.setBackground(rounded(0xFFF9FBFC, 10, 0xFFD7E3E9));
        LayoutParams codeLp = new LayoutParams(-1, dp(48));
        codeLp.topMargin = dp(7);
        joinCard.addView(joinCode, codeLp);
        Button join = button("JOIN LUDO TABLE", true);
        LayoutParams joinLp = new LayoutParams(-1, dp(43));
        joinLp.topMargin = dp(7);
        joinCard.addView(join, joinLp);
        join.setOnClickListener(v -> joinRoom());
        LayoutParams joinCardLp = new LayoutParams(-1, -2);
        joinCardLp.topMargin = dp(9);
        addView(joinCard, joinCardLp);

        LinearLayout listCard = panel();
        LinearLayout top = new LinearLayout(context);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView roomsTitle = text("YOUR ACTIVE LUDO ROOMS · 2 / 3 / 4 PLAYERS", 9, 0xFF1E6670, true);
        top.addView(roomsTitle, new LayoutParams(0, -2, 1));
        refreshButton = button("REFRESH", false);
        top.addView(refreshButton, new LayoutParams(dp(90), dp(36)));
        listCard.addView(top);
        roomsHost = new LinearLayout(context);
        roomsHost.setOrientation(VERTICAL);
        LayoutParams roomsLp = new LayoutParams(-1, -2);
        roomsLp.topMargin = dp(7);
        listCard.addView(roomsHost, roomsLp);
        LayoutParams listLp = new LayoutParams(-1, -2);
        listLp.topMargin = dp(9);
        addView(listCard, listLp);
        roomHost = new LinearLayout(context);
        roomHost.setOrientation(VERTICAL);
        roomHost.setVisibility(GONE);
        LayoutParams roomHostLp = new LayoutParams(-1, -2);
        roomHostLp.topMargin = dp(9);
        addView(roomHost, roomHostLp);
        refreshButton.setOnClickListener(v -> refreshRooms());
    }

    private void addCreateButton(LinearLayout host, String label, int players, boolean tournament) {
        Button button = button(label, tournament);
        LayoutParams lp = new LayoutParams(-1, dp(41));
        lp.topMargin = dp(6);
        host.addView(button, lp);
        button.setOnClickListener(v -> {
            if (tournament) {
                EditText title = new EditText(context);
                title.setSingleLine(true);
                title.setHint("Ludo Championship Table");
                new AlertDialog.Builder(context).setTitle("CREATE LUDO TOURNAMENT TABLE")
                        .setMessage("This opens a private 3–4 player Ludo tournament table with a shareable room code.")
                        .setView(title).setNegativeButton("CANCEL", null)
                        .setPositiveButton("CREATE", (d,w) -> {
                            String name = title.getText().toString().trim();
                            createRoom(players, true, name.length() < 3 ? "LUDO TOURNAMENT" : name);
                        }).show();
            } else createRoom(players, false, "LUDO FRIENDLY ARENA");
        });
    }

    private void createRoom(int players, boolean tournament, String title) {
        if(!PrimeLudoArenaRules.supportsPlayerCount(players)){
            setStatus("Choose a 2, 3 or 4-player Ludo table.",true);
            return;
        }
        JSONObject body = new JSONObject();
        try {
            body.put("action", tournament ? "create_tournament" : "create_room");
            body.put("max_players", players);
            body.put("title", title);
        } catch (JSONException ignored) { }
        runAction(body, data -> {
            JSONObject room = data.optJSONObject("room");
            if (room == null) {
                setStatus("The Ludo service returned an incomplete room.", true);
                return;
            }
            openRoom(room, true);
            String code = data.optString("share_code", room.optString("room_code", ""));
            new AlertDialog.Builder(context).setTitle("LUDO TABLE CREATED")
                    .setMessage("Share this private Room Code with " + (players - 1) + " other Game Zone players:\n\n" + code)
                    .setPositiveButton("DONE", null).setNeutralButton("COPY CODE", (d,w) -> copyCode(code)).show();
            refreshRooms();
        });
    }

    private void joinRoom() {
        if(remote==null){setStatus("Live rooms need internet. Offline Quick Play is ready above.",true);return;}
        String code = joinCode.getText().toString().trim().toUpperCase(Locale.ROOT);
        if (!code.matches("[A-HJ-NP-Z2-9]{6}")) {
            joinCode.setError("Enter the six-character Ludo Room Code.");
            return;
        }
        JSONObject body = new JSONObject();
        try {
            body.put("action", "join_room");
            body.put("room_code", code);
        } catch (JSONException ignored) { }
        runAction(body, data -> {
            JSONObject room = data.optJSONObject("room");
            if (room != null) openRoom(room, true);
            refreshRooms();
        });
    }

    private void refreshRooms() {
        if (remote == null) {
            if(refreshButton!=null)refreshButton.setEnabled(false);
            setStatus("OFFLINE MODE · Local AI matches are ready. Live rooms need internet.", false);
            return;
        }
        refreshButton.setEnabled(false);
        requestRemote(API + "?action=rooms", "GET", null, (data,error) -> {
            if (refreshButton != null) refreshButton.setEnabled(true);
            if (error != null || data == null) {
                setStatus("Ludo tables could not load · " + shortText(error), true);
                return;
            }
            rooms = array(data, "rooms");
            renderRooms();
        });
    }

    private void renderRooms() {
        roomsHost.removeAllViews();
        if (rooms.length() == 0) {
            roomsHost.addView(text("No active Ludo tables are linked to this account yet. Create a room or join with a friend's private code.", 9, 0xFF7B919D, false));
            return;
        }
        for (int i = 0; i < rooms.length(); i++) {
            JSONObject room = rooms.optJSONObject(i);
            if (room == null) continue;
            String code = room.optString("room_code", "");
            String title = room.optString("title", room.optString("mode","LUDO"));
            Button open = button(title + "  ·  " + code + "  ·  " + room.optInt("player_count") + "/" + room.optInt("max_players"), false);
            LayoutParams lp = new LayoutParams(-1, dp(43));
            lp.topMargin = dp(5);
            roomsHost.addView(open, lp);
            open.setOnClickListener(v -> loadRoom(code));
        }
    }

    private void loadRoom(String code) {
        if(remote==null){setStatus("Live room lookup needs internet. Offline Quick Play is available.",true);return;}
        offlineMatch=false;
        requestRemote(API + "?action=room&room_code=" + android.net.Uri.encode(code), "GET", null, (data,error) -> {
            if (error != null || data == null) {
                setStatus("This private Ludo table could not load · " + shortText(error), true);
                return;
            }
            openRoom(data.optJSONObject("room"), true);
        });
    }

    private void openRoom(JSONObject room, boolean schedulePoll) {
        if (room == null) return;
        offlineMatch="offline_computer".equals(room.optString("mode",""));
        offlineAiPending=false;
        currentRoom = room;
        matchId = room.optString("match_id", "");
        try {
            updateRoomModel();
            renderCurrentRoom();
            setStatus(offlineMatch?"OFFLINE MATCH · Playing locally on this phone.":"PRIVATE LUDO ROOM · " + room.optString("room_code",""), false);
            handler.removeCallbacks(poll);
            if (schedulePoll&&!offlineMatch) handler.postDelayed(poll, 3500L);
        } catch (OutOfMemoryError allocationError) {
            android.util.Log.e("PRIME TRADE","Ludo board could not allocate its graphics surface.",allocationError);
            handler.removeCallbacks(poll);
            offlineMatch=false;
            offlineAiPending=false;
            currentRoom=null;
            matchId="";
            pendingDie=null;
            root=null;
            System.gc();
            try {
                roomHost.removeAllViews();
                roomHost.setVisibility(GONE);
            } catch (RuntimeException cleanupError) {
                android.util.Log.w("PRIME TRADE","Ludo low-memory cleanup was incomplete.",cleanupError);
            }
            setStatus("Ludo entered low-memory safe mode. The PRIME TRADE workspace remains open; close other apps and retry.",true);
            Toast.makeText(context,"Ludo graphics need more free memory. PRIME TRADE is still open.",Toast.LENGTH_LONG).show();
        }
    }

    private void loadCurrentRoom(boolean quiet) {
        if (offlineMatch||remote==null||matchId.isEmpty()) return;
        requestRemote(API + "?action=room&match_id=" + android.net.Uri.encode(matchId), "GET", null, (data,error) -> {
            if (error != null || data == null) {
                if (!quiet) setStatus("Ludo table refresh failed · " + shortText(error), true);
                return;
            }
            JSONObject next = data.optJSONObject("room");
            if (next != null) {
                long oldVersion = currentRoom == null ? -1L : currentRoom.optLong("version", -1L);
                long newVersion = next.optLong("version", -1L);
                if (newVersion == oldVersion) return;
                currentRoom = next;
                updateRoomModel();
                renderCurrentRoom();
            }
        });
    }

    private void updateRoomModel() {
        if (currentRoom == null) return;
        currentPlayers = array(currentRoom,"players");
        legalPawns = array(currentRoom,"legal_pawns");
        mySeat = currentRoom.optInt("my_seat",-1);
        currentTurnSeat = currentRoom.optInt("current_turn_seat",-1);
        pendingDie = currentRoom.isNull("pending_die") ? null :
                (currentRoom.has("pending_die") ? currentRoom.optInt("pending_die",0) : null);
        if (currentRoom.opt("pending_die") == JSONObject.NULL) pendingDie = null;
        myTurn = currentRoom.optBoolean("my_turn", false);
    }

    private boolean roomInProgress() {
        if (currentRoom == null) return false;
        String value = currentRoom.optString("status","");
        return "waiting".equals(value) || "active".equals(value);
    }

    private void renderCurrentRoom() {
        if (currentRoom == null) return;
        if (root == null) {
            root = new LinearLayout(context);
            roomHost.addView(root, new LayoutParams(-1, -2));
        } else {
            root.removeAllViews();
        }
        roomHost.setVisibility(VISIBLE);
        root.setOrientation(VERTICAL);
        root.setPadding(dp(10),dp(10),dp(10),dp(12));
        root.setBackground(PrimeGameUi.arcadeSurfaceDrawable(context,0xFFFAFCFF,0xFFE8F1F7,0xFFC3DCE8,15,0xFF21B8B4));
        root.setElevation(dp(3));

        LinearLayout top = new LinearLayout(context);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text(currentRoom.optString("title","LUDO ARENA"), 14, 0xFF153C55, true);
        top.addView(title,new LayoutParams(0,-2,1));
        Button close = button(offlineMatch?"EXIT OFFLINE MATCH":"BACK TO ROOMS",false);
        top.addView(close,new LayoutParams(dp(112),dp(37)));
        close.setOnClickListener(v -> {
            handler.removeCallbacks(poll);
            offlineMatch=false;offlineAiPending=false;pendingDie=null;lastDiceValue=null;
            currentRoom = null;
            matchId = "";
            root = null;
            roomHost.removeAllViews();
            roomHost.setVisibility(GONE);
            refreshRooms();
        });
        root.addView(top);

        roomCodeLabel = text(offlineMatch?"LOCAL OFFLINE MATCH · PLAYING ON THIS PHONE":"ROOM CODE · " + currentRoom.optString("room_code",""), 9, 0xFF668091, true);
        LayoutParams codeLp = new LayoutParams(-1,-2);
        codeLp.topMargin = dp(6);
        root.addView(roomCodeLabel,codeLp);
        turnLabel = text("",10,0xFF23756A,true);
        LayoutParams turnLp = new LayoutParams(-1,-2);
        turnLp.topMargin = dp(6);
        root.addView(turnLabel,turnLp);

        board = new BoardView(context);
        board.setOnPawnTap(this::movePawn);
        LayoutParams boardLp = new LayoutParams(-1,-2);
        boardLp.topMargin=dp(8);
        root.addView(board,boardLp);

        LinearLayout diceRow = new LinearLayout(context);
        diceRow.setGravity(Gravity.CENTER_VERTICAL);
        diceView = new DiceView(context);
        diceView.setValue(pendingDie!=null?pendingDie:lastDiceValue,animateNextDice);
        animateNextDice=false;
        diceRow.addView(diceView,new LayoutParams(dp(58),dp(58)));
        diceLabel = text("Dice · waiting",11,0xFF153C55,true);
        diceRow.addView(diceLabel,new LayoutParams(0,dp(45),1));
        rollButton = button("ROLL DICE",true);
        diceRow.addView(rollButton,new LayoutParams(dp(120),dp(45)));
        LayoutParams diceLp = new LayoutParams(-1,-2);
        diceLp.topMargin=dp(7);
        root.addView(diceRow,diceLp);
        rollButton.setOnClickListener(v -> rollDice());

        startButton = button("START LUDO TABLE",false);
        LayoutParams startLp = new LayoutParams(-1,dp(42));
        startLp.topMargin=dp(7);
        root.addView(startButton,startLp);
        startButton.setOnClickListener(v -> startGame());

        LinearLayout players = new LinearLayout(context);
        players.setOrientation(VERTICAL);
        LayoutParams playerLp = new LayoutParams(-1,-2);
        playerLp.topMargin=dp(8);
        root.addView(players,playerLp);
        for(int i=0;i<currentPlayers.length();i++) {
            JSONObject p=currentPlayers.optJSONObject(i); if(p==null)continue;
            int seat=p.optInt("seat",i),playerColor=colorFor(p.optString("color",""));
            boolean isTurn=seat==currentTurnSeat&&"active".equals(currentRoom.optString("status",""));
            int finished=Math.max(0,Math.min(4,p.optInt("finished_count",0)));
            LinearLayout playerCard=new LinearLayout(context);
            playerCard.setOrientation(VERTICAL);
            playerCard.setPadding(dp(9),dp(7),dp(9),dp(7));
            playerCard.setBackground(rounded(isTurn?0xFFE8F3F1:0xFFF8FAFB,10,isTurn?playerColor:0xFFDCE6EC));
            String label = p.optString("color","PLAYER")+"  ·  "+p.optString("display_name","Player")
                    +(seat==mySeat?"  ·  YOU":"")+(isTurn?"  ·  TURN":"")
                    +"  ·  FINISHED "+finished+"/4";
            TextView row=text(label,8.5f,playerColor,true);
            playerCard.addView(row,new LayoutParams(-1,-2));
            ProgressBar progress=new ProgressBar(context,null,android.R.attr.progressBarStyleHorizontal);
            progress.setMax(4);progress.setProgress(finished);
            if(android.os.Build.VERSION.SDK_INT>=21){
                progress.setProgressTintList(android.content.res.ColorStateList.valueOf(playerColor));
                progress.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFFE1E8EA));
            }
            LayoutParams progressLp=new LayoutParams(-1,dp(4));
            progressLp.topMargin=dp(6);
            playerCard.addView(progress,progressLp);
            LayoutParams playerCardLp=new LayoutParams(-1,-2);
            playerCardLp.topMargin=dp(4);
            players.addView(playerCard,playerCardLp);
        }
        Button refresh=button(offlineMatch?"LOCAL MATCH · NO SERVER SYNC":"REFRESH ROOM",false);
        LayoutParams refreshLp=new LayoutParams(-1,dp(39));
        refreshLp.topMargin=dp(7);
        root.addView(refresh,refreshLp);
        refresh.setEnabled(!offlineMatch);
        if(!offlineMatch)refresh.setOnClickListener(v->loadCurrentRoom(false));

        // The match view belongs inside roomHost, which is the dedicated container
        // hidden on the room list screen. Re-rendering must not attach the same View twice.
        if (root.getParent() == null) roomHost.addView(root,new LayoutParams(-1,-2));
        if(refreshButton!=null)refreshButton.setVisibility(offlineMatch?GONE:VISIBLE);
        updateBoard();
    }

    private void startGame() {
        if (currentRoom == null) return;
        JSONObject body=baseAction("start");
        runAction(body,data->{
            JSONObject room=data.optJSONObject("room");
            if(room!=null)openRoom(room,true);
        });
    }

    private void startOfflineMatch(){
        handler.removeCallbacks(poll);
        offlineMatch=true;offlineAiPending=false;requestBusy=false;
        pendingDie=null;lastDiceValue=null;animateNextDice=false;
        JSONObject room=new JSONObject();JSONArray seats=new JSONArray();
        try{
            for(int seat=0;seat<4;seat++){
                if(seat!=0&&seat!=2){seats.put(JSONObject.NULL);continue;}
                JSONObject player=new JSONObject();JSONArray pawns=new JSONArray();
                for(int pawn=0;pawn<4;pawn++)pawns.put(-1);
                player.put("seat",seat);player.put("color",seat==0?"RED":"YELLOW");
                player.put("display_name",seat==0?"YOU":"PRIME TRADE AI");
                player.put("is_me",seat==0);player.put("is_computer",seat==2);
                player.put("pawns",pawns);player.put("finished_count",0);seats.put(player);
            }
            room.put("match_id","offline-"+System.currentTimeMillis());room.put("room_code","LOCAL");
            room.put("title","OFFLINE LUDO · YOU VS PRIME TRADE AI");room.put("status","active");
            room.put("mode","offline_computer");room.put("players",seats);room.put("player_count",2);room.put("max_players",2);
            room.put("my_seat",0);room.put("my_turn",true);room.put("current_turn_seat",0);room.put("current_turn_color","RED");
            room.put("pending_die",JSONObject.NULL);room.put("legal_pawns",new JSONArray());room.put("move_log",new JSONArray());room.put("version",1);
        }catch(JSONException error){setStatus("The offline Ludo match could not start.",true);offlineMatch=false;return;}
        roomHost.removeAllViews();roomHost.setVisibility(GONE);
        root=null;currentRoom=null;matchId="";
        openRoom(room,false);
        if(currentRoom==null)return;
        setStatus("OFFLINE MATCH READY · No internet required. Moves are processed on this phone.",false);
        Toast.makeText(context,"Offline Ludo started · You play Red against PRIME TRADE AI.",Toast.LENGTH_LONG).show();
    }

    private boolean isSafeGlobalCell(int cell){
        return cell==0||cell==8||cell==13||cell==21||cell==26||cell==34||cell==39||cell==47;
    }
    private int globalTrackCell(int seat,int progress){return (START_OFFSETS[seat][0]+progress)%52;}

    private JSONArray offlineLegalPawns(int seat,int dice){
        JSONArray legal=new JSONArray();
        JSONObject player=seat>=0&&seat<4?currentPlayers.optJSONObject(seat):null;
        JSONArray pawns=player==null?null:player.optJSONArray("pawns");
        if(pawns==null)return legal;
        for(int i=0;i<4;i++){
            int progress=pawns.optInt(i,-1);
            if(progress==-1&&dice==6)legal.put(i);
            else if(progress>=0&&progress<57&&progress+dice<=57)legal.put(i);
        }
        return legal;
    }

    private void rollOfflineDice(boolean computer){
        if(!offlineMatch||currentRoom==null||!"active".equals(currentRoom.optString("status","")))return;
        int seat=currentTurnSeat;if(seat!=0&&seat!=2)return;
        int dice=offlineRandom.nextInt(6)+1;lastDiceValue=dice;animateNextDice=true;
        JSONArray legal=offlineLegalPawns(seat,dice);
        try{currentRoom.put("pending_die",dice);currentRoom.put("legal_pawns",legal);currentRoom.put("version",currentRoom.optInt("version",0)+1);}catch(JSONException ignored){}
        updateRoomModel();renderCurrentRoom();
        if(legal.length()==0){
            setStatus((computer?"PRIME TRADE AI":"YOUR")+" rolled "+dice+" · No legal pawn. Turn passes automatically.",false);
            handler.postDelayed(()->{
                if(!attached||!offlineMatch||currentRoom==null||"completed".equals(currentRoom.optString("status","")))return;
                try{
                    int next=dice==6?seat:(seat==0?2:0);
                    currentRoom.put("pending_die",JSONObject.NULL);currentRoom.put("legal_pawns",new JSONArray());
                    currentRoom.put("current_turn_seat",next);currentRoom.put("current_turn_color",next==0?"RED":"YELLOW");
                    currentRoom.put("my_turn",next==0);currentRoom.put("version",currentRoom.optInt("version",0)+1);
                }catch(JSONException ignored){}
                updateRoomModel();renderCurrentRoom();if(currentTurnSeat==2)scheduleOfflineAiTurn();
            },850L);
            return;
        }
        setStatus((computer?"PRIME TRADE AI":"YOUR")+" dice roll · "+dice+(computer?" · AI is choosing a move.":" · Select a highlighted pawn."),false);
        if(computer){
            int pawn=chooseOfflineAiPawn(legal,seat,dice);offlineAiPending=true;
            handler.postDelayed(()->{
                offlineAiPending=false;
                if(attached&&offlineMatch&&currentRoom!=null&&currentTurnSeat==2&&pendingDie!=null)applyOfflineMove(2,pawn);
            },950L);
        }
    }

    private int chooseOfflineAiPawn(JSONArray legal,int seat,int dice){
        int chosen=legal.optInt(0,0),best=Integer.MIN_VALUE;
        JSONObject player=currentPlayers.optJSONObject(seat);JSONArray pawns=player==null?null:player.optJSONArray("pawns");
        for(int i=0;i<legal.length();i++){
            int pawn=legal.optInt(i,-1);if(pawn<0||pawn>3||pawns==null)continue;
            int progress=pawns.optInt(pawn,-1),next=progress<0?0:progress+dice,score=next*8;
            if(progress<0)score+=18;if(next==57)score+=250;if(next>=52)score+=24;
            if(next>=0&&next<=51&&!isSafeGlobalCell(globalTrackCell(seat,next))){
                for(int opponent=0;opponent<4;opponent++){
                    if(opponent==seat)continue;
                    JSONObject rival=currentPlayers.optJSONObject(opponent);JSONArray rivalPawns=rival==null?null:rival.optJSONArray("pawns");
                    if(rivalPawns==null)continue;
                    for(int j=0;j<rivalPawns.length();j++){
                        int rivalProgress=rivalPawns.optInt(j,-1);
                        if(rivalProgress>=0&&rivalProgress<=51&&globalTrackCell(opponent,rivalProgress)==globalTrackCell(seat,next))score+=140;
                    }
                }
            }
            if(score>best){best=score;chosen=pawn;}
        }
        return chosen;
    }

    private void scheduleOfflineAiTurn(){
        if(!offlineMatch||offlineAiPending||currentRoom==null||currentTurnSeat!=2||!"active".equals(currentRoom.optString("status","")))return;
        offlineAiPending=true;
        handler.postDelayed(()->{
            offlineAiPending=false;
            if(attached&&offlineMatch&&currentRoom!=null&&currentTurnSeat==2&&pendingDie==null)rollOfflineDice(true);
        },800L);
    }

    private void applyOfflineMove(int seat,int pawn){
        if(!offlineMatch||currentRoom==null||currentTurnSeat!=seat||pendingDie==null||pawn<0||pawn>3)return;
        JSONObject player=currentPlayers.optJSONObject(seat);JSONArray pawns=player==null?null:player.optJSONArray("pawns");
        if(pawns==null)return;int dice=pendingDie;boolean legal=false;
        for(int i=0;i<legalPawns.length();i++)if(legalPawns.optInt(i,-1)==pawn)legal=true;
        if(!legal){if(seat==0)Toast.makeText(context,"Choose one of the glowing legal pawns.",Toast.LENGTH_SHORT).show();return;}
        int oldProgress=pawns.optInt(pawn,-1),nextProgress=oldProgress<0?0:oldProgress+dice;
        if(nextProgress>57)return;int captured=0;
        try{
            pawns.put(pawn,nextProgress);player.put("finished_count",countFinished(pawns));
            if(nextProgress>=0&&nextProgress<=51&&!isSafeGlobalCell(globalTrackCell(seat,nextProgress))){
                for(int rivalSeat=0;rivalSeat<4;rivalSeat++){
                    if(rivalSeat==seat)continue;
                    JSONObject rival=currentPlayers.optJSONObject(rivalSeat);JSONArray rivalPawns=rival==null?null:rival.optJSONArray("pawns");
                    if(rivalPawns==null)continue;
                    for(int j=0;j<rivalPawns.length();j++){
                        int rivalProgress=rivalPawns.optInt(j,-1);
                        if(rivalProgress>=0&&rivalProgress<=51&&globalTrackCell(rivalSeat,rivalProgress)==globalTrackCell(seat,nextProgress)){
                            rivalPawns.put(j,-1);rival.put("finished_count",countFinished(rivalPawns));captured++;
                        }
                    }
                }
            }
            currentRoom.put("players",currentPlayers);currentRoom.put("pending_die",JSONObject.NULL);currentRoom.put("legal_pawns",new JSONArray());
            if(countFinished(pawns)>=4){
                currentRoom.put("status","completed");currentRoom.put("winner_color",seat==0?"RED":"YELLOW");
                currentRoom.put("result",seat==0?"YOU WON THE OFFLINE LUDO MATCH":"PRIME TRADE AI WON THE OFFLINE LUDO MATCH");
                currentRoom.put("my_turn",false);
            }else{
                int next=(dice==6||captured>0||nextProgress==57)?seat:(seat==0?2:0);
                currentRoom.put("current_turn_seat",next);currentRoom.put("current_turn_color",next==0?"RED":"YELLOW");currentRoom.put("my_turn",next==0);
            }
            currentRoom.put("version",currentRoom.optInt("version",0)+1);
        }catch(JSONException ignored){}
        updateRoomModel();renderCurrentRoom();
        String actor=seat==0?"You":"PRIME TRADE AI";
        if("completed".equals(currentRoom.optString("status",""))){
            boolean won=seat==0;setStatus(won?"🏆 YOU WON · OFFLINE LUDO":"PRIME TRADE AI WON · TRY AGAIN",!won);
            Toast.makeText(context,won?"Excellent! You won the offline match.":"PRIME TRADE AI won this round.",Toast.LENGTH_LONG).show();
        }else{
            setStatus(actor+" moved pawn "+(pawn+1)+(captured>0?" · captured "+captured+" pawn(s)":"")+".",false);
            if(currentTurnSeat==2)scheduleOfflineAiTurn();
        }
    }

    private int countFinished(JSONArray pawns){
        int count=0;if(pawns!=null)for(int i=0;i<pawns.length();i++)if(pawns.optInt(i,-1)>=57)count++;
        return count;
    }

    private void rollDice() {
        if(currentRoom==null||!myTurn||pendingDie!=null)return;
        if(offlineMatch){rollOfflineDice(false);return;}
        JSONObject body=baseAction("roll");
        runAction(body,data->{
            int rolled=data.optInt("dice",0);
            if(rolled>=1&&rolled<=6)lastDiceValue=rolled;
            animateNextDice=true;
            JSONObject room=data.optJSONObject("room");
            if(room!=null)openRoom(room,true);
        });
    }

    private void movePawn(int pawn) {
        if(currentRoom==null||!myTurn||pendingDie==null||requestBusy)return;
        if(offlineMatch){applyOfflineMove(0,pawn);return;}
        JSONObject body=baseAction("move");
        try{body.put("pawn",pawn);}catch(JSONException ignored){}
        runAction(body,data->{
            JSONObject room=data.optJSONObject("room");
            if(room!=null)openRoom(room,true);
            if(data.optInt("captured",0)>0)Toast.makeText(context,"A rival pawn returned to its yard!",Toast.LENGTH_SHORT).show();
        });
    }

    private JSONObject baseAction(String action) {
        JSONObject result=new JSONObject();
        try {
            result.put("action",action);
            result.put("match_id",matchId);
        } catch(JSONException ignored){}
        return result;
    }

    private void runAction(JSONObject body, java.util.function.Consumer<JSONObject> onSuccess) {
        if(remote==null){setStatus("Live rooms need internet. You can still play offline against PRIME TRADE AI.",true);return;}
        if(requestBusy)return;
        requestBusy=true;
        setStatus("Checking this move with the Ludo server…",false);
        requestRemote(API,"POST",body,(data,error)->{
            requestBusy=false;
            if(error!=null||data==null){
                setStatus("Ludo action could not be completed · "+shortText(error),true);
                loadCurrentRoom(true);
                return;
            }
            if(onSuccess!=null)onSuccess.accept(data);
            setStatus("SERVER CONFIRMED · LUDO TABLE UPDATED",false);
            refreshRooms();
        });
    }

    private void updateBoard() {
        if(board==null||currentRoom==null)return;
        board.setState(currentRoom);
        if(offlineMatch&&"active".equals(currentRoom.optString("status",""))){
            turnLabel.setText(myTurn?(pendingDie==null?"YOUR TURN · ROLL THE DICE":"YOUR TURN · SELECT A GLOWING PAWN"):"PRIME TRADE AI · THINKING / MOVING");
        } else if("waiting".equals(currentRoom.optString("status",""))) {
            int capacity=currentRoom.optInt("max_players",3);
            int remaining=PrimeLudoArenaRules.seatsRemaining(currentPlayers.length(),capacity);
            turnLabel.setText("WAITING FOR "+remaining+" MORE PLAYER(S) · "+currentPlayers.length()+"/"+capacity+" SEATS");
        } else if("completed".equals(currentRoom.optString("status",""))) {
            turnLabel.setText("🏆 WINNER · "+currentRoom.optString("winner_color","LUDO PLAYER"));
        } else {
            turnLabel.setText(myTurn?"YOUR TURN · "+(pendingDie==null?"ROLL THE DICE":"SELECT A HIGHLIGHTED PAWN"):
                    "WAITING FOR "+currentRoom.optString("current_turn_color","NEXT PLAYER"));
        }
        diceLabel.setText(pendingDie==null?"DICE · "+(myTurn?"Ready to roll":"Waiting for turn"):
                "DICE RESULT · "+pendingDie+" · SELECT A LEGAL PAWN");
        rollButton.setEnabled("active".equals(currentRoom.optString("status",""))&&myTurn&&pendingDie==null&&!requestBusy);
        boolean fullPrivateRoom=PrimeLudoArenaRules.canHostStart(
                offlineMatch,
                "waiting".equals(currentRoom.optString("status","")),
                mySeat,
                currentRoom.optInt("player_count",currentPlayers.length()),
                currentRoom.optInt("max_players",3));
        startButton.setVisibility(fullPrivateRoom?View.VISIBLE:View.GONE);
        startButton.setEnabled(fullPrivateRoom&&!requestBusy);
        rollButton.setText(myTurn?(pendingDie==null?"ROLL DICE":"SELECT PAWN"):(offlineMatch?"AI TURN":"WAIT"));
    }

    /**
     * The Android HTTP transport normally marshals callbacks to the UI thread, but this
     * view is also used with local/test transports. Enforce one UI-thread boundary here
     * so a callback from any transport can never mutate the board from a worker thread.
     */
    private void requestRemote(String path,String method,JSONObject body,NativeWorkspaceView.RemoteCallback callback) {
        if (remote == null || callback == null) {
            postUi(() -> callbackIfPresent(callback, null, "Live Ludo rooms need an internet connection."));
            return;
        }
        try {
            remote.request(path,method,body,(data,error) -> postUi(() -> callbackIfPresent(callback,data,error)));
        } catch (RuntimeException requestError) {
            String message=requestError.getMessage()==null?"The Ludo service could not be reached.":requestError.getMessage();
            postUi(() -> callbackIfPresent(callback,null,message));
        }
    }

    private void callbackIfPresent(NativeWorkspaceView.RemoteCallback callback,JSONObject data,String error) {
        try {
            callback.complete(data,error);
        } catch (RuntimeException uiError) {
            android.util.Log.e("PRIME TRADE","Ludo response could not be rendered safely.",uiError);
            setStatus("Ludo is still open. Refresh the room list and try again.",true);
        }
    }

    private void postUi(Runnable action) {
        if (action == null) return;
        if (Looper.myLooper() == Looper.getMainLooper()) action.run();
        else handler.post(action);
    }

    private void setStatus(String value,boolean error){
        if(status!=null){status.setText(value);status.setTextColor(error?0xFFB54E49:0xFF668091);}
    }

    private int colorFor(String name){
        if("RED".equalsIgnoreCase(name))return COLORS[0];
        if("GREEN".equalsIgnoreCase(name))return COLORS[1];
        if("YELLOW".equalsIgnoreCase(name))return 0xFFD49A2D;
        return COLORS[3];
    }

    private JSONArray array(JSONObject object,String key){
        JSONArray value=object==null?null:object.optJSONArray(key);
        return value==null?new JSONArray():value;
    }

    private LinearLayout panel(){
        LinearLayout view=new LinearLayout(context);
        view.setOrientation(VERTICAL);
        view.setPadding(dp(12),dp(11),dp(12),dp(12));
        view.setBackground(PrimeGameUi.arcadeSurfaceDrawable(context,0xFFFFFFFF,0xFFF0F7FC,0xFFC8DDE8,13,0xFF27B9B4));
        view.setElevation(dp(2));
        return view;
    }

    private Button button(String label,boolean primary){
        Button b=new Button(context);
        b.setText(label);b.setAllCaps(false);b.setTextSize(8.5f);
        b.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
        b.setTextColor(primary?0xFF173D4D:0xFF315A6A);
        b.setBackground(rounded(primary?0xFFFFDB91:0xFFEAF2F6,11,primary?0xFFE8C581:0xFFD4E1E9));
        return b;
    }

    private TextView text(String value,float size,int color,boolean bold){
        TextView view=new TextView(context);
        view.setText(value);view.setTextSize(size);view.setTextColor(color);
        if(bold)view.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
        return view;
    }

    private GradientDrawable rounded(int color,int radius,int border){
        GradientDrawable d=new GradientDrawable();
        d.setColor(color);d.setCornerRadius(dp(radius));
        if(border!=0)d.setStroke(dp(1),border);
        return d;
    }

    private void copyCode(String code){
        android.content.ClipboardManager clipboard=(android.content.ClipboardManager)context.getSystemService(Context.CLIPBOARD_SERVICE);
        if(clipboard!=null){clipboard.setPrimaryClip(android.content.ClipData.newPlainText("PRIME TRADE Ludo Room Code",code));Toast.makeText(context,"Ludo Room Code copied.",Toast.LENGTH_SHORT).show();}
    }

    private int dp(float value){return Math.round(value*getResources().getDisplayMetrics().density);}

    private String shortText(String value){
        String clean=String.valueOf(value==null?"":value).replace('\n',' ').trim();
        return clean.length()>100?clean.substring(0,100)+"…":clean;
    }

    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();attached=true;if(!offlineMatch&&roomInProgress())handler.postDelayed(poll,3500L);}
    @Override protected void onDetachedFromWindow(){attached=false;offlineAiPending=false;handler.removeCallbacks(poll);super.onDetachedFromWindow();}

    private final class DiceView extends View {
        private final Paint diePaint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private int value;
        private boolean rolling;
        private long startedAt;

        DiceView(Context context){
            super(context);
            int tier=PrimeGamePerformanceProfile.tier(context);
            setLayerType(tier>=PrimeGamePerformanceProfile.HIGH?View.LAYER_TYPE_HARDWARE:View.LAYER_TYPE_NONE,null);
            setContentDescription("PRIME TRADE Ludo dice");
        }

        void setValue(Integer next,boolean animate){
            value=next==null?0:Math.max(0,Math.min(6,next));
            rolling=animate;
            startedAt=SystemClock.uptimeMillis();
            setContentDescription(value>0?"Ludo dice result "+value:"Ludo dice ready");
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            float side=Math.min(getWidth(),getHeight())*.62f;
            float cx=getWidth()*.5f,cy=getHeight()*.5f;
            long elapsed=SystemClock.uptimeMillis()-startedAt;
            float phase=rolling?Math.min(1f,elapsed/820f):1f;
            float lift=rolling?(float)Math.sin(phase*Math.PI)*dp(7):0f;
            float angle=rolling?(1f-phase)*520f-8f:-8f;
            canvas.save();
            canvas.translate(cx,cy-lift);
            canvas.rotate(angle);
            canvas.scale(rolling?(.88f+.12f*phase):1f,rolling?(.88f+.12f*phase):1f);
            float half=side*.5f,depth=side*.17f;
            RectF face=new RectF(-half,-half,half,half);
            diePaint.setColor(0x44000000);
            canvas.drawOval(-half*.9f,half*.78f,half*.9f,half*1.12f,diePaint);

            Path top=new Path();
            top.moveTo(-half,-half);top.lineTo(half,-half);top.lineTo(half+depth,-half-depth*.62f);top.lineTo(-half+depth,-half-depth*.62f);top.close();
            diePaint.setShader(new LinearGradient(-half,-half,half+depth,-half-depth,
                    new int[]{0xFFFFFFFF,0xFFDCE7E2},null,Shader.TileMode.CLAMP));
            canvas.drawPath(top,diePaint);diePaint.setShader(null);

            Path right=new Path();
            right.moveTo(half,-half);right.lineTo(half+depth,-half-depth*.62f);right.lineTo(half+depth,half-depth*.62f);right.lineTo(half,half);right.close();
            diePaint.setShader(new LinearGradient(half,-half,half+depth,half,
                    new int[]{0xFFC2D1CC,0xFF8EA9A2},null,Shader.TileMode.CLAMP));
            canvas.drawPath(right,diePaint);diePaint.setShader(null);

            diePaint.setShader(new LinearGradient(-half,-half,half,half,
                    new int[]{0xFFFFFFFF,0xFFE6EEEA,0xFFC7D8D1},null,Shader.TileMode.CLAMP));
            canvas.drawRoundRect(face,side*.14f,side*.14f,diePaint);diePaint.setShader(null);
            diePaint.setStyle(Paint.Style.STROKE);diePaint.setStrokeWidth(dp(1.1f));diePaint.setColor(0xFFFDFEFF);
            canvas.drawRoundRect(face,side*.14f,side*.14f,diePaint);diePaint.setStyle(Paint.Style.FILL);

            if(value>=1&&value<=6){
                boolean[][] dots=new boolean[3][3];
                if(value==1)dots[1][1]=true;
                if(value==2){dots[0][0]=true;dots[2][2]=true;}
                if(value==3){dots[0][0]=true;dots[1][1]=true;dots[2][2]=true;}
                if(value==4){dots[0][0]=true;dots[0][2]=true;dots[2][0]=true;dots[2][2]=true;}
                if(value==5){dots[0][0]=true;dots[0][2]=true;dots[1][1]=true;dots[2][0]=true;dots[2][2]=true;}
                if(value==6){for(int col=0;col<3;col++){dots[0][col]=true;dots[2][col]=true;}}
                diePaint.setColor(0xFF17384D);
                float[] grid={-.27f,0f,.27f};
                for(int row=0;row<3;row++)for(int col=0;col<3;col++)if(dots[row][col]){
                    float x=grid[col]*side,y=grid[row]*side,r=side*.055f;
                    canvas.drawCircle(x,y,r,diePaint);
                    diePaint.setColor(0x66FFFFFF);canvas.drawCircle(x-r*.27f,y-r*.3f,r*.3f,diePaint);
                    diePaint.setColor(0xFF17384D);
                }
            }else{
                diePaint.setColor(0xFF345468);diePaint.setTypeface(Typeface.DEFAULT_BOLD);
                diePaint.setTextAlign(Paint.Align.CENTER);diePaint.setTextSize(side*.42f);
                canvas.drawText("·",0,side*.14f,diePaint);diePaint.setTextAlign(Paint.Align.LEFT);diePaint.setTypeface(Typeface.DEFAULT);
            }
            canvas.restore();
            if(rolling&&elapsed<820L){
                // Keep a smooth roll while respecting each device's animation budget.
                postInvalidateDelayed(PrimeGamePerformanceProfile.ambientFrameIntervalMs(context));
            }else rolling=false;
        }
    }

    private final class BoardView extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private JSONObject state;
        interface PawnTapListener { void onPawnTap(int pawn); }
        private PawnTapListener pawnTapListener;
        private int turn=-1;
        private int self=-1;
        private JSONArray players=new JSONArray();
        private JSONArray legal=new JSONArray();
        private float cell;
        private float boardLeft,boardTop,boardSize;
        private final boolean animateLegalHints;
        private final long legalHintFrameMs;
        private boolean renderFailed;

        BoardView(Context context){
            super(context);
            int tier=PrimeGamePerformanceProfile.tier(context);
            setLayerType(tier>=PrimeGamePerformanceProfile.HIGH?View.LAYER_TYPE_HARDWARE:View.LAYER_TYPE_NONE,null);
            animateLegalHints=tier>=PrimeGamePerformanceProfile.BALANCED;
            legalHintFrameMs=PrimeGamePerformanceProfile.ambientFrameIntervalMs(context);
            setMinimumHeight(dp(280));
            setContentDescription("PRIME TRADE Ludo 15 by 15 board. Tap a highlighted pawn to move it.");
        }

        void setOnPawnTap(PawnTapListener listener){this.pawnTapListener=listener;}

        void setState(JSONObject state){
            this.state=state;
            this.players=array(state,"players");
            this.legal=array(state,"legal_pawns");
            this.self=state.optInt("my_seat",-1);
            this.turn=state.optInt("current_turn_seat",-1);
            invalidate();
        }

        @Override protected void onMeasure(int widthMeasureSpec,int heightMeasureSpec){
            int width=MeasureSpec.getSize(widthMeasureSpec);
            if(width<=0)width=dp(320);
            int desired=Math.min(width,dp(510));
            int targetHeight=Math.max(dp(280),desired);
            setMeasuredDimension(width,resolveSize(targetHeight,heightMeasureSpec));
        }

        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            if(renderFailed){
                drawLowMemoryFallback(canvas);
                return;
            }
            if(state==null||getWidth()<=dp(8)||getHeight()<=dp(8))return;
            try{
                boardSize=Math.min(getWidth(),getHeight())-dp(8);
                if(boardSize<=0f)return;
                boardLeft=(getWidth()-boardSize)/2f;
                boardTop=(getHeight()-boardSize)/2f;
                cell=boardSize/15f;
                drawBoard(canvas);
                drawPlayers(canvas);
            }catch(OutOfMemoryError|RuntimeException renderError){
                renderFailed=true;
                paint.reset();
                android.util.Log.e("PRIME TRADE","Ludo board frame switched to the safe fallback renderer.",renderError);
                drawLowMemoryFallback(canvas);
                setContentDescription("Ludo board temporarily unavailable because this device is low on graphics memory.");
                setStatus("Ludo graphics paused safely. PRIME TRADE is still open; close other apps before retrying.",true);
            }
        }

        private void drawLowMemoryFallback(Canvas canvas){
            paint.reset();
            paint.setAntiAlias(true);
            paint.setColor(0xFF0A263D);
            canvas.drawColor(0xFF0A263D);
            paint.setColor(0xFFFFD98A);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
            paint.setTextSize(dp(15));
            canvas.drawText("LUDO SAFE MODE",getWidth()*.5f,getHeight()*.46f,paint);
            paint.setColor(0xFFD8E7EF);
            paint.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));
            paint.setTextSize(dp(10));
            canvas.drawText("Close other apps, then reopen Ludo.",getWidth()*.5f,getHeight()*.54f,paint);
            paint.setTextAlign(Paint.Align.LEFT);
        }

        private void drawBoard(Canvas canvas){
            RectF boardRect=new RectF(boardLeft,boardTop,boardLeft+boardSize,boardTop+boardSize);
            paint.setShader(new LinearGradient(boardLeft,boardTop,boardLeft+boardSize,boardTop+boardSize,
                    new int[]{0xFF1C5872,0xFF092A43,0xFF061A30,0xFF174A5C},
                    new float[]{0f,.36f,.72f,1f},Shader.TileMode.CLAMP));
            paint.setStyle(Paint.Style.FILL);
            canvas.drawRoundRect(boardRect,cell*.45f,cell*.45f,paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(cell*.06f);
            paint.setColor(0xFFFFD98A);
            canvas.drawRoundRect(boardRect,cell*.45f,cell*.45f,paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f,cell*.018f));
            paint.setColor(0x77FFFFFF);
            RectF innerRim=new RectF(boardRect);
            innerRim.inset(cell*.10f,cell*.10f);
            canvas.drawRoundRect(innerRim,cell*.35f,cell*.35f,paint);
            paint.setStyle(Paint.Style.FILL);

            // Seat order matches the server's clockwise track offsets:
            // red top-left, green bottom-left, yellow bottom-right, blue top-right.
            drawHome(canvas,0,0,0,COLORS[0]);
            drawHome(canvas,0,9,1,COLORS[1]);
            drawHome(canvas,9,9,2,COLORS[2]);
            drawHome(canvas,9,0,3,COLORS[3]);

            for(int i=0;i<TRACK.length;i++){
                int[] p=TRACK[i];
                boolean safe=isSafe(i);
                RectF tile=cellRect(p[0],p[1],.04f);
                paint.setShader(new LinearGradient(tile.left,tile.top,tile.right,tile.bottom,
                        new int[]{safe?0xFFFFF0C5:0xFFFFFFFF,
                                TRACK_COLORS[i%TRACK_COLORS.length],0xFFDCE8F0},null,Shader.TileMode.CLAMP));
                paint.setColor(Color.WHITE);
                canvas.drawRoundRect(tile,cell*.13f,cell*.13f,paint);
                paint.setShader(null);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(cell*.025f);
                paint.setColor(0xFFAFC3D0);
                canvas.drawRoundRect(tile,cell*.13f,cell*.13f,paint);
                paint.setStyle(Paint.Style.FILL);
                if(safe){
                    paint.setColor(0xFFD49A35);
                    drawStar(canvas,centerX(p[1]),centerY(p[0]),cell*.17f);
                }
            }

            drawHomeLane(canvas,0,COLORS[0]);
            drawHomeLane(canvas,1,COLORS[1]);
            drawHomeLane(canvas,2,COLORS[2]);
            drawHomeLane(canvas,3,COLORS[3]);

            // Four coloured triangular finishes meet beneath a raised gold centre.
            float cx=centerX(7),cy=centerY(7);
            Path north=new Path();north.moveTo(cell*6+boardLeft,cell*6+boardTop);north.lineTo(cell*9+boardLeft,cell*6+boardTop);north.lineTo(cx,cy);north.close();
            Path west=new Path();west.moveTo(cell*6+boardLeft,cell*6+boardTop);west.lineTo(cell*6+boardLeft,cell*9+boardTop);west.lineTo(cx,cy);west.close();
            Path south=new Path();south.moveTo(cell*6+boardLeft,cell*9+boardTop);south.lineTo(cell*9+boardLeft,cell*9+boardTop);south.lineTo(cx,cy);south.close();
            Path east=new Path();east.moveTo(cell*9+boardLeft,cell*6+boardTop);east.lineTo(cell*9+boardLeft,cell*9+boardTop);east.lineTo(cx,cy);east.close();
            fillPath(canvas,north,COLORS[0]);fillPath(canvas,west,COLORS[1]);fillPath(canvas,south,COLORS[2]);fillPath(canvas,east,COLORS[3]);
            paint.setShader(new LinearGradient(cx-cell*.45f,cy-cell*.45f,cx+cell*.45f,cy+cell*.45f,
                    new int[]{0xFFFFF0C5,0xFFC49A4A,0xFF75502B},null,Shader.TileMode.CLAMP));
            paint.setColor(Color.WHITE);
            canvas.drawCircle(cx,cy,cell*.43f,paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(cell*.055f);
            paint.setColor(0xFFFFEDB4);
            canvas.drawCircle(cx,cy,cell*.43f,paint);
            paint.setStyle(Paint.Style.FILL);
        }

        private void drawHome(Canvas canvas,int row,int col,int seat,int color){
            RectF base=new RectF(boardLeft+col*cell+cell*.12f,boardTop+row*cell+cell*.12f,
                    boardLeft+(col+6)*cell-cell*.12f,boardTop+(row+6)*cell-cell*.12f);
            paint.setShader(new LinearGradient(base.left,base.top,base.right,base.bottom,
                    new int[]{blend(color,Color.WHITE,.26f),blend(color,0xFF0C2437,.18f),blend(color,Color.BLACK,.2f)},null,Shader.TileMode.CLAMP));
            canvas.drawRoundRect(base,cell*.42f,cell*.42f,paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(cell*.09f);
            paint.setColor(blend(color,Color.WHITE,.55f));
            canvas.drawRoundRect(base,cell*.42f,cell*.42f,paint);
            paint.setStyle(Paint.Style.FILL);
            RectF pad=new RectF(base.left+cell*.72f,base.top+cell*.72f,base.right-cell*.72f,base.bottom-cell*.72f);
            paint.setShader(new LinearGradient(pad.left,pad.top,pad.right,pad.bottom,
                    new int[]{0xFFFCFEFF,0xFFDFE9EE},null,Shader.TileMode.CLAMP));
            canvas.drawRoundRect(pad,cell*.30f,cell*.30f,paint);
            paint.setShader(null);
            paint.setColor(blend(color,0xFF102C3D,.1f));
            for(int p=0;p<4;p++){
                float x=boardLeft+(col+YARD_SPOTS[p][0]+.5f)*cell;
                float y=boardTop+(row+YARD_SPOTS[p][1]+.5f)*cell;
                canvas.drawCircle(x,y,cell*.33f,paint);
            }
        }

        private void drawHomeLane(Canvas canvas,int seat,int color){
            for(int i=0;i<6;i++){
                int row=HOME_LANES[seat][i][0],col=HOME_LANES[seat][i][1];
                RectF tile=cellRect(row,col,.04f);
                paint.setShader(new LinearGradient(tile.left,tile.top,tile.right,tile.bottom,
                        new int[]{blend(color,Color.WHITE,.3f),blend(color,Color.WHITE,.05f)},null,Shader.TileMode.CLAMP));
                canvas.drawRoundRect(tile,cell*.13f,cell*.13f,paint);
                paint.setShader(null);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(cell*.025f);
                paint.setColor(blend(color,0xFF173E4E,.2f));
                canvas.drawRoundRect(tile,cell*.13f,cell*.13f,paint);
                paint.setStyle(Paint.Style.FILL);
            }
        }

        private void drawPlayers(Canvas canvas){
            for(int seat=0;seat<Math.min(4,players.length());seat++){
                JSONObject p=players.optJSONObject(seat);if(p==null)continue;
                JSONArray pawns=p.optJSONArray("pawns");if(pawns==null)continue;
                int color=colorFor(p.optString("color",""));
                for(int index=0;index<4;index++){
                    int progress=pawns.optInt(index,-1);
                    PointF point=tokenPoint(seat,index,progress);
                    boolean selected=seat==self && containsLegal(index);
                    drawToken(canvas,point.x,point.y,cell*.34f,color,selected,progress==57,index+1);
                }
            }
        }

        private PointF tokenPoint(int seat,int pawn,int progress){
            if(seat<0||seat>=4||pawn<0||pawn>=4)return new PointF(centerX(7),centerY(7));
            if(progress==-1){
                int baseRow=seat==0||seat==3?0:9;
                int baseCol=seat==0||seat==1?0:9;
                float x=boardLeft+(baseCol+YARD_SPOTS[pawn][0]+.5f)*cell;
                float y=boardTop+(baseRow+YARD_SPOTS[pawn][1]+.5f)*cell;
                return new PointF(x,y);
            }
            if(progress>=0 && progress<=51){
                int index=(START_OFFSETS[seat][0]+progress)%52;
                return cellCenter(TRACK[index][0],TRACK[index][1]);
            }
            if(progress>=52 && progress<=56){
                return cellCenter(HOME_LANES[seat][progress-52][0],HOME_LANES[seat][progress-52][1]);
            }
            float cx=centerX(7),cy=centerY(7);
            float spread=(pawn-1.5f)*cell*.18f;
            return new PointF(cx+spread,cy+spread*.75f);
        }

        private void drawToken(Canvas canvas,float x,float y,float radius,int color,boolean legal,boolean finished,int pawnNumber){
            canvas.drawOval(x-radius*.78f,y+radius*.58f,x+radius*.78f,y+radius*1.02f,paint);
            if(legal){
                float pulse=animateLegalHints
                        ?.94f+.16f*(.5f+.5f*(float)Math.sin(SystemClock.uptimeMillis()/260.0))
                        :1f;
                paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(cell*.095f);paint.setColor(0xFFFFE7A3);
                canvas.drawCircle(x,y,radius*1.42f*pulse,paint);paint.setStyle(Paint.Style.FILL);
                if(animateLegalHints)postInvalidateDelayed(legalHintFrameMs);
            }
            paint.setColor(blend(color,Color.BLACK,.38f));
            canvas.drawCircle(x,y+radius*.12f,radius*.96f,paint);
            paint.setShader(new LinearGradient(x-radius,y-radius,x+radius,y+radius,
                    new int[]{blend(color,Color.WHITE,.56f),blend(color,Color.WHITE,.08f),blend(color,Color.BLACK,.34f)},null,Shader.TileMode.CLAMP));
            canvas.drawCircle(x,y,radius*.91f,paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(cell*.045f);paint.setColor(0xDFFFFFFF);
            canvas.drawCircle(x,y,radius*.91f,paint);
            paint.setStrokeWidth(cell*.025f);paint.setColor(blend(color,Color.BLACK,.42f));
            canvas.drawCircle(x,y,radius*.72f,paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(x-radius*.5f,y-radius*.72f,x+radius*.5f,y,
                    new int[]{0xDFFFFFFF,0x22FFFFFF,0x00FFFFFF},null,Shader.TileMode.CLAMP));
            canvas.drawOval(x-radius*.55f,y-radius*.7f,x+radius*.12f,y-radius*.12f,paint);
            paint.setShader(null);
            paint.setTypeface(Typeface.create("sans-serif-rounded",Typeface.BOLD));
            paint.setTextAlign(Paint.Align.CENTER);paint.setTextSize(radius*.93f);
            paint.setColor(Color.WHITE);paint.setShadowLayer(radius*.07f,0,radius*.05f,0x99000000);
            canvas.drawText(String.valueOf(pawnNumber),x,y+radius*.34f,paint);
            paint.clearShadowLayer();paint.setTypeface(Typeface.DEFAULT);paint.setTextAlign(Paint.Align.LEFT);
            if(finished){
                paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(cell*.075f);paint.setColor(0xFFFFE3A0);
                canvas.drawCircle(x,y,radius*1.06f,paint);paint.setStyle(Paint.Style.FILL);
                paint.setColor(0xFFFFE3A0);canvas.drawCircle(x,y,radius*.17f,paint);
            }
        }

        private boolean containsLegal(int pawn){
            if(legal==null)return false;
            for(int i=0;i<legal.length();i++)if(legal.optInt(i,-1)==pawn)return true;
            return false;
        }

        private boolean isSafe(int index){
            return index==0||index==8||index==13||index==21||index==26||index==34||index==39||index==47;
        }

        private void fillPath(Canvas canvas,Path path,int color){
            paint.setColor(color);paint.setStyle(Paint.Style.FILL);canvas.drawPath(path,paint);
        }

        private void drawStar(Canvas canvas,float x,float y,float r){
            Path path=new Path();
            for(int i=0;i<10;i++){
                double a=-Math.PI/2+i*Math.PI/5;
                float radius=i%2==0?r:r*.42f;
                float px=x+(float)Math.cos(a)*radius,py=y+(float)Math.sin(a)*radius;
                if(i==0)path.moveTo(px,py);else path.lineTo(px,py);
            }
            path.close();canvas.drawPath(path,paint);
        }

        private RectF cellRect(int row,int col,float inset){
            float x=boardLeft+col*cell+cell*inset;
            float y=boardTop+row*cell+cell*inset;
            return new RectF(x,y,x+cell*(1-2*inset),y+cell*(1-2*inset));
        }

        private PointF cellCenter(int row,int col){
            return new PointF(centerX(col),centerY(row));
        }

        private float centerX(int col){return boardLeft+(col+.5f)*cell;}
        private float centerY(int row){return boardTop+(row+.5f)*cell;}

        @Override public boolean onTouchEvent(MotionEvent event){
            if(event.getAction()!=MotionEvent.ACTION_UP||!myTurn||pendingDie==null||legal.length()==0)return true;
            float x=event.getX(),y=event.getY();
            double best=Double.MAX_VALUE;
            int selected=-1;
            if(self>=0&&self<Math.min(4,players.length())){
                for(int i=0;i<legal.length();i++){
                    int pawn=legal.optInt(i,-1);
                    if(pawn<0||pawn>3)continue;
                    JSONObject me=players.optJSONObject(self);
                    JSONArray pawns=me==null?null:me.optJSONArray("pawns");
                    if(pawns==null)continue;
                    PointF point=tokenPoint(self,pawn,pawns.optInt(pawn,-1));
                    double d=Math.hypot(x-point.x,y-point.y);
                    if(d<best&&d<cell*.58f){best=d;selected=pawn;}
                }
            }
            if(selected>=0 && pawnTapListener!=null)pawnTapListener.onPawnTap(selected);
            return true;
        }

        private int blend(int a,int b,float t){
            float q=Math.max(0f,Math.min(1f,t));
            int ar=Color.red(a),ag=Color.green(a),ab=Color.blue(a);
            int br=Color.red(b),bg=Color.green(b),bb=Color.blue(b);
            return Color.rgb(Math.round(ar+(br-ar)*q),Math.round(ag+(bg-ag)*q),Math.round(ab+(bb-ab)*q));
        }

        private int colorFor(String name){
            if("RED".equalsIgnoreCase(name))return COLORS[0];
            if("GREEN".equalsIgnoreCase(name))return COLORS[1];
            if("YELLOW".equalsIgnoreCase(name))return COLORS[2];
            return COLORS[3];
        }
    }
}
