package com.primetrade.official;

import androidx.activity.OnBackPressedCallback;
import androidx.fragment.app.FragmentActivity;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.http.SslError;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.GeolocationPermissions;
import android.webkit.PermissionRequest;
import android.webkit.SslErrorHandler;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.net.URI;

/**
 * Runs the exact current Official Game Zone frontend inside the Android app.
 * Business screens remain native. No JavaScript-to-native bridge is exposed.
 * Top-level navigation is restricted to the exact production HTTPS origin.
 */
public final class PrimeOfficialGameZoneActivity extends FragmentActivity {
    public static final String EXTRA_OPEN_COMMUNITY = "pt_open_game_zone_community";
    public static final String EXTRA_OPEN_LUDO = "pt_open_game_zone_ludo";
    public static final String EXTRA_OPEN_GAME = "pt_open_game_zone_selected_game";
    private static final String BASE_URL = "https://prime-trade-v14.hatchable.site";
    private static final String GAME_ZONE_URL = BASE_URL + "/games.html";
    private static final String TRUSTED_HOST = "prime-trade-v14.hatchable.site";
    private static final int NAVY = 0xFF0B2335;
    private static final int GOLD = 0xFFE5C17E;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private LinearLayout toolbar;
    private FrameLayout viewport;
    private ProgressBar progress;
    private TextView errorText;
    private WebView webView;
    private View customView;
    private WebChromeClient.CustomViewCallback customViewCallback;
    private boolean openCommunity;
    private boolean openLudo;
    private String openGame = "";
    private boolean communityOpenRequested;
    private boolean ludoOpenRequested;
    private boolean gameOpenRequested;
    private boolean destroyed;

    public static boolean isTrustedGameZoneUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.length() > 4096) return false;
        try {
            URI uri = new URI(rawUrl);
            String scheme = uri.getScheme();
            String host = uri.getHost();
            int port = uri.getPort();
            return "https".equalsIgnoreCase(scheme)
                    && TRUSTED_HOST.equalsIgnoreCase(host)
                    && (port == -1 || port == 443)
                    && uri.getUserInfo() == null;
        } catch (Exception ignored) {
            return false;
        }
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(NAVY);
        getWindow().setNavigationBarColor(NAVY);
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                if (customView != null) {
                    hideCustomView();
                    return;
                }
                if (webView != null && webView.canGoBack() && isTrustedGameZoneUrl(webView.getUrl())) {
                    webView.goBack();
                    return;
                }
                finish();
            }
        });

        if (!AuthVault.hasCredentials(this)) {
            Toast.makeText(this, "Please sign in to PRIME TRADE before opening Game Zone.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        openCommunity = getIntent().getBooleanExtra(EXTRA_OPEN_COMMUNITY, false);
        openLudo = getIntent().getBooleanExtra(EXTRA_OPEN_LUDO, false);
        openGame = getIntent().getStringExtra(EXTRA_OPEN_GAME);
        if(openGame==null)openGame="";
        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        cookies.flush();

        buildShell();
        buildWebView();
        webView.loadUrl(GAME_ZONE_URL);
    }

    private void buildShell() {
        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackgroundColor(Color.BLACK);

        toolbar = new LinearLayout(this);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(dp(8), 0, dp(8), 0);
        toolbar.setBackgroundColor(NAVY);

        Button back = new Button(this);
        back.setText("‹");
        back.setTextSize(25);
        back.setTextColor(Color.WHITE);
        back.setAllCaps(false);
        back.setMinWidth(dp(42));
        back.setPadding(0, 0, 0, 0);
        back.setBackgroundColor(Color.TRANSPARENT);
        back.setOnClickListener(v -> finish());
        toolbar.addView(back, new LinearLayout.LayoutParams(dp(44), -1));

        TextView heading = new TextView(this);
        heading.setText("PRIME TRADE  ·  OFFICIAL GAME ZONE");
        heading.setTextColor(0xFFFFE8B8);
        heading.setTextSize(10);
        heading.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.addView(heading, new LinearLayout.LayoutParams(0, -1, 1f));

        Button refresh = new Button(this);
        refresh.setText("↻");
        refresh.setTextSize(20);
        refresh.setTextColor(Color.WHITE);
        refresh.setAllCaps(false);
        refresh.setMinWidth(dp(44));
        refresh.setPadding(0, 0, 0, 0);
        refresh.setBackgroundColor(Color.TRANSPARENT);
        refresh.setOnClickListener(v -> {
            if (webView != null) {
                communityOpenRequested = false;
                ludoOpenRequested = false;
                webView.reload();
            }
        });
        toolbar.addView(refresh, new LinearLayout.LayoutParams(dp(44), -1));

        shell.addView(toolbar, new LinearLayout.LayoutParams(-1, dp(48)));

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        if (android.os.Build.VERSION.SDK_INT >= 21) {
            progress.setProgressTintList(android.content.res.ColorStateList.valueOf(GOLD));
        }
        shell.addView(progress, new LinearLayout.LayoutParams(-1, dp(3)));

        viewport = new FrameLayout(this);
        shell.addView(viewport, new LinearLayout.LayoutParams(-1, 0, 1f));

        errorText = new TextView(this);
        errorText.setTextColor(Color.WHITE);
        errorText.setTextSize(13);
        errorText.setGravity(Gravity.CENTER);
        errorText.setPadding(dp(24), dp(24), dp(24), dp(24));
        errorText.setBackgroundColor(NAVY);
        errorText.setVisibility(View.GONE);
        viewport.addView(errorText, new FrameLayout.LayoutParams(-1, -1));

        setContentView(shell);
    }

    @SuppressWarnings("SetJavaScriptEnabled")
    private void buildWebView() {
        webView = new WebView(this);
        webView.setBackgroundColor(Color.BLACK);
        webView.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, false);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(false);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);
        settings.setSupportZoom(false);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setSupportMultipleWindows(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setMediaPlaybackRequiresUserGesture(true);
        if (android.os.Build.VERSION.SDK_INT >= 26) settings.setSafeBrowsingEnabled(true);
        settings.setUserAgentString(settings.getUserAgentString() + " PRIME-TRADE-Android-GameZone/1");

        webView.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return blockUntrustedNavigation(request.getUrl().toString());
            }

            @Override public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return blockUntrustedNavigation(url);
            }

            private boolean blockUntrustedNavigation(String url) {
                if (isTrustedGameZoneUrl(url)) return false;
                Toast.makeText(PrimeOfficialGameZoneActivity.this,
                        "External navigation is blocked inside PRIME TRADE Game Zone.",
                        Toast.LENGTH_SHORT).show();
                return true;
            }

            @Override public void onPageStarted(WebView view, String url, Bitmap favicon) {
                if (!isTrustedGameZoneUrl(url)) {
                    view.stopLoading();
                    showError("The Game Zone redirected outside the approved PRIME TRADE address. Navigation was blocked.");
                    return;
                }
                errorText.setVisibility(View.GONE);
                progress.setVisibility(View.VISIBLE);
                progress.setProgress(5);
            }

            @Override public void onPageFinished(WebView view, String url) {
                if (!isTrustedGameZoneUrl(url)) {
                    showError("The page is outside the approved PRIME TRADE address.");
                    return;
                }
                progress.setVisibility(View.GONE);
                if (openCommunity && !communityOpenRequested) requestCommunityPanel(8);
                else if (openLudo && !ludoOpenRequested) requestLudoArena(8);
                else if (!openGame.isEmpty() && !gameOpenRequested) requestSelectedGame(8);
            }

            @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) {
                    progress.setVisibility(View.GONE);
                    showError("The Official Game Zone could not load. Check your internet connection and tap refresh.");
                }
            }

            @Override public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
                handler.cancel();
                progress.setVisibility(View.GONE);
                showError("The secure PRIME TRADE connection could not be verified. Game Zone has been stopped.");
            }

            @Override public boolean onRenderProcessGone(WebView view, android.webkit.RenderProcessGoneDetail detail) {
                progress.setVisibility(View.GONE);
                showError("The Android WebView process stopped. Close this page and reopen the Official Game Zone.");
                return true;
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView view, int value) {
                if (progress != null) {
                    progress.setProgress(Math.max(0, Math.min(100, value)));
                    progress.setVisibility(value >= 100 ? View.GONE : View.VISIBLE);
                }
            }

            @Override public void onShowCustomView(View view, CustomViewCallback callback) {
                if (customView != null) {
                    callback.onCustomViewHidden();
                    return;
                }
                customView = view;
                customViewCallback = callback;
                toolbar.setVisibility(View.GONE);
                progress.setVisibility(View.GONE);
                viewport.addView(view, new FrameLayout.LayoutParams(-1, -1));
                getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
            }

            @Override public void onHideCustomView() {
                hideCustomView();
            }

            @Override public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback callback) {
                callback.invoke(origin, false, false);
            }

            @Override public void onPermissionRequest(PermissionRequest request) {
                request.deny();
            }

            @Override public boolean onCreateWindow(WebView view, boolean dialog, boolean userGesture, android.os.Message resultMsg) {
                return false;
            }
        });

        viewport.addView(webView, new FrameLayout.LayoutParams(-1, -1));
    }

    private void requestCommunityPanel(int attemptsRemaining) {
        if (destroyed || webView == null || communityOpenRequested || attemptsRemaining <= 0) return;
        final String script = "(function(){"
                + "if(!window.PTGameHub||typeof window.PTGameHub.ready!=='function')return false;"
                + "window.PTGameHub.ready().then(function(){"
                + "var b=document.querySelector('[data-gzh-panel=\"community\"]')"
                + "||document.querySelector('[data-ptx-open=\"community\"]');"
                + "if(b)b.click();"
                + "});return true;"
                + "})()";
        webView.evaluateJavascript(script, value -> {
            if (destroyed) return;
            if ("true".equals(value)) {
                communityOpenRequested = true;
            } else {
                mainHandler.postDelayed(() -> requestCommunityPanel(attemptsRemaining - 1), 450L);
            }
        });
    }

    private void requestLudoArena(int attemptsRemaining) {
        if (destroyed || webView == null || ludoOpenRequested || attemptsRemaining <= 0) return;
        final String script = "(function(){"
                + "var b=document.querySelector('[data-game=\\\"ludo\\\"]');"
                + "if(!b)return false;b.click();return true;"
                + "})()";
        webView.evaluateJavascript(script, value -> {
            if (destroyed) return;
            if ("true".equals(value)) {
                ludoOpenRequested = true;
            } else {
                mainHandler.postDelayed(() -> requestLudoArena(attemptsRemaining - 1), 450L);
            }
        });
    }

    private boolean isAllowedGameCode(String code) {
        switch(code){
            case "block": case "sort": case "merge": case "word": case "sudoku":
            case "memory": case "snake": case "chess": case "tetris": case "connect":
            case "checkers": case "reflex": case "tictactoe": case "mines":
            case "lights": case "snooker": case "racing": case "ludo":
                return true;
            default:
                return false;
        }
    }

    private void requestSelectedGame(int attemptsRemaining) {
        if(destroyed||webView==null||gameOpenRequested||attemptsRemaining<=0)return;
        if(!isAllowedGameCode(openGame)){
            showError("The selected Game Zone game is not in the approved game list.");
            return;
        }
        final String script="(function(){"
                +"var b=document.querySelector('[data-game=\\\""+openGame+"\\\"]');"
                +"if(!b)return false;b.click();return true;"
                +"})()";
        webView.evaluateJavascript(script,value->{
            if(destroyed)return;
            if("true".equals(value)){
                gameOpenRequested=true;
            }else{
                mainHandler.postDelayed(()->requestSelectedGame(attemptsRemaining-1),450L);
            }
        });
    }

    private void showError(String message) {
        if (errorText == null) return;
        errorText.setText(message + "\n\nUse the refresh button to try again.");
        errorText.setVisibility(View.VISIBLE);
        errorText.bringToFront();
    }

    private void hideCustomView() {
        if (customView == null) return;
        viewport.removeView(customView);
        customView = null;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        toolbar.setVisibility(View.VISIBLE);
        WebChromeClient.CustomViewCallback callback = customViewCallback;
        customViewCallback = null;
        if (callback != null) callback.onCustomViewHidden();
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override protected void onResume() {
        super.onResume();
        if (webView != null) webView.onResume();
    }

    @Override protected void onPause() {
        if (webView != null) webView.onPause();
        super.onPause();
    }

    @Override protected void onDestroy() {
        destroyed = true;
        mainHandler.removeCallbacksAndMessages(null);
        if (customView != null) hideCustomView();
        if (webView != null) {
            viewport.removeView(webView);
            webView.stopLoading();
            webView.setWebChromeClient(null);
            webView.setWebViewClient(null);
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
