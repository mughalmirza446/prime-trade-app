package com.primetrade.official;

import android.annotation.SuppressLint;
import android.app.Dialog;
import android.Manifest;
import android.os.Build;
import android.content.pm.PackageManager;
import android.content.BroadcastReceiver;
import android.content.IntentFilter;
import android.content.pm.PackageInfo;
import android.content.pm.Signature;
import android.os.Environment;
import java.io.File;
import java.security.MessageDigest;
import android.app.AlertDialog;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.GeolocationPermissions;
import android.webkit.JsResult;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.SslErrorHandler;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebStorage;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.TextClock;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.fragment.app.FragmentActivity;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkInfo;
import androidx.work.WorkManager;
import androidx.webkit.JavaScriptReplyProxy;
import androidx.webkit.WebMessageCompat;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.Executor;
import org.json.JSONArray;
import org.json.JSONObject;

public class MainActivity extends FragmentActivity {
    private interface ActionLocationCallback { void complete(JSONObject location,String error); }
    private static final String URL="https://prime-trade-v14.hatchable.site/";
    private static final String BRIDGE_URL="https://prime-trade-v14.hatchable.site/native-auth-bridge.html";
    private static final String HOST="prime-trade-v14.hatchable.site";
    private static final int NAVY=0xFF112B3D, GOLD=0xFFD6AA61, BG=0xFFF3F6FA, MUTED=0xFF6F7F90;
    private static final String PREFS="prime_trade_secure_settings";
    private static final String PREF_BIOMETRIC_LOCK="biometric_app_lock";
    private static final String PREF_NATIVE_SECTION="pt_native_section";
    private static final String STATE_NATIVE_SECTION="pt_native_section_state";
    private static final int DEVICE_CREDENTIAL_REQUEST=4301;
    private static final int FINANCIAL_DOCUMENT_REQUEST=4302;
    private static final int PROFILE_PHOTO_REQUEST=4303;
    private static final int LOCATION_PERMISSION_REQUEST=4306;
    private static final int ACTION_LOCATION_PERMISSION_REQUEST=4307;
    private static final int UPDATE_NOTIFICATION_PERMISSION_REQUEST=4308;
    
    private WebView web;
    private TextView offline, lockButton;
    private FrameLayout appFrame;
    private final Handler webRecoveryHandler=new Handler(Looper.getMainLooper());
    private Runnable webBridgeRecoveryRunnable;
    private int webBridgeRecoveryAttempts=0;
    private long webBridgeRecoveryWindowAt=0L;
    private long lastClientTelemetryAt=0L;
    private View lockOverlay;
    private final List<Item> nav=new ArrayList<>();
    private SharedPreferences securePrefs;
    private boolean lockEnabled=false, locked=false, lockPromptInFlight=false, credentialFallbackInFlight=false, uiReady=false;
    private Boolean pendingLockSetting=null;
    private GeolocationPermissions.Callback pendingLocationCallback;
    private String pendingLocationOrigin="";
    private boolean biometricLocationGatePending=false;
    private boolean biometricLocationGateInFlight=false;
    private boolean biometricGateWasLocked=false;
    private boolean locationVerifiedThisLaunch=false;
    private boolean nativeAttendanceSessionStarted=false;
    private final Handler locationGateHandler=new Handler(Looper.getMainLooper());
    private Runnable locationGateTimeout;
    private ActionLocationCallback pendingActionLocationPermissionCallback;
    private Runnable gameZoneHeartbeat;
    private String gameZoneSessionId;
    private String lastAuditedGameCode="";
    private boolean gameZoneSessionStarted=false;
    private OfflineStore offlineStore;
    private NativeWorkspaceView nativeWorkspace;
    private NativeSignInView nativeSignIn;
    private View bottomNavView;
    private boolean authBridgeReady=false;
    private final Handler presenceHandler=new Handler(Looper.getMainLooper());
    private Runnable presenceHeartbeat;
    private final Runnable authorizationProfileHeartbeat=new Runnable(){
        @Override public void run(){
            if(!nativeMode||locked||nativeWorkspace==null||!AuthVault.hasCredentials(MainActivity.this))return;
            nativeWorkspace.refreshAuthorizationProfile(true);
            presenceHandler.postDelayed(this,60_000L);
        }
    };
    private boolean nativeMode=false;
    private String nativeSection="dashboard";
    private boolean syncObserverReady=false;
    private NativeWorkspaceView.DocumentUploadCallback pendingFinancialDocumentCallback;
    private String pendingFinancialDocumentType="";
    private NativeWorkspaceView.ProfilePhotoCallback pendingProfilePhotoCallback;
    private long backgroundedAtElapsed=0L;
    private AppUpdateManager.UpdateInfo latestAppUpdate;
    private boolean appUpdateCheckRunning=false;
    private boolean appUpdateCheckForce=false;
    private boolean appUpdateForceCheckPending=false;
    private boolean pausedForInterstitial=false;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        // The Play Store debug flavor uses Google's test inventory. UI smoke tests explicitly
        // opt out so ad/consent overlays cannot obscure native viewport measurements.
        // The ads class ignores this flag unless this is a debuggable instrumentation build.
        PrimeTradeAds.setInstrumentationAdsDisabled(
                this, getIntent().getBooleanExtra("pt_test_skip_ads", false));
        getOnBackPressedDispatcher().addCallback(this,new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                if(locked){
                    Toast.makeText(MainActivity.this,"Verify to unlock PRIME TRADE.",Toast.LENGTH_SHORT).show();
                    return;
                }
                if(nativeMode){
                    if(nativeWorkspace!=null&&nativeWorkspace.hasProtectedOnlineMatch()){
                        Toast.makeText(MainActivity.this,
                                "A live PRIME TRADE match is in progress. Cancel or finish the match before leaving.",
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    if(nativeWorkspace!=null&&nativeWorkspace.isGamingOnly()){
                        if(nativeSection==null||!"game".equals(nativeSection)){nativeSection="game";nativeWorkspace.render(nativeSection);}
                        else finish();
                        return;
                    }
                    if(nativeSection!=null&&nativeSection.startsWith("game_")){
                        nativeSection="game";
                        nativeWorkspace.render(nativeSection);
                        return;
                    }
                    if(!"dashboard".equals(nativeSection)){
                        nativeSection="dashboard";
                        nativeWorkspace.render(nativeSection);
                        select(0);
                    }else{
                        finish();
                    }
                    return;
                }
                if(web!=null&&web.canGoBack())web.goBack();
                else finish();
            }
        });
        securePrefs=getSharedPreferences(PREFS,MODE_PRIVATE);
        String restoredNativeSection = state == null ? null : state.getString(STATE_NATIVE_SECTION, null);
        if (restoredNativeSection == null) restoredNativeSection = securePrefs.getString(PREF_NATIVE_SECTION, "dashboard");
        if (isRestorableNativeSection(restoredNativeSection)) nativeSection = restoredNativeSection;
        offlineStore=new OfflineStore(this);
        if(!offlineStore.verifyDatabaseIntegrity()){
            android.util.Log.e("PRIME TRADE","Local offline database quick_check reported an integrity problem; saved data was not automatically reset.");
        }
        lockEnabled=true;
        securePrefs.edit().putBoolean(PREF_BIOMETRIC_LOCK,true).apply();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        getWindow().setStatusBarColor(NAVY);
        getWindow().setNavigationBarColor(NAVY);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);

        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setFilterTouchesWhenObscured(true);
        // The visible Android UI is rendered by NativeWorkspaceView / NativeSignInView.
        // Keep a detached progress indicator only for the hidden 1x1 auth SDK bridge.
        ProgressBar progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setProgressTintList(ColorStateList.valueOf(GOLD));
        progress.setVisibility(View.GONE);

        appFrame=new FrameLayout(this);
        web=new WebView(this);
        setupWeb(progress);
        appFrame.addView(web,new FrameLayout.LayoutParams(dp(1),dp(1),Gravity.TOP|Gravity.END));

        offline=new TextView(this);
        offline.setText("No internet connection\n\nReconnect to open your PRIME TRADE workspace, then tap here to retry. Business records remain in your online workspace.");
        offline.setTextColor(NAVY);
        offline.setTextSize(14);
        offline.setGravity(Gravity.CENTER);
        offline.setPadding(dp(26),dp(26),dp(26),dp(26));
        offline.setBackgroundColor(BG);
        offline.setVisibility(View.GONE);
        offline.setOnClickListener(v->reload());
        appFrame.addView(offline,new FrameLayout.LayoutParams(-1,-1));

        nativeWorkspace=new NativeWorkspaceView(this,offlineStore,
                ()->syncNow(),()->retrySync(),()->showWebLogin(),()->signOutNative(),
                customerId->openNativeCustomerLedger(customerId),this::nativeApiRequest,
                this::pickFinancialDocument,this::pickProfilePhoto,this::toggleAppLock,
                ()->checkForAppUpdate(true),this::downloadAndInstallAppUpdate,this::onNativeSectionChanged);
        nativeWorkspace.setVisibility(View.GONE);
        appFrame.addView(nativeWorkspace,new FrameLayout.LayoutParams(-1,-1));

        nativeSignIn=new NativeSignInView(this,new NativeSignInView.Listener(){
            @Override public void startLogin(String email){startNativeLogin(email);}
            @Override public void verifyCode(String email,String code){verifyNativeLogin(email,code);}
            @Override public void submitApplication(String name,String phone){submitNativeApplication(name,phone);}
            @Override public void changeEmail(){if(internet()&&!authBridgeReady){web.setVisibility(View.VISIBLE);web.loadUrl(BRIDGE_URL);}}
            @Override public void openGameZone(JSONObject data){openPendingGameZone(data);}
        });
        appFrame.addView(nativeSignIn,new FrameLayout.LayoutParams(-1,-1));

        lockOverlay=buildLockOverlay();
        lockOverlay.setVisibility(View.GONE);
        appFrame.addView(lockOverlay,new FrameLayout.LayoutParams(-1,-1));

        // Do not wrap the native app in a second legacy header/footer.
        // NativeWorkspaceView owns the one true app bar and bottom navigation.
        root.addView(appFrame,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);
        uiReady=true;
        PrimeTradeUpdateNotifications.ensureChannel(this);
        schedulePeriodicAppUpdateChecks();

        securePrefs.edit().putBoolean("pt_location_verified_this_launch",false).apply();
        if(AuthVault.hasCredentials(this)){
            showNativeWorkspace();
        }else{
            showWebLogin();
        }

        // Instrumentation may opt out of the first-run system credential prompt so
        // UI tests can exercise the native screens unattended. This flag is honoured
        // only by debuggable builds; release builds always retain the startup lock.
        boolean instrumentationSkipLock =
                (getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
                && getIntent().getBooleanExtra("pt_test_skip_startup_lock", false);
        if(lockEnabled && !instrumentationSkipLock){
            locked=true;
            if(gameZoneSessionStarted)pauseGameZoneSession();
            lockOverlay.setVisibility(View.VISIBLE);
            lockOverlay.postDelayed(()->requestAuthentication(null),350);
        } else if(instrumentationSkipLock) {
            locked=false;
            lockOverlay.setVisibility(View.GONE);
        }
        updateLockButton();
    }

    private View header(){
        LinearLayout row=new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14),dp(7),dp(13),dp(7));
        row.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,new int[]{0xFF0B1F34,0xFF245762}));

        ImageView logo=new ImageView(this);
        logo.setImageResource(R.drawable.prime_trade_original_logo);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setContentDescription("Original PRIME TRADE logo");
        row.addView(logo,new LinearLayout.LayoutParams(dp(47),dp(47)));

        LinearLayout words=new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        words.setGravity(Gravity.CENTER_VERTICAL);
        words.setPadding(dp(9),0,0,0);
        TextView name=new TextView(this);
        name.setText("PRIME TRADE");
        name.setTextColor(Color.WHITE);
        name.setTextSize(15);
        name.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        words.addView(name);
        TextView sub=new TextView(this);
        sub.setText("BUSINESS SUITE · SECURE WORKSPACE");
        sub.setTextColor(0xFFC2CFDA);
        sub.setTextSize(7);
        sub.setLetterSpacing(.085f);
        words.addView(sub);

        TextClock pktClock=new TextClock(this);
        pktClock.setFormat12Hour("hh:mm:ss a");
        pktClock.setFormat24Hour("HH:mm:ss");
        pktClock.setTimeZone("Asia/Karachi");
        pktClock.setTextColor(0xFFF0D49B);
        pktClock.setTextSize(10);
        pktClock.setTypeface(Typeface.create("sans-serif-medium",Typeface.BOLD));
        LinearLayout.LayoutParams clockLp=new LinearLayout.LayoutParams(-1,dp(16));
        clockLp.topMargin=dp(1);
        words.addView(pktClock,clockLp);

        row.addView(words,new LinearLayout.LayoutParams(0,-1,1));

        lockButton=new TextView(this);
        lockButton.setGravity(Gravity.CENTER);
        lockButton.setTextColor(0xFFFFE7B6);
        lockButton.setTextSize(10);
        lockButton.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        lockButton.setPadding(dp(8),0,dp(8),0);
        lockButton.setBackground(round(0x263F5C70,12));
        lockButton.setOnClickListener(v->toggleAppLock());
        row.addView(lockButton,new LinearLayout.LayoutParams(dp(73),dp(38)));

        TextView refresh=new TextView(this);
        refresh.setText("↻");
        refresh.setTextColor(NAVY);
        refresh.setTextSize(22);
        refresh.setGravity(Gravity.CENTER);
        refresh.setBackground(round(GOLD,13));
        refresh.setOnClickListener(v->reload());
        LinearLayout.LayoutParams refreshLp=new LinearLayout.LayoutParams(dp(40),dp(40));
        refreshLp.leftMargin=dp(7);
        row.addView(refresh,refreshLp);
        return row;
    }

    private View bottomNav(){
        LinearLayout bar=new LinearLayout(this);
        bar.setGravity(Gravity.CENTER);
        bar.setPadding(dp(7),dp(5),dp(7),dp(5));
        android.graphics.drawable.GradientDrawable navBg=round(0xFFFCFDFE,20);
        navBg.setStroke(dp(1),0xFFDCE5EB);
        bar.setBackground(navBg);
        bar.setElevation(dp(10));
        addNav(bar,"⌂","Home",0);
        addNav(bar,"▤","Sales",1);
        addNav(bar,"▦","Stock",2);
        addNav(bar,"•••","More",3);
        select(0);
        return bar;
    }

    private void addNav(LinearLayout bar,String glyph,String text,int index){
        LinearLayout cell=new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        cell.setPadding(dp(3),dp(3),dp(3),dp(3));
        TextView icon=new TextView(this);
        icon.setText(glyph);
        icon.setTextSize(index==3?16:21);
        icon.setGravity(Gravity.CENTER);
        icon.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        TextView label=new TextView(this);
        label.setText(text);
        label.setTextSize(10);
        label.setGravity(Gravity.CENTER);
        label.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        cell.addView(icon,new LinearLayout.LayoutParams(-1,dp(27)));
        cell.addView(label,new LinearLayout.LayoutParams(-1,dp(17)));
        cell.setOnClickListener(v->{
            if(nativeMode){
                if(index==3){nativeSection="settings";nativeWorkspace.render(nativeSection);select(3);}
                else if(index==0){nativeSection="dashboard";nativeWorkspace.render(nativeSection);select(0);}
                else if(index==1){nativeSection="invoices";nativeWorkspace.render(nativeSection);select(1);}
                else {nativeSection="warehouse";nativeWorkspace.render(nativeSection);select(2);}
            }else{
                if(index==3){more();select(3);}
                else if(index==0)go("dashboard");
                else if(index==1)go("invoices");
                else goStock();
            }
        });
        bar.addView(cell,new LinearLayout.LayoutParams(0,-1,1));
        nav.add(new Item(cell,icon,label));
    }

    private void select(int index){
        for(int i=0;i<nav.size();i++){
            Item x=nav.get(i);
            boolean active=i==index;
            x.icon.setTextColor(active?GOLD:MUTED);
            x.label.setTextColor(active?NAVY:MUTED);
            x.cell.setBackground(round(active?0x2BD9B36D:Color.TRANSPARENT,14));
        }
    }

    private String gameCodeForSection(String value){
        if(value==null)return "";
        switch(value){
            case "game_snake":return "prime_snake";
            case "game_block":return "block_puzzle";
            case "game_sort":return "sort_puzzle";
            case "game_word":return "word_connect";
            case "game_chess":return "chess_pro";
            case "game_tictactoe":return "tictactoe";
            case "game_mines":return "minesweeper";
            case "game_lights":return "lights_out";
            case "game_reflex":return "tap_rush_reflex";
            case "game_snooker":return "snooker";
            case "game_racing":return "racing";
            case "game_merge":return "merge_2048";
            case "game_memory":return "memory_match";
            case "game_sudoku":return "sudoku";
            case "game_tetris":return "tetris_pro";
            case "game_connect":return "connect_four";
            case "game_checkers":return "checkers_pro";
            default:return "";
        }
    }

    private String gameTitleForCode(String code){
        switch(code){
            case "prime_snake":return "PRIME SNAKE";
            case "block_puzzle":return "BLOCK PUZZLE";
            case "sort_puzzle":return "SORT PUZZLE";
            case "word_connect":return "WORD CONNECT";
            case "chess_pro":return "CHESS PRO";
            case "tictactoe":return "TIC-TAC-TOE ARENA";
            case "minesweeper":return "MINESWEEPER PRO";
            case "lights_out":return "LIGHTS OUT";
            case "tap_rush_reflex":return "TAP RUSH REFLEX";
            case "merge_2048":return "2048 MERGE";
            case "memory_match":return "MEMORY MATCH";
            case "sudoku":return "SUDOKU PRO";
            case "tetris_pro":return "TETRIS PRO";
            case "connect_four":return "CONNECT FOUR";
            case "checkers_pro":return "CHECKERS PRO";
            case "snooker":return "SNOOKER PRO";
            case "racing":return "CAR RACING PRO";
            default:return "Game Zone";
        }
    }

    private void postGameZoneActivity(String action,String gameCode,String gameTitle,String label,Runnable after){
        if("game_close".equals(action)&&gameCode!=null&&!gameCode.isEmpty()){
            PrimeGameMemoryStore.capture(this,gameCode);
            PrimeGameMemorySync.enqueue(this);
        }
        if(!AuthVault.hasCredentials(this)||!internet()){
            if(after!=null)after.run();
            return;
        }
        JSONObject body=new JSONObject();
        try{
            body.put("action",action);
            body.put("session_id",gameZoneAuditSessionId());
            body.put("event_id",UUID.randomUUID().toString());
            body.put("device_label",Build.MANUFACTURER+" "+Build.MODEL);
            body.put("app_platform","Android APK");
            if(gameCode!=null&&!gameCode.isEmpty())body.put("game_code",gameCode);
            if(gameTitle!=null&&!gameTitle.isEmpty())body.put("game_title",gameTitle);
            if(label!=null&&!label.isEmpty())body.put("label",label);
        }catch(Exception ignored){}
        nativeApiRequest("/api/game-zone-activity","POST",body,(data,error)->{
            if(error!=null){
                android.util.Log.w("PRIME TRADE","Game Zone activity timestamp could not be synced: "+error);
                String lower=error.toLowerCase(java.util.Locale.ROOT);
                if(lower.contains("game zone access blocked")||lower.contains("paused game zone")||lower.contains("owner has paused")){
                    gameZoneSessionStarted=false;gameZoneSessionId=null;lastAuditedGameCode="";
                    stopGameZoneHeartbeat();
                    runOnUiThread(()->{if(nativeWorkspace!=null)nativeWorkspace.showGameZoneBlocked(error);});
                }
            }
            if(after!=null)after.run();
        });
    }

    void recordNativeGameResult(String gameCode,String gameTitle,int score,int levelReached,int unlockedTo,boolean won){
        PrimeGameMemoryStore.capture(this,gameCode);
        PrimeGameMemorySync.enqueue(this);
        if(!gameZoneSessionStarted||!AuthVault.hasCredentials(this)||!internet())return;
        JSONObject body=new JSONObject();
        try{
            body.put("action","game_event");
            body.put("session_id",gameZoneAuditSessionId());
            body.put("event_id",UUID.randomUUID().toString());
            body.put("device_label",Build.MANUFACTURER+" "+Build.MODEL);
            body.put("app_platform","Android APK");
            body.put("game_code",gameCode);
            body.put("game_title",gameTitle);
            body.put("completed",true);
            body.put("won",won);
            body.put("score",Math.max(0,score));
            body.put("level_reached",Math.max(1,levelReached));
            body.put("level_unlocked_to",Math.max(1,unlockedTo));
            body.put("label",gameTitle+" · stage "+levelReached+" · score "+score);
        }catch(Exception ignored){return;}
        nativeApiRequest("/api/game-zone-activity","POST",body,(data,error)->{
            if(error!=null)android.util.Log.w("PRIME TRADE","Sports game result sync deferred: "+error);
            else android.util.Log.i("PRIME TRADE","Verified "+gameTitle+" result saved to Game Zone progress.");
        });
    }

    private void startGameZoneSession(){
        startGameZoneSession(null);
    }

    private void startGameZoneSession(Runnable after){
        if(!AuthVault.hasCredentials(this)||!nativeMode||!internet()||locked)return;
        boolean starting=!gameZoneSessionStarted;
        if(starting){
            PrimeGameMemorySync.schedulePeriodic(this);
            PrimeGameMemorySync.enqueue(this);
        }
        gameZoneSessionStarted=true;
        postGameZoneActivity(starting?"start":"heartbeat",null,null,
                starting?"Game Zone app opened / signed in":"Game Zone foreground heartbeat",()->{
            if(!gameZoneSessionStarted)return;
            scheduleGameZoneHeartbeat();
            if(after!=null)after.run();
        });
    }

    private void scheduleGameZoneHeartbeat(){
        if(gameZoneHeartbeat!=null)presenceHandler.removeCallbacks(gameZoneHeartbeat);
        gameZoneHeartbeat=new Runnable(){
            @Override public void run(){
                if(!nativeMode||locked||!gameZoneSessionStarted||!AuthVault.hasCredentials(MainActivity.this)){
                    stopGameZoneHeartbeat();
                    return;
                }
                if(!lastAuditedGameCode.isEmpty()){
                    PrimeGameMemoryStore.capture(MainActivity.this,lastAuditedGameCode);
                    PrimeGameMemorySync.enqueueIfIdle(MainActivity.this);
                }
                postGameZoneActivity("heartbeat",null,null,"Game Zone foreground heartbeat",()->{
                    if(gameZoneSessionStarted&&!locked&&nativeMode)
                        presenceHandler.postDelayed(this,45000L);
                });
            }
        };
        presenceHandler.postDelayed(gameZoneHeartbeat,45000L);
    }

    private void stopGameZoneHeartbeat(){
        if(gameZoneHeartbeat!=null)presenceHandler.removeCallbacks(gameZoneHeartbeat);
        gameZoneHeartbeat=null;
    }

    private void trackGameZoneSection(String section){
        if(!AuthVault.hasCredentials(this)||!nativeMode)return;
        boolean gameArea="game".equals(section)||(section!=null&&section.startsWith("game_"));
        if(!gameArea){
            if(gameZoneSessionStarted){
                // The API's pause action closes the active game and the app session
                // together. This stops Game Zone timing when an employee returns to business modules.
                pauseGameZoneSession();
            }else if(!lastAuditedGameCode.isEmpty()){
                String oldCode=lastAuditedGameCode;
                lastAuditedGameCode="";
                postGameZoneActivity("game_close",oldCode,gameTitleForCode(oldCode),
                        "Closed "+gameTitleForCode(oldCode),null);
            }
            return;
        }

        String next=gameCodeForSection(section);
        if(next.equals(lastAuditedGameCode)){
            // A paused/offline/interstitial session may resume on the same game screen.
            if(!gameZoneSessionStarted){
                startGameZoneSession(()->{
                    if(!next.isEmpty()&&next.equals(lastAuditedGameCode))
                        postGameZoneActivity("game_open",next,gameTitleForCode(next),
                                "Opened "+gameTitleForCode(next),null);
                });
            }else if(gameZoneHeartbeat==null&&!locked){
                startGameZoneSession();
            }
            return;
        }

        String previous=lastAuditedGameCode;
        lastAuditedGameCode=next;
        if(!gameZoneSessionStarted){
            startGameZoneSession(()->{
                if(!next.isEmpty()&&next.equals(lastAuditedGameCode))
                    postGameZoneActivity("game_open",next,gameTitleForCode(next),
                            "Opened "+gameTitleForCode(next),null);
            });
            return;
        }
        if(!previous.isEmpty()){
            postGameZoneActivity("game_close",previous,gameTitleForCode(previous),
                    "Closed "+gameTitleForCode(previous),()->{
                if(gameZoneSessionStarted&&!next.isEmpty()&&next.equals(lastAuditedGameCode))
                    postGameZoneActivity("game_open",next,gameTitleForCode(next),
                            "Opened "+gameTitleForCode(next),null);
            });
        }else if(!next.isEmpty()){
            postGameZoneActivity("game_open",next,gameTitleForCode(next),
                    "Opened "+gameTitleForCode(next),null);
        }
    }

    private void pauseGameZoneSession(){
        stopGameZoneHeartbeat();
        if(gameZoneSessionStarted&&AuthVault.hasCredentials(this)){
            // Server-side pause closes any active game, records its final bounded
            // foreground time, and then closes the app session in one request.
            postGameZoneActivity("pause",null,null,"Game Zone paused / left foreground",()->{
                gameZoneSessionStarted=false;
                gameZoneSessionId=null;
                lastAuditedGameCode="";
            });
        }else{
            gameZoneSessionStarted=false;
            gameZoneSessionId=null;
            lastAuditedGameCode="";
        }
    }

    private void closeGameZoneSession(Runnable after){
        stopGameZoneHeartbeat();
        if(gameZoneSessionStarted&&AuthVault.hasCredentials(this)){
            gameZoneSessionStarted=false;
            postGameZoneActivity("logout",null,null,"Signed out / closed Game Zone app",()->{
                gameZoneSessionId=null;
                lastAuditedGameCode="";
                if(after!=null)after.run();
            });
        }else{
            gameZoneSessionStarted=false;
            gameZoneSessionId=null;
            lastAuditedGameCode="";
            if(after!=null)after.run();
        }
    }

    private static boolean isRestorableNativeSection(String value) {
        if (value == null) return false;
        if ("dashboard".equals(value) || "invoices".equals(value) || "products".equals(value)
                || "warehouse".equals(value) || "settings".equals(value) || "notifications".equals(value)
                || "game".equals(value)) return true;
        return value.matches("game_(notifications|online|store|tournaments|analytics|training|files|settings|snake|block|sort|word|chess|reflex|merge|memory|sudoku|tetris|connect|checkers|tictactoe|mines|lights)");
    }

    private void onNativeSectionChanged(String nextSection){
        nativeSection=nextSection==null||nextSection.trim().isEmpty()?"dashboard":nextSection;
        if (securePrefs != null && isRestorableNativeSection(nativeSection))
            securePrefs.edit().putString(PREF_NATIVE_SECTION, nativeSection).apply();
        trackGameZoneSection(nativeSection);
        boolean gameActive = ("game".equals(nativeSection) || nativeSection.startsWith("game_")) && !locked;
        PrimeTradeAds.setGameSectionActive(gameActive);
        if (gameActive) PrimeTradeAds.refreshConsentAndPrepare(this);
        int index;
        if("dashboard".equals(nativeSection))index=0;
        else if("invoices".equals(nativeSection))index=1;
        else if("products".equals(nativeSection)||"warehouse".equals(nativeSection)||"suppliers".equals(nativeSection))index=2;
        else index=3;
        select(index);
    }

    private void installSecureWebBridge(){
        // WebMessageListener restricts the native bridge to the exact Official origin.
        // Only the main frame is allowed to send session/bootstrap messages.
        if(!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)){
            android.util.Log.e("PRIME TRADE","This Android System WebView is too old for the origin-restricted native bridge.");
            Toast.makeText(this,"Please update Android System WebView or Chrome to use secure offline mode. Online browser access remains available.",Toast.LENGTH_LONG).show();
            return;
        }
        final java.util.Set<String> trustedOrigins=Collections.singleton("https://"+HOST);
        final Bridge bridge=new Bridge();
        WebViewCompat.addWebMessageListener(web,"PTNativePort",trustedOrigins,
                new WebViewCompat.WebMessageListener(){
                    @Override public void onPostMessage(WebView view, WebMessageCompat message,
                            Uri sourceOrigin, boolean isMainFrame, JavaScriptReplyProxy replyProxy){
                        if(!isMainFrame||!isTrustedBridgePage(view.getUrl())
                                || sourceOrigin==null
                                || !"https".equalsIgnoreCase(sourceOrigin.getScheme())
                                || !HOST.equalsIgnoreCase(sourceOrigin.getHost())
                                || (sourceOrigin.getPort()!=-1&&sourceOrigin.getPort()!=443)
                                || message==null||message.getData()==null
                                || message.getData().length()>8_000_000){
                            android.util.Log.w("PRIME TRADE","Rejected an untrusted or oversized WebView bridge message.");
                            return;
                        }
                        bridge.handleMessage(message.getData());
                    }
                });
    }

    private boolean isTrustedBridgePage(String raw){
        try{
            Uri uri=Uri.parse(raw);
            return "https".equalsIgnoreCase(uri.getScheme())
                    && HOST.equalsIgnoreCase(uri.getHost())
                    && (uri.getPort()==-1||uri.getPort()==443)
                    && uri.getUserInfo()==null
                    && uri.getQuery()==null
                    && uri.getFragment()==null
                    && "/native-auth-bridge.html".equals(uri.getPath());
        }catch(Exception ignored){
            return false;
        }
    }

    private boolean isTrustedBridgeOrigin(String raw){
        try{
            Uri uri=Uri.parse(raw);
            return "https".equalsIgnoreCase(uri.getScheme())
                    && HOST.equalsIgnoreCase(uri.getHost())
                    && (uri.getPort()==-1||uri.getPort()==443)
                    && uri.getUserInfo()==null;
        }catch(Exception ignored){return false;}
    }

    private boolean hasLocationPermission(){
        return BuildConfig.PT_PLAY_STORE_DISTRIBUTION
                && checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED;
    }

    private void finishPendingLocationPermission(boolean granted){
        GeolocationPermissions.Callback callback=pendingLocationCallback;
        String origin=pendingLocationOrigin;
        pendingLocationCallback=null;
        pendingLocationOrigin="";
        if(callback!=null)callback.invoke(origin,granted,false);
        // Location is optional. A denial must never block sign-in, unlock or ordinary records.
    }

    @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] grantResults){
        super.onRequestPermissionsResult(requestCode,permissions,grantResults);
        if(requestCode==PrimeNativeChatVoice.REQUEST_PERMISSION){
            PrimeNativeChatVoice.handlePermissionResult(grantResults);
        }else if(requestCode==LOCATION_PERMISSION_REQUEST){
            finishPendingLocationPermission(hasLocationPermission());
        }else if(requestCode==ACTION_LOCATION_PERMISSION_REQUEST){
            ActionLocationCallback callback=pendingActionLocationPermissionCallback;
            pendingActionLocationPermissionCallback=null;
            if(callback==null)return;
            if(hasLocationPermission())captureOneShotActionLocation(callback);
            else callback.complete(null,null); // Continue saving the business record without a GPS stamp.
        }else if(requestCode==UPDATE_NOTIFICATION_PERMISSION_REQUEST){
            if(grantResults.length>0&&grantResults[0]==PackageManager.PERMISSION_GRANTED){
                PrimeTradeUpdateNotifications.ensureChannel(this);
                checkForAppUpdate(true);
            }else{
                new AlertDialog.Builder(this)
                        .setTitle("Update alerts are turned off")
                        .setMessage("To receive a notification when a new PRIME TRADE APK is released, allow notifications for this app. You can enable them now in Android settings or continue and change this later.")
                        .setPositiveButton("Open notification settings",(dialog,which)->openAppNotificationSettings())
                        .setNegativeButton("Later",null)
                        .show();
            }
        }
    }

    private void openAppNotificationSettings(){
        try{
            Intent intent;
            if(Build.VERSION.SDK_INT>=26){
                intent=new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
                intent.putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName());
            }else{
                intent=new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:"+getPackageName()));
            }
            startActivity(intent);
        }catch(Exception error){
            Toast.makeText(this,"Open Android Settings > Apps > PRIME TRADE > Notifications to enable update alerts.",Toast.LENGTH_LONG).show();
        }
    }

    private void reportClientHealthEvent(String eventType,String errorCode,int httpStatus){
        if(!AuthVault.hasCredentials(this)||!internet()||nativeWorkspace==null)return;
        long now=SystemClock.elapsedRealtime();
        if(now-lastClientTelemetryAt<12_000L)return;
        lastClientTelemetryAt=now;
        String safeCode=(errorCode==null?"CLIENT_EVENT":errorCode.replaceAll("[^A-Za-z0-9_.:-]","_"));
        if(safeCode.length()>60)safeCode=safeCode.substring(0,60);
        final String telemetryCode=safeCode;
        JSONObject body=new JSONObject();
        try{
            body.put("event_id",UUID.randomUUID().toString());
            body.put("event_type",eventType);
            body.put("error_code",telemetryCode);
            body.put("http_status",httpStatus>=100&&httpStatus<=599?httpStatus:JSONObject.NULL);
            body.put("platform","Android APK");
            body.put("app_version",BuildConfig.VERSION_NAME);
        }catch(Exception ignored){return;}
        nativeApiRequest("/api/staff/client-health","POST",body,(data,error)->{
            if(error==null&&data!=null&&data.optBoolean("ok",false)&&telemetryCode.startsWith("PREVIOUS_PROCESS_CRASH_")){
                getSharedPreferences(PREFS,MODE_PRIVATE).edit()
                        .remove("pt_pending_crash_type")
                        .remove("pt_pending_crash_at")
                        .apply();
            }
        });
    }

    private void flushPendingCrashSignal(){
        if(!AuthVault.hasCredentials(this)||!internet())return;
        String crash=getSharedPreferences(PREFS,MODE_PRIVATE).getString("pt_pending_crash_type","");
        if(crash==null||crash.trim().isEmpty())return;
        reportClientHealthEvent("client_runtime_error","PREVIOUS_PROCESS_CRASH_"+crash,0);
    }

    private void scheduleWebBridgeRecovery(String recoveryCode){
        if(!internet()||web==null)return;
        // In the native workspace the WebView is a hidden authentication / biometric
        // bridge. It must remain recoverable after sign-in as well as before sign-in.
        if(nativeMode&&(!AuthVault.hasCredentials(this)||nativeWorkspace==null))return;
        long now=SystemClock.elapsedRealtime();
        if(now-webBridgeRecoveryWindowAt>60_000L){
            webBridgeRecoveryWindowAt=now;
            webBridgeRecoveryAttempts=0;
        }
        if(webBridgeRecoveryAttempts>=2){
            reportClientHealthEvent("client_recovery_failed","WEB_BRIDGE_RETRY_LIMIT",0);
            if(nativeSignIn!=null&&!nativeMode){
                nativeSignIn.setAuthError("The secure sign-in service could not recover automatically. Tap refresh to retry; saved business data remains untouched.");
            }else if(nativeMode){
                Toast.makeText(this,"The secure PRIME TRADE bridge is still reconnecting. Restore internet access and tap refresh; saved business records remain untouched.",Toast.LENGTH_LONG).show();
            }
            return;
        }
        final int attempt=++webBridgeRecoveryAttempts;
        reportClientHealthEvent("client_recovery_attempted",recoveryCode,0);
        if(webBridgeRecoveryRunnable!=null)webRecoveryHandler.removeCallbacks(webBridgeRecoveryRunnable);
        webBridgeRecoveryRunnable=()->{
            if(web==null||!internet()||authBridgeReady)return;
            if(nativeMode&&(!AuthVault.hasCredentials(this)||nativeWorkspace==null))return;
            web.setVisibility(View.VISIBLE);
            web.loadUrl(BRIDGE_URL);
        };
        webRecoveryHandler.postDelayed(webBridgeRecoveryRunnable,attempt==1?700L:1700L);
    }

    @SuppressLint("NewApi")
    private void rebuildWebBridgeAfterRendererExit(WebView failedView){
        if(failedView!=web||appFrame==null)return;
        authBridgeReady=false;
        try{
            appFrame.removeView(failedView);
            failedView.stopLoading();
            failedView.destroy();
        }catch(Exception ignored){}
        web=new WebView(this);
        ProgressBar progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        setupWeb(progress);
        web.setVisibility(View.VISIBLE);
        appFrame.addView(web,new FrameLayout.LayoutParams(dp(1),dp(1),Gravity.TOP|Gravity.END));
        scheduleWebBridgeRecovery("WEBVIEW_RENDERER_EXIT");
    }

    @SuppressLint("NewApi")
    private void setupWeb(ProgressBar progress){
        WebSettings s=web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setGeolocationEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(false); // DOM storage remains enabled for the authenticated bridge.
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setSupportMultipleWindows(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        if (android.os.Build.VERSION.SDK_INT >= 26) s.setSafeBrowsingEnabled(true);
        s.setUserAgentString(s.getUserAgentString()+" PRIME-TRADE-Android/"+BuildConfig.VERSION_NAME);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
        installSecureWebBridge();
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest req){
                Uri u=req.getUrl();
                if(isTrustedBridgePage(u.toString()))return false;
                if(!"https".equalsIgnoreCase(u.getScheme()))return true;
                Toast.makeText(MainActivity.this,"External pages are not part of the PRIME TRADE native app.",Toast.LENGTH_SHORT).show();
                return true;
            }
            @Override public void onReceivedSslError(WebView v,SslErrorHandler handler,SslError error){
                handler.cancel();
            }
            @Override public void onPageStarted(WebView v,String u,android.graphics.Bitmap icon){
                if(offline!=null)offline.setVisibility(View.GONE);
                progress.setVisibility(View.VISIBLE);
            }
            @Override public void onPageFinished(WebView v,String u){
                progress.setVisibility(View.GONE);
                if(offline!=null)offline.setVisibility(View.GONE);
                authBridgeReady=isTrustedBridgePage(u);
                if(!authBridgeReady){
                    android.util.Log.w("PRIME TRADE","Authentication bridge finished outside the exact trusted URL.");
                    if(nativeSignIn!=null)nativeSignIn.setAuthError("Secure sign-in did not load from the approved PRIME TRADE address.");
                    return;
                }
                webBridgeRecoveryAttempts=0;
                if(webBridgeRecoveryRunnable!=null)webRecoveryHandler.removeCallbacks(webBridgeRecoveryRunnable);
                CookieManager.getInstance().flush();
                if(nativeSignIn!=null)nativeSignIn.onBridgeReady();
                startPendingBiometricLocationGateIfReady();
            }
            @Override public void onReceivedError(WebView v,WebResourceRequest req,WebResourceError err){
                if(req.isForMainFrame()){
                    if(offline!=null&&!nativeMode)offline.setVisibility(View.VISIBLE);
                    scheduleWebBridgeRecovery("WEBVIEW_MAIN_FRAME_"+(err==null?"ERROR":err.getErrorCode()));
                }
            }
            @Override public void onReceivedHttpError(WebView v,WebResourceRequest req,android.webkit.WebResourceResponse response){
                if(req.isForMainFrame()&&response!=null&&(response.getStatusCode()==429||response.getStatusCode()>=500)){
                    scheduleWebBridgeRecovery("WEBVIEW_HTTP_"+response.getStatusCode());
                }
            }
            @Override public boolean onRenderProcessGone(WebView v,android.webkit.RenderProcessGoneDetail detail){
                android.util.Log.e("PRIME TRADE","Hidden secure WebView renderer exited; rebuilding only the trusted bridge. didCrash="+(detail!=null&&detail.didCrash()));
                reportClientHealthEvent("client_runtime_error","WEBVIEW_RENDERER_EXIT",0);
                rebuildWebBridgeAfterRendererExit(v);
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient(){
            @Override public boolean onJsConfirm(WebView view,String url,String message,JsResult result){
                if(!isTrustedBridgePage(url)){
                    result.cancel();
                    return true;
                }
                new AlertDialog.Builder(MainActivity.this)
                    .setTitle("PRIME TRADE · Location verification")
                    .setMessage(message)
                    .setPositiveButton("Continue",(dialog,which)->result.confirm())
                    .setNegativeButton("Not now",(dialog,which)->result.cancel())
                    .setOnCancelListener(dialog->result.cancel())
                    .show();
                return true;
            }
            @Override public void onGeolocationPermissionsShowPrompt(String origin,GeolocationPermissions.Callback callback){
                if(!isTrustedBridgeOrigin(origin)){
                    callback.invoke(origin,false,false);
                    return;
                }
                // The public GitHub sideload release intentionally has no location permission.
                // The Play Store flavor may request approximate foreground location when needed.
                if(!BuildConfig.PT_PLAY_STORE_DISTRIBUTION){
                    callback.invoke(origin,false,false);
                    return;
                }
                if(hasLocationPermission()){
                    callback.invoke(origin,true,false);
                    return;
                }
                if(pendingLocationCallback!=null)pendingLocationCallback.invoke(pendingLocationOrigin,false,false);
                pendingLocationCallback=callback;
                pendingLocationOrigin=origin;
                new AlertDialog.Builder(MainActivity.this)
                    .setTitle("Optional approximate location")
                    .setMessage("Allow approximate location only for this sign-in or device-unlock security record. PRIME TRADE does not use precise or background GPS. Choose Not now to continue without adding a location stamp.")
                    .setPositiveButton("Allow approximate location",(dialog,which)->requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION},LOCATION_PERMISSION_REQUEST))
                    .setNegativeButton("Not now",(dialog,which)->finishPendingLocationPermission(false))
                    .setOnCancelListener(dialog->finishPendingLocationPermission(false))
                    .show();
            }
            @Override public void onProgressChanged(WebView v,int p){
                progress.setProgress(p);
                progress.setVisibility(p>=100?View.GONE:View.VISIBLE);
            }
        });
    }

    private void go(String section){
        if(nativeMode){
            nativeSection=section;
            nativeWorkspace.render(section);
            select("dashboard".equals(section)?0:"invoices".equals(section)?1:"products".equals(section)||"warehouse".equals(section)?2:3);
            return;
        }
        String js="(function(){var x=Array.from(document.querySelectorAll('#mainNav .nav-item[data-section]')).find(function(n){return n.getAttribute('data-section')==="+quote(section)+";});if(!x||x.hidden){if(window.PTNativeNav)window.PTNativeNav.onNavigationBlocked("+quote(section)+");return;}x.click();})();";
        web.evaluateJavascript(js,null);
    }

    private void goStock(){
        if(nativeMode){nativeSection="warehouse";nativeWorkspace.render(nativeSection);select(2);return;}
        String js="(function(){var p=document.querySelector('#mainNav .nav-item[data-section=\\\"products\\\"]'),w=document.querySelector('#mainNav .nav-item[data-section=\\\"warehouse\\\"]');if(p&&!p.hidden){p.click();return;}if(w&&!w.hidden){w.click();return;}if(window.PTNativeNav)window.PTNativeNav.onNavigationBlocked('stock');})();";
        web.evaluateJavascript(js,null);
    }

    private void more(){
        if(nativeMode){nativeSection="settings";nativeWorkspace.render(nativeSection);select(3);return;}
        Dialog d=new Dialog(this);
        LinearLayout shell=new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setPadding(dp(16),dp(16),dp(16),dp(12));
        shell.setBackground(round(Color.WHITE,22));

        TextView title=new TextView(this);
        title.setText("Your PRIME TRADE workspace");
        title.setTextColor(NAVY);
        title.setTextSize(17);
        title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        shell.addView(title);

        TextView subtitle=new TextView(this);
        subtitle.setText("Choose a section. Access follows your account permissions.");
        subtitle.setTextColor(MUTED);
        subtitle.setTextSize(10);
        subtitle.setPadding(0,dp(4),0,dp(12));
        shell.addView(subtitle);

        ScrollView scroll=new ScrollView(this);
        GridLayout grid=new GridLayout(this);
        grid.setColumnCount(2);
        String[][] options={
            {"♙","Customers","Contacts and balances","customers"},
            {"▦","Menu Editor","Catalogue, items and stock links","products"},
            {"⇅","Warehouse","Stock IN / OUT","warehouse"},
            {"↗","Payments","Collections and history","payments"},
            {"−","Expenses","Business spending","expenses"},
            {"▤","Reports","Sales and performance","reports"},
            {"⚙","My Profile","Account settings","settings"}
        };
        for(int i=0;i<options.length;i++){
            GridLayout.LayoutParams lp=new GridLayout.LayoutParams(
                GridLayout.spec(i/2),
                GridLayout.spec(i%2,1f)
            );
            lp.width=0;
            lp.height=dp(82);
            lp.setMargins(dp(3),dp(3),dp(3),dp(3));
            grid.addView(menuTile(options[i],d),lp);
        }
        scroll.addView(grid);
        shell.addView(scroll,new LinearLayout.LayoutParams(-1,dp(300)));

        TextView signout=new TextView(this);
        signout.setText("Sign out of PRIME TRADE");
        signout.setTextColor(0xFFA94C46);
        signout.setTextSize(12);
        signout.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        signout.setGravity(Gravity.CENTER);
        signout.setPadding(dp(8),dp(12),dp(8),dp(5));
        shell.addView(signout);
        signout.setOnClickListener(v->{
            d.dismiss();
            web.evaluateJavascript("var b=document.getElementById('signOutBtn');if(b)b.click();",null);
        });

        d.setContentView(shell);
        d.show();
        if(d.getWindow()!=null){
            d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            d.getWindow().setGravity(Gravity.BOTTOM);
            int maxHeight=(int)(getResources().getDisplayMetrics().heightPixels*.82f);
            d.getWindow().setLayout(getResources().getDisplayMetrics().widthPixels-dp(18),Math.min(dp(500),maxHeight));
            d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams w=d.getWindow().getAttributes();
            w.dimAmount=.48f;
            d.getWindow().setAttributes(w);
        }
    }

    private View menuTile(String[] option,Dialog dialog){
        LinearLayout tile=new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER_VERTICAL);
        tile.setPadding(dp(11),dp(7),dp(7),dp(7));
        tile.setBackground(round(BG,13));
        TextView icon=new TextView(this);
        icon.setText(option[0]);
        icon.setTextColor(GOLD);
        icon.setTextSize(18);
        icon.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        tile.addView(icon);
        TextView label=new TextView(this);
        label.setText(option[1]);
        label.setTextColor(NAVY);
        label.setTextSize(11);
        label.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        tile.addView(label);
        TextView description=new TextView(this);
        description.setText(option[2]);
        description.setTextColor(MUTED);
        description.setTextSize(8);
        tile.addView(description);
        tile.setOnClickListener(v->{dialog.dismiss();go(option[3]);select(3);});
        return tile;
    }

    private View buildLockOverlay(){
        LinearLayout box=new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(30),dp(30),dp(30),dp(30));
        box.setBackgroundColor(BG);

        TextView mark=new TextView(this);
        mark.setText("🔐");
        mark.setTextSize(48);
        mark.setGravity(Gravity.CENTER);
        box.addView(mark,new LinearLayout.LayoutParams(-1,dp(72)));

        TextView title=new TextView(this);
        title.setText("PRIME TRADE is locked");
        title.setTextColor(NAVY);
        title.setTextSize(21);
        title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams titleLp=new LinearLayout.LayoutParams(-1,-2);
        titleLp.topMargin=dp(12);
        box.addView(title,titleLp);

        TextView note=new TextView(this);
        note.setText("Verify with your enrolled fingerprint or supported face unlock, then complete the fresh one-time location check. You can also choose your phone PIN, pattern or password.");
        note.setTextColor(MUTED);
        note.setTextSize(13);
        note.setGravity(Gravity.CENTER);
        note.setLineSpacing(dp(3),1f);
        LinearLayout.LayoutParams noteLp=new LinearLayout.LayoutParams(-1,-2);
        noteLp.topMargin=dp(9);
        box.addView(note,noteLp);

        Button unlock=new Button(this);
        unlock.setText("Unlock securely");
        unlock.setTextColor(Color.WHITE);
        unlock.setBackground(round(NAVY,14));
        LinearLayout.LayoutParams buttonLp=new LinearLayout.LayoutParams(-1,dp(50));
        buttonLp.topMargin=dp(24);
        box.addView(unlock,buttonLp);
        unlock.setOnClickListener(v->requestAuthentication(null));

        TextView foot=new TextView(this);
        foot.setText("Your biometric data stays with Android. PRIME TRADE receives only the success / failure result.");
        foot.setTextColor(MUTED);
        foot.setTextSize(10);
        foot.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams footLp=new LinearLayout.LayoutParams(-1,-2);
        footLp.topMargin=dp(17);
        box.addView(foot,footLp);
        return box;
    }

    private void toggleAppLock(){
        if(locked){Toast.makeText(this,"Verify to unlock PRIME TRADE.",Toast.LENGTH_SHORT).show();return;}
        engageLock(true);
    }

    private void requestAuthentication(Boolean lockSettingAfter){
        if(lockPromptInFlight||credentialFallbackInFlight)return;
        pendingLockSetting=lockSettingAfter;
        int availability=BiometricManager.from(this).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK);
        if(availability!=BiometricManager.BIOMETRIC_SUCCESS){
            startDeviceCredentialFallback(lockSettingAfter);
            return;
        }
        lockPromptInFlight=true;
        Executor executor=ContextCompat.getMainExecutor(this);
        BiometricPrompt prompt=new BiometricPrompt(this,executor,new BiometricPrompt.AuthenticationCallback(){
            @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result){
                super.onAuthenticationSucceeded(result);
                completeAuthentication();
            }
            @Override public void onAuthenticationError(int code,CharSequence message){
                super.onAuthenticationError(code,message);
                lockPromptInFlight=false;
                if(code==BiometricPrompt.ERROR_NEGATIVE_BUTTON){
                    startDeviceCredentialFallback(lockSettingAfter);
                }else if(locked){
                    Toast.makeText(MainActivity.this,"Verification cancelled. Tap Unlock securely to try again.",Toast.LENGTH_SHORT).show();
                }else{
                    Toast.makeText(MainActivity.this,String.valueOf(message),Toast.LENGTH_SHORT).show();
                }
            }
        });
        BiometricPrompt.PromptInfo info=new BiometricPrompt.PromptInfo.Builder()
            .setTitle(lockSettingAfter==null?"Unlock PRIME TRADE":lockSettingAfter?"Enable PRIME TRADE app lock":"Turn off PRIME TRADE app lock")
            .setSubtitle("Use fingerprint or supported face recognition")
            .setDescription("Your phone may offer screen-lock PIN / pattern as a fallback.")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
            .setNegativeButtonText("Use phone screen lock")
            .build();
        try{prompt.authenticate(info);}
        catch(Exception e){
            lockPromptInFlight=false;
            startDeviceCredentialFallback(lockSettingAfter);
        }
    }

    private void startDeviceCredentialFallback(Boolean lockSettingAfter){
        lockPromptInFlight=false;
        pendingLockSetting=lockSettingAfter;
        KeyguardManager keyguard=(KeyguardManager)getSystemService(Context.KEYGUARD_SERVICE);
        if(keyguard==null||!keyguard.isDeviceSecure()){
            Toast.makeText(this,"First set a phone PIN, pattern or password, or enrol a fingerprint / face in Android Settings.",Toast.LENGTH_LONG).show();
            try{startActivity(new Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS));}catch(Exception ignored){}
            return;
        }
        Intent credential=keyguard.createConfirmDeviceCredentialIntent(
            "Confirm your screen lock",
            "Verify to continue to PRIME TRADE"
        );
        if(credential==null){
            Toast.makeText(this,"This phone could not open its secure screen-lock prompt.",Toast.LENGTH_LONG).show();
            return;
        }
        credentialFallbackInFlight=true;
        try{startActivityForResult(credential,DEVICE_CREDENTIAL_REQUEST);}
        catch(Exception e){
            credentialFallbackInFlight=false;
            Toast.makeText(this,"Phone screen-lock verification is unavailable on this device.",Toast.LENGTH_LONG).show();
        }
    }

    private void finishGameOnlyAuthentication(){
        lockPromptInFlight=false;
        credentialFallbackInFlight=false;
        biometricLocationGateInFlight=false;
        biometricLocationGatePending=false;
        if(locationGateTimeout!=null)locationGateHandler.removeCallbacks(locationGateTimeout);
        locationGateTimeout=null;
        if(pendingLockSetting!=null){
            lockEnabled=pendingLockSetting;
            securePrefs.edit().putBoolean(PREF_BIOMETRIC_LOCK,lockEnabled).apply();
            Toast.makeText(this,lockEnabled?"PRIME TRADE app lock is ON.":"PRIME TRADE app lock is OFF.",Toast.LENGTH_SHORT).show();
        }
        pendingLockSetting=null;
        // Keep locationVerifiedThisLaunch false. Game Zone activity uses foreground
        // heartbeats only; GPS/location is reserved for the separately approved business workspace.
        locationVerifiedThisLaunch=false;
        securePrefs.edit().putBoolean("pt_location_verified_this_launch",false).apply();
        locked=false;
        if(lockOverlay!=null)lockOverlay.setVisibility(View.GONE);
        updateLockButton();
        stopNativePresenceHeartbeat();
        trackGameZoneSection(nativeSection);
        scheduleAuthorizationProfileHeartbeat();
    }

    private void completeAuthentication(){
        lockPromptInFlight=false;
        credentialFallbackInFlight=false;
        if(AuthVault.hasCredentials(this)&&nativeMode&&nativeWorkspace!=null&&nativeWorkspace.isGamingOnly()){
            finishGameOnlyAuthentication();
            nativeWorkspace.refreshAuthorizationProfile(true,()->{
                // A Game Zone-only cached profile can be upgraded while the app is
                // locked. Re-enter the normal business location gate only after the
                // server confirms the new Owner-approved employee profile.
                if(AuthVault.hasCredentials(MainActivity.this)&&nativeMode&&nativeWorkspace!=null
                        &&!nativeWorkspace.isGamingOnly()&&!locationVerifiedThisLaunch
                        &&!biometricLocationGateInFlight){
                    completeAuthentication();
                }
            });
            return;
        }
        if(!AuthVault.hasCredentials(this)){
            finishAuthenticationAfterLocationCheck();
            return;
        }
        if(biometricLocationGateInFlight)return;
        if(!internet()){
            failBiometricLocationVerification("Connect to the internet to verify a fresh location before unlocking PRIME TRADE.");
            return;
        }
        locationVerifiedThisLaunch=false;
        stopNativePresenceHeartbeat();
        biometricGateWasLocked=locked;
        biometricLocationGateInFlight=true;
        biometricLocationGatePending=true;
        if(locationGateTimeout!=null)locationGateHandler.removeCallbacks(locationGateTimeout);
        locationGateTimeout=()->failBiometricLocationVerification("Location verification timed out. Turn on Location Services and try fingerprint verification again.");
        locationGateHandler.postDelayed(locationGateTimeout,30000);
        if(web==null){
            failBiometricLocationVerification("The secure location-verification service is unavailable.");
            return;
        }
        web.setVisibility(View.VISIBLE);
        if(!authBridgeReady||!isTrustedBridgePage(web.getUrl())){
            web.loadUrl(BRIDGE_URL);
            return;
        }
        startPendingBiometricLocationGateIfReady();
    }

    private void startPendingBiometricLocationGateIfReady(){
        if(!biometricLocationGatePending||!biometricLocationGateInFlight||!authBridgeReady||web==null)return;
        if(!isTrustedBridgePage(web.getUrl())){
            web.loadUrl(BRIDGE_URL);
            return;
        }
        biometricLocationGatePending=false;
        web.evaluateJavascript("(function(){var a=window.PTNativeAuth;if(a&&typeof a.verifyBiometricLocation==='function'){a.verifyBiometricLocation();}else if(window.PTNativePort){window.PTNativePort.postMessage(JSON.stringify({action:'location_error',value:'The secure location check is not ready. Refresh PRIME TRADE and retry.'}));}})();",null);
    }

    private void finishAuthenticationAfterLocationCheck(){
        biometricLocationGateInFlight=false;
        biometricLocationGatePending=false;
        if(locationGateTimeout!=null)locationGateHandler.removeCallbacks(locationGateTimeout);
        locationGateTimeout=null;
        if(pendingLockSetting!=null){
            lockEnabled=pendingLockSetting;
            securePrefs.edit().putBoolean(PREF_BIOMETRIC_LOCK,lockEnabled).apply();
            Toast.makeText(this,lockEnabled?"PRIME TRADE app lock is ON.":"PRIME TRADE app lock is OFF.",Toast.LENGTH_SHORT).show();
        }
        pendingLockSetting=null;
        if(AuthVault.hasCredentials(this)){
            locationVerifiedThisLaunch=true;
            securePrefs.edit().putBoolean("pt_location_verified_this_launch",true).apply();
        }
        if(locationVerifiedThisLaunch)trackGameZoneSection(nativeSection);
        locked=false;
        if(lockOverlay!=null)lockOverlay.setVisibility(View.GONE);
        updateLockButton();
        if(nativeWorkspace!=null)nativeWorkspace.onHostResume();
        if(locationVerifiedThisLaunch)activateVerifiedNativeSession();
        if(nativeWorkspace!=null)nativeWorkspace.refreshAuthorizationProfile(true);
        scheduleAuthorizationProfileHeartbeat();
        if(nativeMode&&nativeSection!=null&&("game".equals(nativeSection)||nativeSection.startsWith("game_"))){
            PrimeTradeAds.setGameSectionActive(true);
            PrimeTradeAds.refreshConsentAndPrepare(this);
        }
    }

    private void failBiometricLocationVerification(String message){
        locationVerifiedThisLaunch=false;
        securePrefs.edit().putBoolean("pt_location_verified_this_launch",false).apply();
        stopNativePresenceHeartbeat();
        stopGameZoneHeartbeat();
        biometricLocationGateInFlight=false;
        biometricLocationGatePending=false;
        if(locationGateTimeout!=null)locationGateHandler.removeCallbacks(locationGateTimeout);
        locationGateTimeout=null;
        pendingLockSetting=null;
        locked=AuthVault.hasCredentials(this);
        if(lockOverlay!=null)lockOverlay.setVisibility(locked?View.VISIBLE:View.GONE);
        updateLockButton();
        Toast.makeText(this,message==null||message.trim().isEmpty()
                ?"A fresh location is required before PRIME TRADE can unlock."
                :message,Toast.LENGTH_LONG).show();
    }

    private void scheduleAuthorizationProfileHeartbeat(){
        presenceHandler.removeCallbacks(authorizationProfileHeartbeat);
        if(nativeMode&&!locked&&nativeWorkspace!=null&&AuthVault.hasCredentials(this))
            presenceHandler.postDelayed(authorizationProfileHeartbeat,60_000L);
    }

    private void stopAuthorizationProfileHeartbeat(){
        presenceHandler.removeCallbacks(authorizationProfileHeartbeat);
    }

    private void activateVerifiedNativeSession(){
        if(!locationVerifiedThisLaunch||!AuthVault.hasCredentials(this)||nativeWorkspace==null)return;
        flushPendingCrashSignal();
        if(nativeWorkspace.isGamingOnly()){
            stopNativePresenceHeartbeat();
            trackGameZoneSection(nativeSection);
            return;
        }
        startNativePresenceHeartbeat();
        SyncWork.schedulePeriodic(this);
        observeNativeSync();
        if(internet())SyncWork.enqueueIfIdle(this);
    }

    private void showNativeWorkspace(){
        nativeMode=true;
        if(web!=null){
            // Keep the exact 1dp trusted bridge alive behind the native screen for
            // one-shot GPS and consent prompts; it never renders public web pages.
            web.setVisibility(View.VISIBLE);
            if(!authBridgeReady&&!isTrustedBridgePage(web.getUrl())&&internet())web.loadUrl(BRIDGE_URL);
        }
        if(nativeSignIn!=null)nativeSignIn.setVisibility(View.GONE);
        if(offline!=null)offline.setVisibility(View.GONE);
        if(nativeWorkspace!=null){
            nativeWorkspace.setVisibility(View.VISIBLE);
            nativeWorkspace.render(nativeSection);
            nativeWorkspace.updateStatus();
            nativeWorkspace.refreshAuthorizationProfile(true);
        }
        boolean gameOnly=nativeWorkspace!=null&&nativeWorkspace.isGamingOnly();
        if(gameOnly){
            stopNativePresenceHeartbeat();
            if(!gameZoneSessionStarted)trackGameZoneSection(nativeSection);
        }else if(locationVerifiedThisLaunch)activateVerifiedNativeSession();
        requestAppUpdateNotificationPermissionIfNeeded();
        checkForAppUpdate(true);
    }

    private void observeNativeSync(){
        if(syncObserverReady)return;
        syncObserverReady=true;
        WorkManager.getInstance(this).getWorkInfosForUniqueWorkLiveData("prime_trade_offline_sync").observe(this,infos->{
            if(infos==null||infos.isEmpty()||!nativeMode||nativeWorkspace==null)return;
            boolean finished=true;
            for(WorkInfo info:infos)if(!info.getState().isFinished()){finished=false;break;}
            if(finished)nativeWorkspace.render(nativeSection);
        });
    }

    private boolean instrumentationSkipAuthBridgeNetwork(){
        return (getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
                && getIntent().getBooleanExtra("pt_test_skip_auth_bridge_network", false);
    }

    private void showWebLogin(){
        stopAuthorizationProfileHeartbeat();
        // The user always sees the native Android sign-in screen. A 1x1, non-interactive
        // WebView is retained only as the secure host-auth SDK bridge; no website UI is loaded.
        nativeMode=false;
        if(nativeWorkspace!=null)nativeWorkspace.setVisibility(View.GONE);
        if(offline!=null)offline.setVisibility(View.GONE);
        if(nativeSignIn!=null){nativeSignIn.setVisibility(View.VISIBLE);nativeSignIn.showEmailMode();}
        if(bottomNavView!=null)bottomNavView.setVisibility(View.GONE);
        if(web!=null){
            web.setVisibility(View.VISIBLE);
            if(instrumentationSkipAuthBridgeNetwork()){
                // Deterministic local page for instrumentation; it must not depend on emulator DNS.
                web.setTag("pt-test-local-auth-bridge");
                web.loadDataWithBaseURL("https://prime-trade-v14.hatchable.site/",
                        "<!doctype html><html lang=\"en\"><head><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"></head><body></body></html>",
                        "text/html","UTF-8",null);
            }else if(internet()&&!authBridgeReady){
                web.loadUrl(BRIDGE_URL);
            }
        }
        if(!internet()&&nativeSignIn!=null)nativeSignIn.setAuthError("Connect to the internet to sign in. Your saved offline data is unchanged.");
    }

    private String ensureAndroidAppLoginSession(){
        if(securePrefs==null)securePrefs=getSharedPreferences(PREFS,MODE_PRIVATE);
        String id=securePrefs.getString("pt_android_app_login_instance","");
        if(id==null||!id.matches("[A-Za-z0-9_-]{16,64}")){
            id=UUID.randomUUID().toString().replace("-","");
            securePrefs.edit().putString("pt_android_app_login_instance",id).apply();
        }
        return id;
    }

    private void beginAndroidAppLoginSession(){
        if(securePrefs==null)securePrefs=getSharedPreferences(PREFS,MODE_PRIVATE);
        securePrefs.edit().putString("pt_android_app_login_instance",UUID.randomUUID().toString().replace("-","")).apply();
    }

    private String androidInstallIdHash(){
        if(securePrefs==null)securePrefs=getSharedPreferences(PREFS,MODE_PRIVATE);
        String installId=securePrefs.getString("pt_android_install_id","");
        if(installId==null||installId.isEmpty()){
            installId=UUID.randomUUID().toString();
            securePrefs.edit().putString("pt_android_install_id",installId).apply();
        }
        try{
            byte[] digest=MessageDigest.getInstance("SHA-256").digest(installId.getBytes(StandardCharsets.UTF_8));
            StringBuilder result=new StringBuilder();
            for(byte value:digest)result.append(String.format(java.util.Locale.ROOT,"%02x",value&0xff));
            return result.toString();
        }catch(Exception ignored){return "";}
    }

    private String androidDeviceLabel(){
        String maker=Build.MANUFACTURER==null?"Android":Build.MANUFACTURER.trim();
        String model=Build.MODEL==null?"device":Build.MODEL.trim();
        String value=(maker+" "+model).replaceAll("[\\r\\n]+"," ").trim();
        return value.length()>90?value.substring(0,90):value;
    }

    private void postNativeAppPresence(String action,Runnable after){
        JSONObject credentials=AuthVault.read(this);
        if(credentials==null){if(after!=null)after.run();return;}
        new Thread(()->{
            HttpURLConnection connection=null;
            try{
                URL endpoint=new URL(URL+"api/staff/app-presence");
                connection=OfficialHttp.open(endpoint.toString());
                connection.setRequestMethod("POST");
                connection.setConnectTimeout(10000);
                connection.setReadTimeout(12000);
                connection.setUseCaches(false);
                connection.setDoOutput(true);
                connection.setRequestProperty("Accept","application/json");
                connection.setRequestProperty("Content-Type","application/json; charset=utf-8");
                connection.setRequestProperty("Cookie",credentials.optString("cookie",""));
                connection.setRequestProperty("x-pt-session",credentials.optString("session",""));
                JSONObject report=new JSONObject();
                report.put("action",action);
                report.put("login_instance_id",ensureAndroidAppLoginSession());
                report.put("install_id_hash",androidInstallIdHash());
                report.put("device_label","PRIME TRADE Android APK · "+androidDeviceLabel());
                report.put("android_version",Build.VERSION.RELEASE==null?"Unknown":Build.VERSION.RELEASE);
                report.put("app_version",BuildConfig.VERSION_NAME);
                report.put("version_code",BuildConfig.VERSION_CODE);
                byte[] body=report.toString().getBytes(StandardCharsets.UTF_8);
                connection.setFixedLengthStreamingMode(body.length);
                try(OutputStream output=connection.getOutputStream()){output.write(body);}
                int code=connection.getResponseCode();
                if(code==404&&"heartbeat".equals(action)){
                    connection.disconnect();connection=null;
                    postNativeAppPresence("start",null);
                }else if(code<200||code>=300){
                    android.util.Log.w("PRIME TRADE","Android APK activity report was not accepted ("+code+").");
                }
            }catch(Exception error){
                if(!"heartbeat".equals(action))android.util.Log.w("PRIME TRADE","Android APK login event could not be reported.",error);
            }finally{
                if(connection!=null)connection.disconnect();
                if(after!=null)runOnUiThread(after);
            }
        },"pt-android-app-presence").start();
    }

    private void startNativePresenceHeartbeat(){
        stopNativePresenceHeartbeat();
        if(!nativeMode||!locationVerifiedThisLaunch||!AuthVault.hasCredentials(this)||!internet()
                ||(nativeWorkspace!=null&&nativeWorkspace.isGamingOnly()))return;
        if(!nativeAttendanceSessionStarted){
            beginAndroidAppLoginSession();
            ensureAndroidAppLoginSession();
            postNativePresence("start",null);
            postNativeAppPresence("start",null);
            nativeAttendanceSessionStarted=true;
        }else{
            postNativePresence("heartbeat",null);
            postNativeAppPresence("heartbeat",null);
        }
        presenceHeartbeat=new Runnable(){
            @Override public void run(){
                if(!nativeMode||!AuthVault.hasCredentials(MainActivity.this))return;
                postNativePresence("heartbeat",null);
                postNativeAppPresence("heartbeat",null);
                presenceHandler.postDelayed(this,45_000L);
            }
        };
        presenceHeartbeat.run();
    }

    private void stopNativePresenceHeartbeat(){
        if(presenceHeartbeat!=null)presenceHandler.removeCallbacks(presenceHeartbeat);
        presenceHeartbeat=null;
    }

    private void postNativePresence(String action,Runnable after){
        JSONObject credentials=AuthVault.read(this);
        if(credentials==null){if(after!=null)after.run();return;}
        new Thread(()->{
            HttpURLConnection connection=null;
            try{
                URL endpoint=new URL(URL+"api/staff/presence");
                connection=OfficialHttp.open(endpoint.toString());
                connection.setRequestMethod("POST");
                connection.setConnectTimeout(10000);
                connection.setReadTimeout(12000);
                connection.setUseCaches(false);
                connection.setDoOutput(true);
                connection.setRequestProperty("Accept","application/json");
                connection.setRequestProperty("Content-Type","application/json; charset=utf-8");
                connection.setRequestProperty("Cookie",credentials.optString("cookie",""));
                connection.setRequestProperty("x-pt-session",credentials.optString("session",""));
                JSONObject attendance = new JSONObject();
                attendance.put("action", action);
                attendance.put("session_key", credentials.optString("session", ""));
                if("start".equals(action)){
                    attendance.put("device_label","PRIME TRADE Android APK · "+androidDeviceLabel());
                    attendance.put("device_fingerprint_hash",androidInstallIdHash());
                }
                byte[] body=attendance.toString().getBytes(StandardCharsets.UTF_8);
                connection.setFixedLengthStreamingMode(body.length);
                try(OutputStream output=connection.getOutputStream()){output.write(body);}
                int code=connection.getResponseCode();
                if(code==401||code==404)android.util.Log.w("PRIME TRADE","Native attendance session needs a fresh sign-in ("+code+").");
            }catch(Exception error){
                if(!"heartbeat".equals(action))android.util.Log.w("PRIME TRADE","Native sign-out attendance update skipped",error);
            }finally{
                if(connection!=null)connection.disconnect();
                if(after!=null)runOnUiThread(after);
            }
        }).start();
    }


    private void pickProfilePhoto(NativeWorkspaceView.ProfilePhotoCallback callback){
        if(callback==null)return;
        if(!internet()){callback.complete(null,"Connect to the internet before uploading your profile photo.");return;}
        if(pendingProfilePhotoCallback!=null){callback.complete(null,"Another profile photo picker is already open. Finish it first.");return;}
        pendingProfilePhotoCallback=callback;
        Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        picker.addCategory(Intent.CATEGORY_OPENABLE);
        picker.setType("image/*");
        picker.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"image/jpeg","image/png","image/webp"});
        picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try{startActivityForResult(picker,PROFILE_PHOTO_REQUEST);}
        catch(Exception error){
            pendingProfilePhotoCallback=null;
            callback.complete(null,"Android could not open the photo picker: "+(error.getMessage()==null?"unknown error":error.getMessage()));
        }
    }

    private void uploadPickedProfilePhoto(Uri uri,NativeWorkspaceView.ProfilePhotoCallback callback){
        JSONObject credentials=AuthVault.read(this);
        if(credentials==null){callback.complete(null,"Please sign in again before uploading a profile photo.");return;}
        new Thread(()->{
            HttpURLConnection connection=null;
            try{
                String mime=getContentResolver().getType(uri);
                if(mime==null)mime="";
                mime=mime.trim().toLowerCase(java.util.Locale.ROOT);
                if(!mime.equals("image/jpeg")&&!mime.equals("image/png")&&!mime.equals("image/webp")){
                    throw new IllegalArgumentException("Use a JPG, PNG or WebP profile photo.");
                }
                byte[] imageBytes;
                try(InputStream input=getContentResolver().openInputStream(uri);
                    ByteArrayOutputStream output=new ByteArrayOutputStream()){
                    if(input==null)throw new IllegalStateException("Android could not read the selected photo.");
                    byte[] buffer=new byte[8192];int count;
                    while((count=input.read(buffer))!=-1){
                        if(output.size()+count>2L*1024L*1024L){
                            throw new IllegalArgumentException("Profile photo must be 2 MB or smaller.");
                        }
                        output.write(buffer,0,count);
                    }
                    imageBytes=output.toByteArray();
                }
                if(imageBytes.length==0)throw new IllegalArgumentException("The selected photo is empty.");
                boolean validJpeg=imageBytes.length>3&&(imageBytes[0]&0xff)==0xff&&(imageBytes[1]&0xff)==0xd8&&(imageBytes[2]&0xff)==0xff;
                boolean validPng=imageBytes.length>=8&&(imageBytes[0]&0xff)==0x89&&imageBytes[1]=='P'&&imageBytes[2]=='N'&&imageBytes[3]=='G';
                boolean validWebp=imageBytes.length>=12&&imageBytes[0]=='R'&&imageBytes[1]=='I'&&imageBytes[2]=='F'&&imageBytes[3]=='F'
                        &&imageBytes[8]=='W'&&imageBytes[9]=='E'&&imageBytes[10]=='B'&&imageBytes[11]=='P';
                if(!(validJpeg||validPng||validWebp))throw new IllegalArgumentException("The selected file is not a valid JPG, PNG or WebP image.");

                String extension=mime.equals("image/jpeg")?"jpg":mime.equals("image/png")?"png":"webp";
                String fileName="prime-trade-profile."+extension;
                String boundary="----PrimeTradeAvatar"+UUID.randomUUID().toString().replace("-","");
                ByteArrayOutputStream multipart=new ByteArrayOutputStream();
                multipart.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\"avatar\"; filename=\""+fileName+"\"\r\nContent-Type: "+mime+"\r\n\r\n").getBytes(StandardCharsets.UTF_8));
                multipart.write(imageBytes);
                multipart.write(("\r\n--"+boundary+"--\r\n").getBytes(StandardCharsets.UTF_8));
                byte[] requestBody=multipart.toByteArray();
                connection=OfficialHttp.open(new URL(URL+"api/staff/avatar").toString());
                connection.setRequestMethod("POST");
                connection.setConnectTimeout(20000);
                connection.setReadTimeout(30000);
                connection.setUseCaches(false);
                connection.setDoOutput(true);
                connection.setRequestProperty("Accept","application/json");
                connection.setRequestProperty("Cookie",credentials.optString("cookie",""));
                connection.setRequestProperty("x-pt-session",credentials.optString("session",""));
                connection.setRequestProperty("Content-Type","multipart/form-data; boundary="+boundary);
                connection.setFixedLengthStreamingMode(requestBody.length);
                try(OutputStream output=connection.getOutputStream()){output.write(requestBody);}
                int code=connection.getResponseCode();
                String responseBody=OfficialHttp.readBody(connection,OfficialHttp.MAX_API_RESPONSE_BYTES);
                if(code<200||code>=300)throw new IllegalStateException(OfficialHttp.safeErrorMessage(responseBody,code));
                JSONObject response=OfficialHttp.parseJson(responseBody);
                String avatarUrl=response.optString("avatar_url","");
                if(!response.optBoolean("ok",false)||!avatarUrl.toLowerCase(java.util.Locale.ROOT).startsWith("https://")){
                    throw new IllegalStateException("Official did not confirm a secure profile photo URL.");
                }
                runOnUiThread(()->callback.complete(avatarUrl,null));
            }catch(Exception error){
                String message=error.getMessage()==null?"The profile photo could not be uploaded.":error.getMessage();
                runOnUiThread(()->callback.complete(null,message));
            }finally{
                if(connection!=null)connection.disconnect();
            }
        }).start();
    }

    private void pickFinancialDocument(String documentType,NativeWorkspaceView.DocumentUploadCallback callback){
        if(callback==null)return;
        if(!internet()){callback.complete(0,"Connect to the internet to upload the original financial document.");return;}
        if(pendingFinancialDocumentCallback!=null){callback.complete(0,"Another document picker is already open. Finish it first.");return;}
        pendingFinancialDocumentType=documentType==null?"":documentType;
        pendingFinancialDocumentCallback=callback;
        Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        picker.addCategory(Intent.CATEGORY_OPENABLE);
        picker.setType("*/*");
        picker.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"application/pdf","image/jpeg","image/png","image/webp"});
        picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try{startActivityForResult(picker,FINANCIAL_DOCUMENT_REQUEST);}
        catch(Exception error){
            pendingFinancialDocumentCallback=null;pendingFinancialDocumentType="";
            callback.complete(0,"Android could not open the document picker: "+(error.getMessage()==null?"unknown error":error.getMessage()));
        }
    }

    private void uploadPickedFinancialDocument(Uri uri,String documentType,NativeWorkspaceView.DocumentUploadCallback callback){
        JSONObject credentials=AuthVault.read(this);
        if(credentials==null){callback.complete(0,"Please sign in again before uploading a financial document.");return;}
        new Thread(()->{
            HttpURLConnection connection=null;
            try{
                String fileName="financial-document";
                try(Cursor cursor=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
                    if(cursor!=null&&cursor.moveToFirst()){
                        int index=cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                        if(index>=0){String candidate=cursor.getString(index);if(candidate!=null&&!candidate.trim().isEmpty())fileName=candidate.trim();}
                    }
                }catch(Exception ignored){}
                fileName=fileName.replace("\\","_").replace("\"","_").replace("\r","_").replace("\n","_");
                byte[] fileBytes;
                try(InputStream input=getContentResolver().openInputStream(uri);ByteArrayOutputStream output=new ByteArrayOutputStream()){
                    if(input==null)throw new IllegalStateException("Android could not read the selected file.");
                    byte[] chunk=new byte[8192];int read;long total=0;
                    while((read=input.read(chunk))!=-1){
                        total+=read;if(total>6L*1024L*1024L)throw new IllegalArgumentException("Financial documents must be 6 MB or smaller.");
                        output.write(chunk,0,read);
                    }
                    fileBytes=output.toByteArray();
                }
                if(fileBytes.length==0)throw new IllegalArgumentException("The selected document is empty.");
                String mime=getContentResolver().getType(uri);
                if(mime==null||mime.trim().isEmpty())mime="application/octet-stream";
                String boundary="----PrimeTrade"+UUID.randomUUID().toString().replace("-","");
                ByteArrayOutputStream multipart=new ByteArrayOutputStream();
                multipart.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\"document_type\"\r\n\r\n"+documentType+"\r\n").getBytes(StandardCharsets.UTF_8));
                multipart.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\"file\"; filename=\""+fileName+"\"\r\nContent-Type: "+mime+"\r\n\r\n").getBytes(StandardCharsets.UTF_8));
                multipart.write(fileBytes);
                multipart.write(("\r\n--"+boundary+"--\r\n").getBytes(StandardCharsets.UTF_8));
                byte[] requestBody=multipart.toByteArray();
                connection=OfficialHttp.open(new URL(URL+"api/financial-documents").toString());
                connection.setRequestMethod("POST");connection.setConnectTimeout(20000);connection.setReadTimeout(30000);
                connection.setUseCaches(false);connection.setDoOutput(true);
                connection.setRequestProperty("Accept","application/json");
                connection.setRequestProperty("Cookie",credentials.optString("cookie",""));
                connection.setRequestProperty("x-pt-session",credentials.optString("session",""));
                connection.setRequestProperty("Content-Type","multipart/form-data; boundary="+boundary);
                connection.setFixedLengthStreamingMode(requestBody.length);
                try(OutputStream output=connection.getOutputStream()){output.write(requestBody);}
                int code=connection.getResponseCode();
                String responseBody=OfficialHttp.readBody(connection,OfficialHttp.MAX_API_RESPONSE_BYTES);
                if(code<200||code>=300)throw new IllegalStateException(OfficialHttp.safeErrorMessage(responseBody,code));
                JSONObject response=OfficialHttp.parseJson(responseBody);
                JSONObject document=response.optJSONObject("document");
                long id=document==null?0:document.optLong("id",0);
                if(id<=0)throw new IllegalStateException("Official upload returned no valid financial document reference.");
                long result=id;
                runOnUiThread(()->callback.complete(result,null));
            }catch(Exception error){
                String message=error.getMessage()==null?"The financial document could not be uploaded.":error.getMessage();
                runOnUiThread(()->callback.complete(0,message));
            }finally{if(connection!=null)connection.disconnect();}
        }).start();
    }

    private String gameZoneAuditSessionId(){
        if(gameZoneSessionId==null||gameZoneSessionId.length()<12)
            gameZoneSessionId=UUID.randomUUID().toString().replace("-","");
        return gameZoneSessionId;
    }

    private JSONObject nativeBusinessActionIntent(String path,String method,JSONObject body){
        if(!"POST".equalsIgnoreCase(method)||path==null)return null;
        try{
            String type=Uri.parse("https://"+HOST+(path.startsWith("/")?path:"/"+path)).getQueryParameter("type");
            if("/api/data".equals(Uri.parse("https://"+HOST+path).getPath())){
                if("invoices".equals(type))return actionIntent("invoice_created","invoice","Cash memo / bill created · "+(body==null?"":body.optString("invoice_no","")),body==null?"":body.optString("invoice_no",""));
                if("payments".equals(type))return actionIntent("payment_recorded","payment","Customer payment recorded · "+(body==null?"":body.optString("customer_name","")),body==null?"":body.optString("invoice_no",""));
                if("expenses".equals(type))return actionIntent("expense_saved","expense","Expense saved · "+(body==null?"":body.optString("title","")),body==null?"":body.optString("title",""));
                if("customers".equals(type))return actionIntent("customer_saved","customer","Customer record saved · "+(body==null?"":body.optString("name","")),body==null?"":body.optString("name",""));
                if("products".equals(type))return actionIntent("product_saved","product","Product record saved · "+(body==null?"":body.optString("name","")),body==null?"":body.optString("name",""));
                if("stock".equals(type))return actionIntent("stock_movement","stock","Stock movement saved · "+(body==null?"":body.optString("direction","")),body==null?"":body.optString("reference",""));
            }
            if("/api/suppliers".equals(Uri.parse("https://"+HOST+path).getPath())){
                String action=body==null?"supplier":body.optString("action","supplier");
                if("purchase".equalsIgnoreCase(action))return actionIntent("supplier_bill_saved","supplier_bill","Supplier purchase bill saved · "+body.optString("bill_no",""),body.optString("bill_no",""));
                if("payment".equalsIgnoreCase(action))return actionIntent("supplier_payment_saved","supplier_payment","Supplier payment saved · "+body.optString("supplier_name",""),body.optString("supplier_bill_id",""));
                return actionIntent("supplier_saved","supplier","Supplier record saved · "+(body==null?"":body.optString("name","")),body==null?"":body.optString("id",""));
            }
            if("/api/staff/profile".equals(Uri.parse("https://"+HOST+path).getPath()))
                return actionIntent("employee_profile_updated","employee_profile","Employee profile updated","");
        }catch(Exception ignored){}
        return null;
    }

    private JSONObject actionIntent(String type,String entity,String label,String hint){
        JSONObject out=new JSONObject();
        try{out.put("action_type",type);out.put("entity_type",entity);out.put("action_label",label);out.put("hint",hint);}catch(Exception ignored){}
        return out;
    }

    private void captureOneShotActionLocation(ActionLocationCallback callback){
        if(callback==null)return;
        // The GitHub sideload APK has no location permission; skip only the audit stamp.
        // All business records remain saveable without location on both distributions.
        if(!BuildConfig.PT_PLAY_STORE_DISTRIBUTION){
            callback.complete(null,null);
            return;
        }
        if(!hasLocationPermission()){
            if(pendingActionLocationPermissionCallback!=null){
                callback.complete(null,null);
                return;
            }
            pendingActionLocationPermissionCallback=callback;
            new AlertDialog.Builder(this)
                    .setTitle("Add approximate location?")
                    .setMessage("PRIME TRADE can attach one approximate location stamp to this action for the Owner's activity audit. This is optional. Your record will still save when you choose Not now.")
                    .setPositiveButton("Allow location",(dialog,which)->requestPermissions(
                            new String[]{Manifest.permission.ACCESS_COARSE_LOCATION},ACTION_LOCATION_PERMISSION_REQUEST))
                    .setNegativeButton("Not now",(dialog,which)->{
                        pendingActionLocationPermissionCallback=null;
                        callback.complete(null,null);
                    })
                    .setOnCancelListener(dialog->{
                        pendingActionLocationPermissionCallback=null;
                        callback.complete(null,null);
                    })
                    .show();
            return;
        }
        try{
            new OneShotActionLocation(callback).start();
        }catch(Exception ignored){
            callback.complete(null,null);
        }
    }

    // Permission is gated by PT_PLAY_STORE_DISTRIBUTION and hasLocationPermission() before construction.
    @SuppressLint("MissingPermission")
    private final class OneShotActionLocation{
        private final ActionLocationCallback callback;
        private final LocationManager manager;
        private final Handler handler=new Handler(Looper.getMainLooper());
        private final ArrayList<String> providers=new ArrayList<>();
        private final ArrayList<CancellationSignal> cancellations=new ArrayList<>();
        private int nextProvider=0;
        private boolean completed=false;
        private final Runnable timeout=()->finish(null,"Location check timed out. Turn on Location Services and try the action again.");
        OneShotActionLocation(ActionLocationCallback callback){
            this.callback=callback;
            this.manager=(LocationManager)getSystemService(Context.LOCATION_SERVICE);
        }
        void start(){
            if(manager==null)throw new IllegalStateException("Location Services are unavailable.");
            // ACCESS_COARSE_LOCATION is the only declared permission. Use network-derived
            // approximate location; never probe GPS or request precise coordinates.
            try{if(manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER))providers.add(LocationManager.NETWORK_PROVIDER);}catch(Exception ignored){}
            if(providers.isEmpty()){
                finish(null,"Turn on your phone's Location Services before saving this business action.");
                return;
            }
            handler.postDelayed(timeout,18000L);
            requestNext();
        }
        private void requestNext(){
            if(completed)return;
            if(nextProvider>=providers.size()){
                finish(null,"A fresh GPS location could not be obtained. Turn on Location Services and retry.");
                return;
            }
            String provider=providers.get(nextProvider++);
            try{
                if(Build.VERSION.SDK_INT>=30){
                    CancellationSignal signal=new CancellationSignal();
                    cancellations.add(signal);
                    manager.getCurrentLocation(provider,signal,getMainExecutor(),this::accept);
                }else{
                    manager.requestSingleUpdate(provider,new LocationListener(){
                        @Override public void onLocationChanged(Location location){accept(location);}
                        @Override public void onStatusChanged(String provider,int status,Bundle extras){}
                        @Override public void onProviderEnabled(String provider){}
                        @Override public void onProviderDisabled(String provider){requestNext();}
                    },Looper.getMainLooper());
                }
            }catch(SecurityException error){
                finish(null,"Location permission was denied. Allow location access to save this business action.");
            }catch(Exception error){
                requestNext();
            }
        }
        private void accept(Location location){
            if(completed)return;
            if(location==null){requestNext();return;}
            long age=System.currentTimeMillis()-location.getTime();
            float accuracy=location.hasAccuracy()?location.getAccuracy():Float.MAX_VALUE;
            if(age< -120000L||age>120000L||!Float.isFinite(accuracy)||accuracy>5000f){
                requestNext();
                return;
            }
            JSONObject fix=new JSONObject();
            try{
                fix.put("latitude",location.getLatitude());
                fix.put("longitude",location.getLongitude());
                fix.put("accuracy_m",(double)accuracy);
                fix.put("captured_at",new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",java.util.Locale.US){
                    {setTimeZone(java.util.TimeZone.getTimeZone("UTC"));}
                }.format(new java.util.Date(location.getTime())));
                fix.put("device_label",Build.MANUFACTURER+" "+Build.MODEL);
                fix.put("app_platform","Android APK");
            }catch(Exception ignored){}
            finish(fix,null);
        }
        private void finish(JSONObject fix,String error){
            if(completed)return;
            completed=true;
            handler.removeCallbacks(timeout);
            for(CancellationSignal signal:cancellations){try{signal.cancel();}catch(Exception ignored){}}
            runOnUiThread(()->callback.complete(fix,error));
        }
    }

    private void postNativeBusinessActionLocation(JSONObject credentials,JSONObject intent,JSONObject fix,JSONObject response) throws Exception{
        JSONObject payload=new JSONObject();
        payload.put("action","record_activity");
        payload.put("event_id",UUID.randomUUID().toString());
        payload.put("action_type",intent.optString("action_type","other_business_action"));
        payload.put("entity_type",intent.optString("entity_type","business_record"));
        payload.put("entity_id",nativeActionEntityId(intent,response));
        payload.put("action_label",intent.optString("action_label","Business action saved"));
        payload.put("latitude",fix.optDouble("latitude"));
        payload.put("longitude",fix.optDouble("longitude"));
        payload.put("accuracy_m",fix.optDouble("accuracy_m"));
        payload.put("captured_at",fix.optString("captured_at"));
        payload.put("device_label",fix.optString("device_label","Android"));
        payload.put("app_platform","Android APK");
        HttpURLConnection audit=null;
        try{
            audit=OfficialHttp.open(URL+"api/staff/login-location");
            audit.setRequestMethod("POST");
            audit.setConnectTimeout(10000);
            audit.setReadTimeout(12000);
            audit.setUseCaches(false);
            audit.setDoOutput(true);
            audit.setRequestProperty("Accept","application/json");
            audit.setRequestProperty("Content-Type","application/json; charset=utf-8");
            audit.setRequestProperty("Cookie",credentials.optString("cookie",""));
            audit.setRequestProperty("x-pt-session",credentials.optString("session",""));
            byte[] bytes=payload.toString().getBytes(StandardCharsets.UTF_8);
            audit.setFixedLengthStreamingMode(bytes.length);
            try(OutputStream out=audit.getOutputStream()){out.write(bytes);}
            int code=audit.getResponseCode();
            String raw=OfficialHttp.readBody(audit,65536);
            if(code<200||code>=300)throw new IllegalStateException(OfficialHttp.safeErrorMessage(raw,code));
        }finally{if(audit!=null)audit.disconnect();}
    }

    private String nativeActionEntityId(JSONObject intent,JSONObject response){
        JSONObject row=response.optJSONObject("row");
        if(row!=null&&row.has("id"))return row.optString("id","");
        JSONObject bill=response.optJSONObject("bill");
        if(bill!=null&&bill.has("id"))return bill.optString("id","");
        return intent.optString("hint","");
    }

    public void captureOfflineBusinessActionLocation(String dataType,JSONObject body,NativeWorkspaceView.RemoteCallback callback){
        if(callback==null)return;
        JSONObject intent=nativeBusinessActionIntent("/api/data?type="+Uri.encode(dataType==null?"":dataType),"POST",body);
        // The offline record itself must remain saveable even when the user skips location.
        // Location is only an optional audit attachment; the encrypted outbox is independent.
        if(intent==null){
            callback.complete(null,null);
            return;
        }
        captureOneShotActionLocation((fix,error)->{
            if(error!=null||fix==null){
                callback.complete(null,null);
                return;
            }
            try{
                JSONObject audit=new JSONObject(intent.toString());
                audit.put("event_id",UUID.randomUUID().toString());
                audit.put("entity_id",intent.optString("hint",""));
                audit.remove("hint");
                audit.put("latitude",fix.optDouble("latitude"));
                audit.put("longitude",fix.optDouble("longitude"));
                audit.put("accuracy_m",fix.optDouble("accuracy_m"));
                audit.put("captured_at",fix.optString("captured_at"));
                audit.put("device_label",fix.optString("device_label","Android"));
                audit.put("app_platform","Android APK");
                callback.complete(audit,null);
            }catch(Exception buildError){
                // Audit metadata is best-effort; do not discard the business record.
                callback.complete(null,null);
            }
        });
    }

    private void nativeApiRequest(String path,String method,JSONObject body,NativeWorkspaceView.RemoteCallback callback){
        JSONObject credentials=AuthVault.read(this);
        if(credentials==null){callback.complete(null,"Please sign in again to use PRIME TRADE.");return;}
        if(!internet()){callback.complete(null,"Connect to the internet. This operation was not saved.");return;}
        if("/api/game-zone-activity".equals(path)&&"POST".equalsIgnoreCase(method)){
            try{
                if(body==null)body=new JSONObject();
                if(!body.has("session_id"))body.put("session_id",gameZoneAuditSessionId());
                if(!body.has("event_id"))body.put("event_id",UUID.randomUUID().toString());
                if(!body.has("device_label"))body.put("device_label",Build.MANUFACTURER+" "+Build.MODEL);
                if(!body.has("app_platform"))body.put("app_platform","Android APK");
            }catch(Exception ignored){}
        }
        final JSONObject requestBody=body;
        final JSONObject actionIntent=nativeWorkspace!=null&&!nativeWorkspace.isGamingOnly()?nativeBusinessActionIntent(path,method,body):null;
        final JSONObject[] locationHolder=new JSONObject[]{null};
        final Runnable request=()->new Thread(()->{
            boolean readOnlyGet="GET".equalsIgnoreCase(method);
            boolean recovered=false;
            try{
                String route=path.startsWith("/")?path.substring(1):path;
                for(int attempt=0;attempt<3;attempt++){
                    HttpURLConnection connection=null;
                    try{
                        connection=OfficialHttp.open(new URL(new URL(URL),route).toString());
                        connection.setRequestMethod(method);
                        boolean liveGameRequest = route.startsWith("api/game-zone-matches");
                        connection.setConnectTimeout(liveGameRequest ? 8000 : 15000);
                        connection.setReadTimeout(liveGameRequest ? 10000 : 20000);
                        connection.setUseCaches(false);
                        connection.setRequestProperty("Accept","application/json");
                        connection.setRequestProperty("Cookie",credentials.optString("cookie",""));
                        connection.setRequestProperty("x-pt-session",credentials.optString("session",""));
                        if(requestBody!=null){
                            byte[] bytes=requestBody.toString().getBytes(StandardCharsets.UTF_8);
                            connection.setDoOutput(true);
                            connection.setRequestProperty("Content-Type","application/json; charset=utf-8");
                            connection.setFixedLengthStreamingMode(bytes.length);
                            try(OutputStream output=connection.getOutputStream()){output.write(bytes);}
                        }
                        int code=connection.getResponseCode();
                        String responseBody=OfficialHttp.readBody(connection,OfficialHttp.MAX_API_RESPONSE_BYTES);
                        if(code<200||code>=300){
                            boolean transientStatus=code==408||code==429||code==500||code==502||code==503||code==504;
                            if(readOnlyGet&&transientStatus&&attempt<2){
                                recovered=true;
                            }else{
                                throw new IllegalStateException(OfficialHttp.safeErrorMessage(responseBody,code));
                            }
                        }else{
                            JSONObject response=OfficialHttp.parseJson(responseBody);
                            if(actionIntent!=null&&locationHolder[0]!=null){
                                try{postNativeBusinessActionLocation(credentials,actionIntent,locationHolder[0],response);}
                                catch(Exception auditError){
                                    android.util.Log.e("PRIME TRADE","Business action saved but its location audit could not sync",auditError);
                                    runOnUiThread(()->Toast.makeText(MainActivity.this,"Record saved, but its GPS audit stamp could not sync. Reconnect and retry the record log.",Toast.LENGTH_LONG).show());
                                }
                            }
                            if(recovered)reportClientHealthEvent("client_recovery_succeeded","NATIVE_READ_RETRY",code);
                            JSONObject finalResponse=response;
                            runOnUiThread(()->callback.complete(finalResponse,null));
                            return;
                        }
                    }catch(java.io.IOException networkError){
                        if(!readOnlyGet||attempt>=2)throw networkError;
                        recovered=true;
                    }finally{
                        if(connection!=null)connection.disconnect();
                    }
                    if(readOnlyGet&&attempt<2){
                        try{Thread.sleep(attempt==0?450L:1100L);}
                        catch(InterruptedException interrupted){Thread.currentThread().interrupt();throw new java.io.IOException("Native API retry was interrupted.",interrupted);}
                    }
                }
                throw new java.io.IOException("The bounded native GET recovery retry limit was reached.");
            }catch(Exception error){
                String message=error.getMessage()==null?"Official request could not be completed.":error.getMessage();
                if(!"/api/staff/client-health".equals(path)&&
                    (error instanceof java.io.IOException||message.matches("(?s).*\\b(408|429|5[0-9]{2})\\b.*")||
                     message.toLowerCase(java.util.Locale.ROOT).contains("timed out")))
                    reportClientHealthEvent("client_runtime_error","NATIVE_API_REQUEST",0);
                runOnUiThread(()->callback.complete(null,message));
            }
        },"pt-native-api").start();

        if(actionIntent!=null){
            captureOneShotActionLocation((location,error)->{
                // A location denial / unavailable provider is not a business-operation failure.
                // Save the requested record normally; only attach a GPS audit event when a fix exists.
                if(location!=null)locationHolder[0]=location;
                request.run();
            });
        }else{
            request.run();
        }
    }

    private void openNativeCustomerLedger(long customerId){
        if(customerId<=0){Toast.makeText(this,"This customer record has no valid ID.",Toast.LENGTH_SHORT).show();return;}
        if(!internet()){Toast.makeText(this,"Connect to the internet to load the complete customer ledger. Offline records remain saved.",Toast.LENGTH_LONG).show();return;}
        JSONObject credentials=AuthVault.read(this);
        if(credentials==null){Toast.makeText(this,"Please sign in again to view the customer ledger.",Toast.LENGTH_LONG).show();return;}
        new Thread(()->{
            HttpURLConnection connection=null;
            try{
                URL endpoint=new URL(URL+"api/customer-ledger?customer_id="+customerId);
                connection=OfficialHttp.open(endpoint.toString());
                connection.setRequestMethod("GET");
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(20000);
                connection.setUseCaches(false);
                connection.setRequestProperty("Accept","application/json");
                connection.setRequestProperty("Cookie",credentials.optString("cookie",""));
                connection.setRequestProperty("x-pt-session",credentials.optString("session",""));
                int code=connection.getResponseCode();
                String raw=OfficialHttp.readBody(connection,OfficialHttp.MAX_API_RESPONSE_BYTES);
                if(code<200||code>=300)throw new IllegalStateException(OfficialHttp.safeErrorMessage(raw,code));
                JSONObject data=OfficialHttp.parseJson(raw);
                runOnUiThread(()->showNativeCustomerLedger(data));
            }catch(Exception error){
                runOnUiThread(()->Toast.makeText(MainActivity.this,error.getMessage()==null?"Customer ledger could not be loaded.":error.getMessage(),Toast.LENGTH_LONG).show());
            }finally{if(connection!=null)connection.disconnect();}
        }).start();
    }

    private void showNativeCustomerLedger(JSONObject data){
        JSONObject customer=data.optJSONObject("customer"),summary=data.optJSONObject("summary");
        if(customer==null)customer=new JSONObject();
        if(summary==null)summary=new JSONObject();
        String name=customer.optString("name","Customer ledger");
        LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(dp(12),dp(8),dp(12),dp(8));
        String[] labels={"Opening balance","Total invoices","Payments received","Outstanding receivable"};
        String[] keys={"opening_balance","invoiced","paid","receivable"};
        for(int i=0;i<labels.length;i++){
            LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);
            TextView left=new TextView(this);left.setText(labels[i]);left.setTextColor(MUTED);left.setTextSize(11);
            TextView right=new TextView(this);right.setText(moneyForDialog(summary.optDouble(keys[i])));right.setTextColor(NAVY);right.setTypeface(Typeface.DEFAULT,Typeface.BOLD);right.setTextSize(12);right.setGravity(Gravity.RIGHT);
            row.addView(left,new LinearLayout.LayoutParams(0,-2,1));row.addView(right,new LinearLayout.LayoutParams(-2,-2));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(8);content.addView(row,lp);
        }
        TextView transactionsTitle=new TextView(this);transactionsTitle.setText("ACCOUNT TRANSACTIONS");transactionsTitle.setTextColor(0xFF9B793E);transactionsTitle.setTextSize(9);transactionsTitle.setTypeface(Typeface.DEFAULT,Typeface.BOLD);transactionsTitle.setPadding(0,dp(9),0,dp(7));content.addView(transactionsTitle);
        JSONArray events=data.optJSONArray("events");
        if(events==null||events.length()==0){
            TextView empty=new TextView(this);empty.setText("No transactions are recorded for this customer yet.");empty.setTextColor(MUTED);empty.setTextSize(11);content.addView(empty);
        }else{
            for(int i=0;i<events.length();i++){
                JSONObject event=events.optJSONObject(i);if(event==null)continue;
                LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);card.setPadding(dp(10),dp(8),dp(10),dp(8));card.setBackground(round(0xFFF5F7F9,10));
                TextView title=new TextView(this);title.setText(event.optString("reference","Transaction")+" · "+event.optString("description",event.optString("kind")));title.setTextColor(NAVY);title.setTextSize(11);title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);card.addView(title);
                TextView detail=new TextView(this);detail.setText(event.optString("date","")+"   Debit "+moneyForDialog(event.optDouble("debit"))+"   Credit "+moneyForDialog(event.optDouble("credit"))+"\nRunning balance: "+moneyForDialog(event.optDouble("running_balance")));detail.setTextColor(MUTED);detail.setTextSize(9);card.addView(detail);
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(6);content.addView(card,lp);
            }
        }
        ScrollView scroll=new ScrollView(this);scroll.addView(content);
        new AlertDialog.Builder(this).setTitle(name+" · Customer ledger").setView(scroll).setPositiveButton("Close",null).show();
    }

    private String moneyForDialog(double value){
        return "PKR "+String.format(java.util.Locale.US,"%,.2f",value);
    }

    private void startNativeLogin(String email){
        if(!authBridgeReady){nativeSignIn.setAuthError("Secure sign-in service is still connecting. Tap refresh and try again.");return;}
        nativeSignIn.setBusy(true,"Sending a one-time code…");
        web.evaluateJavascript("window.PTNativeAuth&&window.PTNativeAuth.startLogin("+quote(email)+");",null);
    }

    private void verifyNativeLogin(String email,String code){
        if(!authBridgeReady){nativeSignIn.setAuthError("Secure sign-in service is unavailable. Please refresh.");return;}
        nativeSignIn.setBusy(true,"Verifying your email…");
        web.evaluateJavascript("window.PTNativeAuth&&window.PTNativeAuth.verifyCode("+quote(email)+","+quote(code)+");",null);
    }

    private void submitNativeApplication(String name,String phone){
        if(!authBridgeReady){nativeSignIn.setAuthError("Secure sign-in service is unavailable. Please refresh.");return;}
        nativeSignIn.setBusy(true,"Submitting your employee access request…");
        web.evaluateJavascript("window.PTNativeAuth&&window.PTNativeAuth.submitApplication("+quote(name)+","+quote(phone)+");",null);
    }

    private void syncNow(){
        if(!AuthVault.hasCredentials(this)){showWebLogin();return;}
        if(nativeWorkspace!=null&&nativeWorkspace.isGamingOnly()){
            SyncWork.schedulePeriodic(this);SyncWork.enqueueNow(this);nativeWorkspace.updateStatus();
            Toast.makeText(this,"Game Only mode is active. Business records are not synced.",Toast.LENGTH_SHORT).show();return;
        }
        // Enqueue even while offline: WorkManager keeps this request pending
        // until Android reports a connected network, then replays the outbox.
        SyncWork.schedulePeriodic(this);
        SyncWork.enqueueNow(this);
        if(!internet()){
            Toast.makeText(this,"Offline mode is active. Your saved records are queued and will sync when internet returns.",Toast.LENGTH_LONG).show();
            if(nativeWorkspace!=null)nativeWorkspace.updateStatus();
            return;
        }
        Toast.makeText(this,"Sync requested. Your pending records are being sent securely.",Toast.LENGTH_SHORT).show();
        if(nativeWorkspace!=null){
            nativeWorkspace.updateStatus();
            nativeWorkspace.postDelayed(()->{if(nativeMode)nativeWorkspace.render(nativeSection);},4000);
            nativeWorkspace.postDelayed(()->{if(nativeMode)nativeWorkspace.render(nativeSection);},12000);
        }
    }

    private void retrySync(){
        if(offlineStore!=null)offlineStore.retryFailed();
        syncNow();
    }

    private void signOutNative(){
        int queued=offlineStore.pendingCount();
        if(queued!=0){
            String message=queued<0
                    ?"PRIME TRADE could not verify the local offline queue. Do not sign out, clear app data or uninstall this app. Contact support before attempting recovery."
                    :"There are "+queued+" unsynced or quarantined record(s) on this phone. Keep this account signed in until they have been safely reconciled. Signing out now could detach local work from this account.";
            new AlertDialog.Builder(this)
                    .setTitle("Protect saved business records")
                    .setMessage(message)
                    .setPositiveButton(queued>0?"Sync now":"Refresh status",(d,w)->syncNow())
                    .setNegativeButton("Stay signed in",null)
                    .show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Sign out on this phone?")
                .setMessage("This removes the cached business snapshot from this device. Records already saved in PRIME TRADE Official and Owner Control will remain there.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Sign out",(d,w)->{
                    stopNativePresenceHeartbeat();
                    stopGameZoneHeartbeat();
                    Runnable finishLocalSignOut=()->postNativeAppPresence("logout",()->postNativePresence("logout",()->{
                        try{offlineStore.clearAccountDataAfterSignOut();}catch(Exception e){Toast.makeText(this,e.getMessage(),Toast.LENGTH_LONG).show();return;}
                        securePrefs.edit().remove("pt_android_app_login_instance")
                                .remove(PREF_NATIVE_SECTION).apply();
                        AuthVault.clear(this);
                        locationVerifiedThisLaunch=false;
                        securePrefs.edit().putBoolean("pt_location_verified_this_launch",false).apply();
                        nativeAttendanceSessionStarted=false;
                        gameZoneSessionStarted=false;
                        gameZoneSessionId=null;
                        lastAuditedGameCode="";
                        authBridgeReady=false;
                        CookieManager.getInstance().removeAllCookies(value->{CookieManager.getInstance().flush();WebStorage.getInstance().deleteAllData();runOnUiThread(this::showWebLogin);});
                    }));
                    if(gameZoneSessionStarted)closeGameZoneSession(finishLocalSignOut);
                    else finishLocalSignOut.run();
                }).show();
    }

    private void updateLockButton(){
        if(lockButton!=null){
            lockButton.setText("🔐 LOCK ON");
            lockButton.setBackground(round(0x335CB08A,12));
        }
        if(nativeWorkspace!=null)nativeWorkspace.setAppLockEnabled(lockEnabled);
    }

    private void engageLock(boolean autoPrompt){
        if(!lockEnabled||locked)return;
        pauseGameZoneSession();
        locked=true;
        locationVerifiedThisLaunch=false;
        if(securePrefs!=null)securePrefs.edit().putBoolean("pt_location_verified_this_launch",false).apply();
        stopNativePresenceHeartbeat();
        stopGameZoneHeartbeat();
        PrimeTradeAds.setGameSectionActive(false);
        if(lockOverlay!=null){
            lockOverlay.setVisibility(View.VISIBLE);
            if(autoPrompt)lockOverlay.postDelayed(()->requestAuthentication(null),250);
        }
    }

    // Re-lock after the app has stayed outside the foreground for 15 seconds.
    // Authentication system UI is excluded so biometric / device-PIN prompts
    // do not cause a re-lock loop.
    @Override protected void onPause(){
        PrimeNativeChatMedia.stopAudioPlayback();
        PrimeNativeChatVoice.onHostPause(this);
        stopAuthorizationProfileHeartbeat();
        // A Google interstitial temporarily pauses this activity; keep the game gate only for that ad.
        // All ordinary app/background pauses immediately disable ads.
        if (PrimeTradeAds.isFullScreenAdShowing()) pausedForInterstitial=true;
        else {
            pausedForInterstitial=false;
            PrimeTradeAds.setGameSectionActive(false);
        }
        if (nativeWorkspace != null) nativeWorkspace.onHostPause();
        if(!lockPromptInFlight&&!credentialFallbackInFlight&&!locked){
            backgroundedAtElapsed=SystemClock.elapsedRealtime();
            stopNativePresenceHeartbeat();
            if(!pausedForInterstitial&&gameZoneSessionStarted){
                // Capture the active native board before the server pause clears the game code.
                if(!lastAuditedGameCode.isEmpty()){
                    PrimeGameMemoryStore.capture(this,lastAuditedGameCode);
                    PrimeGameMemorySync.enqueue(this);
                }
                pauseGameZoneSession();
            }else stopGameZoneHeartbeat();
        }
        super.onPause();
    }

    @Override protected void onResume(){
        super.onResume();
        PrimeNativeChatMedia.onHostResume(this);
        schedulePeriodicAppUpdateChecks();
        pausedForInterstitial=false;
        if(backgroundedAtElapsed>0L){
            long awayFor=SystemClock.elapsedRealtime()-backgroundedAtElapsed;
            backgroundedAtElapsed=0L;
            if(awayFor>=15_000L&&lockEnabled&&!locked&&!lockPromptInFlight&&!credentialFallbackInFlight){
                engageLock(true);
            }
        }
        if (nativeWorkspace != null && !locked) nativeWorkspace.onHostResume();
        if(nativeMode){
            if(!locked&&nativeWorkspace!=null&&nativeWorkspace.isGamingOnly()){
                trackGameZoneSection(nativeSection);
            }else if(!locked&&locationVerifiedThisLaunch)activateVerifiedNativeSession();
            // Do not re-render NativeWorkspaceView on resume. Re-rendering detaches the
            // Online Arena and loses its in-memory match handle; the Arena now restores
            // unfinished state from the server when it is newly created.
            boolean gameActive = !locked && ("game".equals(nativeSection)
                    || (nativeSection != null && nativeSection.startsWith("game_")));
            PrimeTradeAds.setGameSectionActive(gameActive);
            if(gameActive)PrimeTradeAds.refreshConsentAndPrepare(this);
            if(!locked&&nativeWorkspace!=null){
                nativeWorkspace.refreshAuthorizationProfile(true);
                scheduleAuthorizationProfileHeartbeat();
            }
            checkForAppUpdate(false);
        }
    }

    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);
        setIntent(intent);
        if(intent!=null&&intent.getBooleanExtra("pt_open_update",false))checkForAppUpdate(true);
    }

    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        if(PrimeNativeChatMedia.handleActivityResult(requestCode,resultCode,data))return;
        if(requestCode==PROFILE_PHOTO_REQUEST){
            NativeWorkspaceView.ProfilePhotoCallback callback=pendingProfilePhotoCallback;
            pendingProfilePhotoCallback=null;
            if(callback==null)return;
            if(resultCode!=RESULT_OK||data==null||data.getData()==null){
                callback.complete(null,"Profile photo selection was cancelled.");
                return;
            }
            uploadPickedProfilePhoto(data.getData(),callback);
            return;
        }
        if(requestCode==FINANCIAL_DOCUMENT_REQUEST){
            NativeWorkspaceView.DocumentUploadCallback callback=pendingFinancialDocumentCallback;
            String type=pendingFinancialDocumentType;
            pendingFinancialDocumentCallback=null;pendingFinancialDocumentType="";
            if(callback==null)return;
            if(resultCode!=RESULT_OK||data==null||data.getData()==null){callback.complete(0,"Document selection was cancelled. Choose the original receipt / supplier bill to continue.");return;}
            uploadPickedFinancialDocument(data.getData(),type,callback);
            return;
        }
        if(requestCode==DEVICE_CREDENTIAL_REQUEST){
            credentialFallbackInFlight=false;
            if(resultCode==RESULT_OK)completeAuthentication();
            else{
                lockPromptInFlight=false;
                if(locked)Toast.makeText(this,"Screen-lock verification was not completed.",Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void schedulePeriodicAppUpdateChecks(){
        Constraints constraints=new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build();
        PeriodicWorkRequest request=new PeriodicWorkRequest.Builder(
                AppUpdateCheckWorker.class,1,TimeUnit.HOURS,15,TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build();
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
                "prime_trade_signed_update_check",ExistingPeriodicWorkPolicy.KEEP,request);
    }

    private void requestAppUpdateNotificationPermissionIfNeeded(){
        if(Build.VERSION.SDK_INT<33)return;
        if(checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED)return;
        SharedPreferences prefs=getSharedPreferences("pt_app_update_state",MODE_PRIVATE);
        if(prefs.getBoolean("notification_permission_requested",false))return;
        prefs.edit().putBoolean("notification_permission_requested",true).apply();
        requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},
                UPDATE_NOTIFICATION_PERMISSION_REQUEST);
    }

    private void checkForAppUpdate(boolean force){
        if(BuildConfig.PT_PLAY_STORE_DISTRIBUTION){
            if(nativeWorkspace!=null)nativeWorkspace.setAppUpdateInfo(
                    "Google Play edition updates are delivered by Google Play. Tap Check Update to open the official store listing.",
                    "", "Enable automatic updates in Google Play to receive future releases without downloading APK files.", false, false);
            if(force)openGooglePlayListing();
            return;
        }
        if(appUpdateCheckRunning){
            if(force&&!appUpdateCheckForce)appUpdateForceCheckPending=true;
            return;
        }
        appUpdateCheckRunning=true;
        appUpdateCheckForce=force;
        AppUpdateManager.check(this,force,(info,error)->{
            appUpdateCheckRunning=false;
            appUpdateCheckForce=false;
            latestAppUpdate=info;
            String status=info==null
                    ?(error==null?"Update status unavailable.":error)
                    :info.status;
            String version=info==null?"":info.versionName;
            String notes=info==null?"":info.releaseNotes;
            boolean available=info!=null&&info.available;
            boolean mandatory=info!=null&&info.mandatory;
            if(available)PrimeTradeUpdateNotifications.show(this,info);
            if(available){
                status=mandatory
                        ? "PRIME TRADE "+version+" is mandatory. Update the app before continuing."
                        : "PRIME TRADE "+version+" is ready. Open the official GitHub release page to review and download the update.";
                if(nativeWorkspace!=null)nativeWorkspace.setAppUpdateInfo(status,version,notes,true,mandatory);
                if(force&&!mandatory)Toast.makeText(this,status,Toast.LENGTH_LONG).show();
            }else{
                if(nativeWorkspace!=null)nativeWorkspace.setAppUpdateInfo(status,version,notes,false,false);
                if(force)Toast.makeText(this,status,Toast.LENGTH_LONG).show();
            }
            if(appUpdateForceCheckPending){
                appUpdateForceCheckPending=false;
                checkForAppUpdate(true);
            }
        });
    }

    private void downloadAndInstallAppUpdate(){
        if(BuildConfig.PT_PLAY_STORE_DISTRIBUTION){
            openGooglePlayListing();
            return;
        }
        if(latestAppUpdate==null||!latestAppUpdate.available){
            checkForAppUpdate(true);
            Toast.makeText(this,"Check for the latest official PRIME TRADE release first.",Toast.LENGTH_LONG).show();
            return;
        }
        if(!internet()){
            Toast.makeText(this,"Connect to the internet to open the official update page.",Toast.LENGTH_LONG).show();
            return;
        }
        try{
            Uri releaseUri=Uri.parse(latestAppUpdate.releaseUrl);
            if(!"https".equalsIgnoreCase(releaseUri.getScheme())
                    ||!"github.com".equalsIgnoreCase(releaseUri.getHost())
                    ||!releaseUri.getPath().startsWith("/mughalmirza446/prime-trade-app/releases/tag/")){
                throw new IllegalStateException("The update link is not the official PRIME TRADE GitHub release.");
            }
            Intent browser=new Intent(Intent.ACTION_VIEW,releaseUri);
            browser.addCategory(Intent.CATEGORY_BROWSABLE);
            startActivity(browser);
            Toast.makeText(this,"Official release page opened. Download the PRIME TRADE APK and confirm installation in Android.",Toast.LENGTH_LONG).show();
        }catch(Exception error){
            Toast.makeText(this,"The official PRIME TRADE release page could not be opened.",Toast.LENGTH_LONG).show();
        }
    }

    private void openGooglePlayListing(){
        try{
            Uri marketUri=Uri.parse("market://details?id="+getPackageName());
            startActivity(new Intent(Intent.ACTION_VIEW,marketUri));
        }catch(Exception marketError){
            try{
                Uri webUri=Uri.parse("https://play.google.com/store/apps/details?id="+getPackageName());
                startActivity(new Intent(Intent.ACTION_VIEW,webUri));
            }catch(Exception webError){
                Toast.makeText(this,"Google Play Store could not be opened on this device.",Toast.LENGTH_LONG).show();
            }
        }
    }

    private void reload(){
        if(nativeMode){syncNow();return;}
        if(internet()){
            if(nativeSignIn!=null)nativeSignIn.setStatus("Refreshing secure sign-in service…",false);
            authBridgeReady=false;
            web.setVisibility(View.VISIBLE);
            web.loadUrl(BRIDGE_URL);
        }else if(nativeSignIn!=null){
            nativeSignIn.setAuthError("Please reconnect to the internet. Your saved offline records remain on this phone.");
        }
    }

    private boolean internet(){
        try{
            ConnectivityManager c=(ConnectivityManager)getSystemService(Context.CONNECTIVITY_SERVICE);
            Network n=c==null?null:c.getActiveNetwork();
            NetworkCapabilities x=n==null?null:c.getNetworkCapabilities(n);
            // Do not report "online" for captive portals or uncertain connectivity.
            return x!=null
                    && x.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    && x.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        }catch(Exception e){
            // Fail closed: a connectivity-check error must never be treated as internet access.
            return false;
        }
    }

    private GradientDrawable round(int color,int radius){
        GradientDrawable g=new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        return g;
    }

    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}

    private String quote(String s){
        return JSONObject.quote(s==null?"":s);
    }

    private void cacheStaffProfile(JSONObject response){
        if(response==null||offlineStore==null)return;
        JSONObject incoming=response.optJSONObject("profile");
        if(incoming!=null&&incoming.optString("avatar_url","").trim().isEmpty()){
            JSONObject cached=offlineStore.readCache("staff_profile");
            JSONObject previous=cached==null?null:cached.optJSONObject("profile");
            String incomingId=incoming.optString("user_id","");
            String previousId=previous==null?"":previous.optString("user_id","");
            String url=previous==null?"":previous.optString("avatar_url","").trim();
            if(url.startsWith("https://")&&!incomingId.isEmpty()&&incomingId.equals(previousId)){
                try{incoming.put("avatar_url",url);}catch(Exception ignored){}
            }
        }
        offlineStore.saveCache("staff_profile",response);
    }

    private void openPendingGameZone(JSONObject data){
        try{
            JSONObject payload=data==null?new JSONObject():data;
            JSONObject profile=payload.optJSONObject("profile");
            if(profile==null)profile=new JSONObject();
            boolean gameAllowed=payload.optBoolean("game_access",profile.optBoolean("game_access",false));
            boolean gameBlocked=payload.optBoolean("game_access_blocked",profile.optBoolean("game_access_blocked",false));
            if(!gameAllowed||gameBlocked){
                Toast.makeText(this,"Game Zone is not available for this account. Ask the Owner to restore access.",Toast.LENGTH_LONG).show();
                return;
            }
            String sessionKey=payload.optString("session_key","");
            String cookie=CookieManager.getInstance().getCookie(URL);
            if(sessionKey.length()<12||sessionKey.length()>256||cookie==null||cookie.length()<8)
                throw new IllegalStateException("The verified sign-in session could not be saved securely. Sign in again.");
            AuthVault.save(this,sessionKey,cookie);
            CookieManager.getInstance().flush();
            beginAndroidAppLoginSession();
            JSONObject profileCache=new JSONObject();
            profileCache.put("profile",profile);
            cacheStaffProfile(profileCache);
            nativeMode=true;
            nativeSection="game";
            locationVerifiedThisLaunch=false;
            securePrefs.edit().putBoolean("pt_location_verified_this_launch",false).apply();
            nativeAttendanceSessionStarted=false;
            gameZoneSessionStarted=false;
            gameZoneSessionId=null;
            lastAuditedGameCode="";
            showNativeWorkspace();
            Toast.makeText(this,"Game Zone is ready. Employee and business access remain with the Owner.",Toast.LENGTH_LONG).show();
        }catch(Exception error){
            Toast.makeText(this,error.getMessage()==null?"Could not open Game Zone. Please sign in again.":error.getMessage(),Toast.LENGTH_LONG).show();
            android.util.Log.w("PRIME TRADE","Pending account Game Zone sign-in could not be saved.",error);
        }
    }

    private class Bridge{
        void handleMessage(String raw){
            try{
                JSONObject message=new JSONObject(raw);
                String action=message.optString("action","");
                String value=message.optString("value","");
                if("authenticated".equals(action))onAuthenticated(value);
                else if("bootstrap".equals(action))onBootstrapData(value);
                else if("section".equals(action))onSectionChanged(value);
                else if("blocked".equals(action))onNavigationBlocked(value);
                else if("login_started".equals(action))runOnUiThread(()->nativeSignIn.onCodeSent());
                else if("auth_error".equals(action))runOnUiThread(()->nativeSignIn.setAuthError(value));
                else if("auth_pending".equals(action))onNativePending(value);
                else if("application_submitted".equals(action))onNativeApplicationSubmitted(value);
                else if("auth_success".equals(action))onNativeAuthSuccess(value);
                else if("location_verified".equals(action))runOnUiThread(()->finishAuthenticationAfterLocationCheck());
                else if("location_error".equals(action))runOnUiThread(()->failBiometricLocationVerification(value));
                else android.util.Log.w("PRIME TRADE","Ignored an unknown native bridge action.");
            }catch(Exception e){android.util.Log.w("PRIME TRADE","Rejected an invalid native bridge message.",e);}
        }
        private void onNativePending(String json){
            try{JSONObject data=new JSONObject(json);runOnUiThread(()->nativeSignIn.onPendingAccess(data));}
            catch(Exception e){runOnUiThread(()->nativeSignIn.setAuthError("The employee approval response could not be read."));}
        }
        private void onNativeApplicationSubmitted(String json){
            try{JSONObject data=new JSONObject(json);runOnUiThread(()->nativeSignIn.onApplicationSubmitted(data));}
            catch(Exception e){runOnUiThread(()->nativeSignIn.setAuthError("The application was submitted, but its response could not be read."));}
        }
        private void onNativeAuthSuccess(String json){
            try{
                JSONObject data=new JSONObject(json);
                String sessionKey=data.optString("session_key","");
                boolean gameOnly=data.optBoolean("game_only",false);
                if(gameOnly&&sessionKey.isEmpty())
                    sessionKey="pt_game_zone_"+UUID.randomUUID().toString().replace("-","");
                if(sessionKey.length()<12||sessionKey.length()>256||sessionKey.contains("\r")||sessionKey.contains("\n"))
                    throw new IllegalStateException("The secure Android session key is invalid.");
                String cookie=CookieManager.getInstance().getCookie(URL);
                if(cookie==null||cookie.length()<8||cookie.length()>4096||cookie.contains("\r")||cookie.contains("\n"))
                    throw new IllegalStateException("The signed-in Official session is missing or invalid.");
                AuthVault.save(MainActivity.this,sessionKey,cookie);
                // Game Zone Player is timestamp-only and never needs a GPS verification point.
                locationVerifiedThisLaunch=!gameOnly;
                securePrefs.edit().putBoolean("pt_location_verified_this_launch",!gameOnly).apply();
                nativeAttendanceSessionStarted=false;
                JSONObject profileCache=new JSONObject();
                profileCache.put("profile",data.optJSONObject("profile"));
                profileCache.put("user",data.optJSONObject("user"));
                offlineStore.saveCache("profile",profileCache);
                JSONObject staffCache=new JSONObject();
                staffCache.put("profile",data.optJSONObject("staff"));
                cacheStaffProfile(staffCache);
                CookieManager.getInstance().flush();
                runOnUiThread(()->{
                    Toast.makeText(MainActivity.this,"Secure native sign-in successful.",Toast.LENGTH_SHORT).show();
                    showNativeWorkspace(); // Starts attendance and business sync only after the verified location flag is set.
                });
            }catch(Exception e){
                android.util.Log.e("PRIME TRADE","Native sign-in could not be saved",e);
                runOnUiThread(()->nativeSignIn.setAuthError("Could not securely save this sign-in on the phone. Please retry."));
            }
        }
        private void onAuthenticated(String sessionKey){
            if(sessionKey==null||sessionKey.length()<12||sessionKey.length()>256||sessionKey.contains("\r")||sessionKey.contains("\n"))return;
            runOnUiThread(()->{
                try{
                    String cookie=CookieManager.getInstance().getCookie(URL);
                    if(cookie==null||cookie.length()<8)throw new IllegalStateException("The signed-in browser session is missing.");
                    AuthVault.save(MainActivity.this,sessionKey,cookie);
                    CookieManager.getInstance().flush();
                    SyncWork.schedulePeriodic(MainActivity.this);
                    showNativeWorkspace();
                }catch(Exception e){
                    Toast.makeText(MainActivity.this,"Could not securely save this sign-in on the phone.",Toast.LENGTH_LONG).show();
                }
            });
        }
    private void onBootstrapData(String json){
            if(json==null||json.length()>8_000_000)return;
            try{
                JSONObject data=new JSONObject(json);
                JSONObject staffProfile=data.optJSONObject("staff");
                boolean gameOnly=staffProfile!=null&&"game_only".equalsIgnoreCase(staffProfile.optString("role",""));
                JSONObject records=data.optJSONObject("data");
                if(records!=null&&!gameOnly){
                    String[] names={"customers","products","invoices","expenses","stock"};
                    for(String name:names){JSONObject payload=new JSONObject();payload.put("rows",records.optJSONArray(name)==null?new JSONArray():records.optJSONArray(name));offlineStore.saveCache(name,payload);}
                    JSONObject paymentPayload=new JSONObject();paymentPayload.put("rows",records.optJSONArray("payments")==null?new JSONArray():records.optJSONArray("payments"));paymentPayload.put("outstandingInvoices",records.optJSONArray("dueInvoices")==null?new JSONArray():records.optJSONArray("dueInvoices"));offlineStore.saveCache("payments",paymentPayload);
                    if(records.optJSONObject("summary")!=null)offlineStore.saveCache("summary",records.optJSONObject("summary"));
                }
                JSONObject profile=new JSONObject();profile.put("profile",data.optJSONObject("profile"));profile.put("user",data.optJSONObject("user"));offlineStore.saveCache("profile",profile);
                JSONObject staff=new JSONObject();staff.put("profile",data.optJSONObject("staff"));cacheStaffProfile(staff);
            }catch(Exception e){android.util.Log.w("PRIME TRADE","Offline first snapshot could not be saved",e);}
        }
        private void onSectionChanged(String section){
            runOnUiThread(()->select("dashboard".equals(section)?0:"invoices".equals(section)?1:"products".equals(section)||"warehouse".equals(section)?2:3));
        }
        private void onNavigationBlocked(String section){
            runOnUiThread(()->Toast.makeText(MainActivity.this,
                "Owner permission required for "+("stock".equals(section)?"Products / Warehouse":section)+".",
                Toast.LENGTH_LONG).show());
        }
    }

    private static class Item{
        final LinearLayout cell;
        final TextView icon,label;
        Item(LinearLayout c,TextView i,TextView l){cell=c;icon=i;label=l;}
    }

    @Override protected void onSaveInstanceState(Bundle b){
        b.putString(STATE_NATIVE_SECTION, nativeSection);
        if(securePrefs!=null&&isRestorableNativeSection(nativeSection))
            securePrefs.edit().putString(PREF_NATIVE_SECTION, nativeSection).apply();
        if(web!=null)web.saveState(b);
        super.onSaveInstanceState(b);
    }

    @Override protected void onDestroy(){
        stopNativePresenceHeartbeat();
        if(webBridgeRecoveryRunnable!=null)webRecoveryHandler.removeCallbacks(webBridgeRecoveryRunnable);
        if(web!=null){
            web.stopLoading();
            web.setWebChromeClient(null);
            web.setWebViewClient(null);
            web.destroy();
            web=null;
        }
        super.onDestroy();
    }
}