package com.primetrade.official;

import android.app.Dialog;
import android.app.AlertDialog;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.GeolocationPermissions;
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
import androidx.fragment.app.FragmentActivity;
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
import java.util.concurrent.Executor;
import org.json.JSONArray;
import org.json.JSONObject;

public class MainActivity extends FragmentActivity {
    private static final String URL="https://prime-trade-v14.hatchable.site/";
    private static final String BRIDGE_URL="https://prime-trade-v14.hatchable.site/native-auth-bridge.html";
    private static final String HOST="prime-trade-v14.hatchable.site";
    private static final int NAVY=0xFF0B1F34, GOLD=0xFFD9B36D, BG=0xFFF4F6F8, MUTED=0xFF748494;
    private static final String PREFS="prime_trade_secure_settings";
    private static final String PREF_BIOMETRIC_LOCK="biometric_app_lock";
    private static final int DEVICE_CREDENTIAL_REQUEST=4301;
    
    private WebView web;
    private TextView offline, lockButton;
    private FrameLayout appFrame;
    private View lockOverlay;
    private final List<Item> nav=new ArrayList<>();
    private SharedPreferences securePrefs;
    private boolean lockEnabled=false, locked=false, lockPromptInFlight=false, credentialFallbackInFlight=false, uiReady=false;
    private Boolean pendingLockSetting=null;
    private OfflineStore offlineStore;
    private NativeWorkspaceView nativeWorkspace;
    private NativeSignInView nativeSignIn;
    private View bottomNavView;
    private boolean authBridgeReady=false;
    private final Handler presenceHandler=new Handler(Looper.getMainLooper());
    private Runnable presenceHeartbeat;
    private boolean nativeMode=false;
    private String nativeSection="dashboard";
    private boolean syncObserverReady=false;
    private long backgroundedAtElapsed=0L;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getOnBackPressedDispatcher().addCallback(this,new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                if(locked){
                    Toast.makeText(MainActivity.this,"Verify to unlock PRIME TRADE.",Toast.LENGTH_SHORT).show();
                    return;
                }
                if(nativeMode){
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
        offlineStore=new OfflineStore(this);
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
        root.addView(header(),new LinearLayout.LayoutParams(-1,dp(70)));

        ProgressBar progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setProgressTintList(ColorStateList.valueOf(GOLD));
        root.addView(progress,new LinearLayout.LayoutParams(-1,dp(2)));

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
                customerId->openNativeCustomerLedger(customerId));
        nativeWorkspace.setVisibility(View.GONE);
        appFrame.addView(nativeWorkspace,new FrameLayout.LayoutParams(-1,-1));

        nativeSignIn=new NativeSignInView(this,new NativeSignInView.Listener(){
            @Override public void startLogin(String email){startNativeLogin(email);}
            @Override public void verifyCode(String email,String code){verifyNativeLogin(email,code);}
            @Override public void submitApplication(String name,String phone){submitNativeApplication(name,phone);}
            @Override public void changeEmail(){if(internet()&&!authBridgeReady){web.setVisibility(View.VISIBLE);web.loadUrl(BRIDGE_URL);}}
        });
        appFrame.addView(nativeSignIn,new FrameLayout.LayoutParams(-1,-1));

        lockOverlay=buildLockOverlay();
        lockOverlay.setVisibility(View.GONE);
        appFrame.addView(lockOverlay,new FrameLayout.LayoutParams(-1,-1));

        root.addView(appFrame,new LinearLayout.LayoutParams(-1,0,1));
        bottomNavView=bottomNav();
        root.addView(bottomNavView,new LinearLayout.LayoutParams(-1,dp(70)));
        setContentView(root);
        uiReady=true;

        if(AuthVault.hasCredentials(this)){
            showNativeWorkspace();
        }else{
            showWebLogin();
        }

        if(lockEnabled){
            locked=true;
            lockOverlay.setVisibility(View.VISIBLE);
            lockOverlay.postDelayed(()->requestAuthentication(null),350);
        }
        updateLockButton();
    }

    private View header(){
        LinearLayout row=new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(13),dp(5),dp(12),dp(5));
        row.setBackgroundColor(NAVY);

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
        android.graphics.drawable.GradientDrawable navBg=round(Color.WHITE,16);
        navBg.setStroke(dp(1),0xFFE9DFC9);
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

    private void installSecureWebBridge(){
        // WebMessageListener restricts the native bridge to the exact Official origin.
        // Only the main frame is allowed to send session/bootstrap messages.
        if(!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)
                || !WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)){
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
                        if(!isMainFrame||sourceOrigin==null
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
        constBridgeScript(trustedOrigins);
    }

    private void constBridgeScript(java.util.Set<String> trustedOrigins){
        String script="(function(){"+
                "if(window.top!==window)return;"+
                "var p=window.PTNativePort;"+
                "if(!p||typeof p.postMessage!=='function')return;"+
                "function send(action,value){try{p.postMessage(JSON.stringify({action:action,value:value}));}catch(e){}}"+
                "window.PTNativeNav=Object.freeze({"+
                "onAuthenticated:function(v){send('authenticated',String(v||''));},"+
                "onBootstrapData:function(v){send('bootstrap',String(v||'{}'));},"+
                "onSectionChanged:function(v){send('section',String(v||''));},"+
                "onNavigationBlocked:function(v){send('blocked',String(v||''));}"+
                "});"+
                "})();";
        WebViewCompat.addDocumentStartJavaScript(web,script,trustedOrigins);
    }

    private void setupWeb(ProgressBar progress){
        WebSettings s=web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setGeolocationEnabled(false);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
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
        s.setUserAgentString(s.getUserAgentString()+" PRIME-TRADE-Android/1.1.8");
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
        installSecureWebBridge();
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest req){
                Uri u=req.getUrl();
                if(!"https".equalsIgnoreCase(u.getScheme()))return true;
                if(HOST.equalsIgnoreCase(u.getHost())&&"/native-auth-bridge.html".equals(u.getPath()))return false;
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
                authBridgeReady=true;
                CookieManager.getInstance().flush();
                if(nativeSignIn!=null)nativeSignIn.onBridgeReady();
            }
            @Override public void onReceivedError(WebView v,WebResourceRequest req,WebResourceError err){
                if(req.isForMainFrame()&&offline!=null)offline.setVisibility(View.VISIBLE);
            }
        });
        web.setWebChromeClient(new WebChromeClient(){
            @Override public void onGeolocationPermissionsShowPrompt(String origin,GeolocationPermissions.Callback callback){
                // Location is intentionally not requested by the mobile APK.
                // This keeps customer/employee device location private and avoids declaring sensitive GPS permissions.
                callback.invoke(origin,false,false);
            }
            @Override public void onProgressChanged(WebView v,int p){
                progress.setProgress(p);
                progress.setVisibility(p>=100?View.GONE:View.VISIBLE);
            }
        });
    }

    private void mobileBlueprint(){
        String css="html,body{max-width:100%!important;overflow-x:hidden!important;background:#F4F6F8!important}.sidebar,.topbar,#mobileMenu{display:none!important}.shell{display:block!important;grid-template-columns:1fr!important;min-height:0!important;width:100%!important}.main{display:block!important;min-width:0!important;width:100%!important;margin:0!important;padding:0!important;max-width:none!important}.content{width:100%!important;max-width:none!important;padding:15px 12px 26px!important;margin:0!important}.section{min-width:0!important}.welcome{gap:8px!important;margin-bottom:13px!important}.welcome h2{font-size:19px!important;line-height:1.25!important}.welcome p{font-size:11px!important}.stats{display:grid!important;grid-template-columns:repeat(2,minmax(0,1fr))!important;gap:9px!important;margin-bottom:13px!important}.stat{min-width:0!important;padding:13px!important;border-radius:13px!important}.stat-value{font-size:19px!important;margin:10px 0 4px!important;overflow-wrap:anywhere!important}.dashboard-grid{display:grid!important;grid-template-columns:1fr!important;gap:11px!important}.panel{border-radius:14px!important}.panel-head,.panel-body{padding:13px!important}.workspace-launcher{padding:12px!important;border-radius:14px!important}.workspace-shortcuts{display:grid!important;grid-template-columns:repeat(2,minmax(0,1fr))!important;gap:8px!important}.shortcut-card{min-height:64px!important;padding:8px!important}#pt-native-quick-actions{margin:2px 0 14px!important}#pt-native-quick-actions .pt-quick-heading{font-size:13px;font-weight:800;color:#0B1F34;margin:0 0 8px 2px}#pt-native-quick-actions .pt-quick-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:8px}#pt-native-quick-actions button{min-height:58px;border:1px solid #e0e7ed;border-radius:12px;background:#eaf0f5;color:#0B1F34;font-weight:700;font-size:12px;text-align:left;padding:10px;display:flex;align-items:center;gap:9px;box-shadow:0 3px 10px #0b1f340c}#pt-native-quick-actions button:active{transform:scale(.97)}#pt-native-quick-actions .pt-quick-icon{width:30px;height:30px;border-radius:9px;background:#fff;color:#B88C48;display:grid;place-items:center;font-size:17px;flex:0 0 30px}input,select,textarea,button{max-width:100%}table{min-width:620px!important}.table-wrap{max-width:100%!important;overflow-x:auto!important;-webkit-overflow-scrolling:touch!important}.toolbar{align-items:flex-start!important;gap:10px!important;flex-wrap:wrap!important}.toolbar .search{min-width:0!important;width:100%!important}@media(max-width:360px){.content{padding-left:9px!important;padding-right:9px!important}.stat{padding:10px!important}.stat-value{font-size:17px!important}}";
        String js="(function(){try{var id='pt-native-mobile-blueprint',old=document.getElementById(id);if(old)old.remove();var st=document.createElement('style');st.id=id;st.textContent="+quote(css)+";document.head.appendChild(st);var hidePtBranding=function(){try{Array.prototype.slice.call(document.querySelectorAll('a,button,[role=\"button\"],div,span')).forEach(function(el){var t=(el.innerText||el.textContent||'').replace(/\\s+/g,' ').trim();if(/^(Build|Built) on Hatchable$/i.test(t)){var host=el;for(var k=0;k<3&&host.parentElement;k++){var p=host.parentElement;if(getComputedStyle(p).position==='fixed'){host=p;break;}}host.style.setProperty('display','none','important');}});}catch(e){}};hidePtBranding();if(!window.__ptBadgeObserver){window.__ptBadgeObserver=new MutationObserver(hidePtBranding);window.__ptBadgeObserver.observe(document.documentElement,{childList:true,subtree:true});}var g=document.getElementById('googleButton');if(g)g.style.display='none';var f=document.getElementById('loginForm');if(f&&!document.getElementById('pt-native-email-note')){var n=document.createElement('p');n.id='pt-native-email-note';n.textContent='Android sign-in: use your verified email and the one-time code sent to your inbox.';n.style.cssText='font-size:11px;color:#526a72;text-align:center;margin:10px 0 0';f.parentNode.insertBefore(n,f.nextSibling);}var d=document.getElementById('section-dashboard');if(d&&!document.getElementById('pt-native-quick-actions')){var q=document.createElement('section');q.id='pt-native-quick-actions';q.innerHTML='<div class=\\\"pt-quick-heading\\\">Quick actions</div><div class=\\\"pt-quick-grid\\\"><button type=\\\"button\\\" data-pt-section=\\\"invoices\\\"><span class=\\\"pt-quick-icon\\\">＋</span>New invoice</button><button type=\\\"button\\\" data-pt-section=\\\"payments\\\"><span class=\\\"pt-quick-icon\\\">↗</span>Record payment</button><button type=\\\"button\\\" data-pt-section=\\\"products\\\"><span class=\\\"pt-quick-icon\\\">▦</span>Products</button><button type=\\\"button\\\" data-pt-section=\\\"warehouse\\\"><span class=\\\"pt-quick-icon\\\">⇅</span>Stock IN / OUT</button><button type=\\\"button\\\" data-pt-section=\\\"expenses\\\"><span class=\\\"pt-quick-icon\\\">−</span>Expenses</button><button type=\\\"button\\\" data-pt-section=\\\"reports\\\"><span class=\\\"pt-quick-icon\\\">▤</span>Reports</button></div>';var stats=d.querySelector('.stats');if(stats)stats.insertAdjacentElement('afterend',q);else d.insertBefore(q,d.firstChild);q.querySelectorAll('[data-pt-section]').forEach(function(b){b.addEventListener('click',function(){var section=b.getAttribute('data-pt-section'),x=document.querySelector('#mainNav .nav-item[data-section=\\\"'+section+'\\\"]');if(!x||x.hidden){if(window.PTNativeNav)window.PTNativeNav.onNavigationBlocked(section);return;}x.click();});});}}catch(e){console.warn('PT mobile layout',e);}})();";
        web.evaluateJavascript(js,null);
    }

    private void observeNavigation(){
        web.evaluateJavascript("(function(){if(window.__ptNativeNavReady)return;window.__ptNativeNavReady=true;var notify=function(){var a=document.querySelector('#mainNav .nav-item.active');if(a&&window.PTNativeNav)window.PTNativeNav.onSectionChanged(a.getAttribute('data-section')||'');};var n=document.getElementById('mainNav');if(n)new MutationObserver(notify).observe(n,{subtree:true,attributes:true,attributeFilter:['class']});notify();})();",null);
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
            {"▦","Products & Stock","Catalogue and stock levels","products"},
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
        note.setText("Verify with your enrolled fingerprint or supported face unlock. You can also choose your phone PIN, pattern or password.");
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

    private void completeAuthentication(){
        lockPromptInFlight=false;
        credentialFallbackInFlight=false;
        if(pendingLockSetting!=null){
            lockEnabled=pendingLockSetting;
            securePrefs.edit().putBoolean(PREF_BIOMETRIC_LOCK,lockEnabled).apply();
            Toast.makeText(this,lockEnabled?"PRIME TRADE app lock is ON.":"PRIME TRADE app lock is OFF.",Toast.LENGTH_SHORT).show();
        }
        pendingLockSetting=null;
        locked=false;
        if(lockOverlay!=null)lockOverlay.setVisibility(View.GONE);
        updateLockButton();
    }

    private void showNativeWorkspace(){
        nativeMode=true;
        if(web!=null)web.setVisibility(View.GONE);
        if(nativeSignIn!=null)nativeSignIn.setVisibility(View.GONE);
        if(bottomNavView!=null)bottomNavView.setVisibility(View.VISIBLE);
        startNativePresenceHeartbeat();
        if(offline!=null)offline.setVisibility(View.GONE);
        if(nativeWorkspace!=null){
            nativeWorkspace.setVisibility(View.VISIBLE);
            nativeWorkspace.render(nativeSection);
            nativeWorkspace.updateStatus();
        }
        SyncWork.schedulePeriodic(this);
        observeNativeSync();
        SyncWork.enqueueNow(this);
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

    private void showWebLogin(){
        // The user always sees the native Android sign-in screen. A 1x1, non-interactive
        // WebView is retained only as the secure host-auth SDK bridge; no website UI is loaded.
        nativeMode=false;
        if(nativeWorkspace!=null)nativeWorkspace.setVisibility(View.GONE);
        if(offline!=null)offline.setVisibility(View.GONE);
        if(nativeSignIn!=null){nativeSignIn.setVisibility(View.VISIBLE);nativeSignIn.showEmailMode();}
        if(bottomNavView!=null)bottomNavView.setVisibility(View.GONE);
        if(web!=null){
            web.setVisibility(View.VISIBLE);
            if(internet()&&!authBridgeReady)web.loadUrl(BRIDGE_URL);
        }
        if(!internet()&&nativeSignIn!=null)nativeSignIn.setAuthError("Connect to the internet to sign in. Your saved offline data is unchanged.");
    }

    private void startNativePresenceHeartbeat(){
        stopNativePresenceHeartbeat();
        if(!nativeMode||!AuthVault.hasCredentials(this)||!internet())return;
        presenceHeartbeat=new Runnable(){
            @Override public void run(){
                if(!nativeMode||!AuthVault.hasCredentials(MainActivity.this))return;
                postNativePresence("heartbeat",null);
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
                connection=(HttpURLConnection)endpoint.openConnection();
                connection.setRequestMethod("POST");
                connection.setConnectTimeout(10000);
                connection.setReadTimeout(12000);
                connection.setUseCaches(false);
                connection.setDoOutput(true);
                connection.setRequestProperty("Accept","application/json");
                connection.setRequestProperty("Content-Type","application/json; charset=utf-8");
                connection.setRequestProperty("Cookie",credentials.optString("cookie",""));
                connection.setRequestProperty("x-pt-session",credentials.optString("session",""));
                byte[] body=("{\"action\":\""+action+"\",\"session_key\":\""+credentials.optString("session","")+"\"}").getBytes(StandardCharsets.UTF_8);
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

    private void openNativeCustomerLedger(long customerId){
        if(customerId<=0){Toast.makeText(this,"This customer record has no valid ID.",Toast.LENGTH_SHORT).show();return;}
        if(!internet()){Toast.makeText(this,"Connect to the internet to load the complete customer ledger. Offline records remain saved.",Toast.LENGTH_LONG).show();return;}
        JSONObject credentials=AuthVault.read(this);
        if(credentials==null){Toast.makeText(this,"Please sign in again to view the customer ledger.",Toast.LENGTH_LONG).show();return;}
        new Thread(()->{
            HttpURLConnection connection=null;
            try{
                URL endpoint=new URL(URL+"api/customer-ledger?customer_id="+customerId);
                connection=(HttpURLConnection)endpoint.openConnection();
                connection.setRequestMethod("GET");
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(20000);
                connection.setUseCaches(false);
                connection.setRequestProperty("Accept","application/json");
                connection.setRequestProperty("Cookie",credentials.optString("cookie",""));
                connection.setRequestProperty("x-pt-session",credentials.optString("session",""));
                int code=connection.getResponseCode();
                InputStream input=code>=400?connection.getErrorStream():connection.getInputStream();
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                if(input!=null){try(InputStream stream=input){byte[] buffer=new byte[8192];int n;while((n=stream.read(buffer))>=0)bytes.write(buffer,0,n);}}
                String raw=new String(bytes.toByteArray(),StandardCharsets.UTF_8);
                JSONObject data=new JSONObject(raw.isEmpty()?"{}":raw);
                if(code<200||code>=300)throw new IllegalStateException(data.optString("error","Customer ledger request failed ("+code+")."));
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
        if(!AuthVault.hasCredentials(this)){
            showWebLogin();
            return;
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
        if(offlineStore.pendingCount()>0){
            new AlertDialog.Builder(this)
                    .setTitle("Sync pending records first")
                    .setMessage("There are "+offlineStore.pendingCount()+" unsynced record(s) on this phone. Keep this account signed in until they sync. Signing out now could leave them linked to this account.")
                    .setPositiveButton("Sync now",(d,w)->syncNow())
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
                    postNativePresence("logout",()->{
                        try{offlineStore.clearAccountDataAfterSignOut();}catch(Exception e){Toast.makeText(this,e.getMessage(),Toast.LENGTH_LONG).show();return;}
                        AuthVault.clear(this);
                        authBridgeReady=false;
                        CookieManager.getInstance().removeAllCookies(value->{CookieManager.getInstance().flush();WebStorage.getInstance().deleteAllData();runOnUiThread(this::showWebLogin);});
                    });
                }).show();
    }

    private void updateLockButton(){
        if(lockButton==null)return;
        lockButton.setText("🔐 LOCK ON");
        lockButton.setBackground(round(0x335CB08A,12));
    }

    private void engageLock(boolean autoPrompt){
        if(!lockEnabled||locked)return;
        locked=true;
        if(lockOverlay!=null){
            lockOverlay.setVisibility(View.VISIBLE);
            if(autoPrompt)lockOverlay.postDelayed(()->requestAuthentication(null),250);
        }
    }

    // Re-lock after the app has stayed outside the foreground for 15 seconds.
    // Authentication system UI is excluded so biometric / device-PIN prompts
    // do not cause a re-lock loop.
    @Override protected void onPause(){
        if(!lockPromptInFlight&&!credentialFallbackInFlight&&!locked){
            backgroundedAtElapsed=SystemClock.elapsedRealtime();
            stopNativePresenceHeartbeat();
        }
        super.onPause();
    }

    @Override protected void onResume(){
        super.onResume();
        if(backgroundedAtElapsed>0L){
            long awayFor=SystemClock.elapsedRealtime()-backgroundedAtElapsed;
            backgroundedAtElapsed=0L;
            if(awayFor>=15_000L&&lockEnabled&&!locked&&!lockPromptInFlight&&!credentialFallbackInFlight){
                engageLock(true);
            }
        }
        if(nativeMode){
            startNativePresenceHeartbeat();
            if(internet())SyncWork.enqueueNow(this);
            if(nativeWorkspace!=null)nativeWorkspace.render(nativeSection);
        }
    }

    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==DEVICE_CREDENTIAL_REQUEST){
            credentialFallbackInFlight=false;
            if(resultCode==RESULT_OK)completeAuthentication();
            else{
                lockPromptInFlight=false;
                if(locked)Toast.makeText(this,"Screen-lock verification was not completed.",Toast.LENGTH_SHORT).show();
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
            return x!=null&&x.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        }catch(Exception e){return true;}
    }

    private GradientDrawable round(int color,int radius){
        GradientDrawable g=new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        return g;
    }

    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}

    private String quote(String s){
        return "'"+s.replace("\\","\\\\").replace("'","\\'").replace("\n","\\n")+"'";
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
                if(sessionKey.length()<12)throw new IllegalStateException("The secure Android session key is missing.");
                String cookie=CookieManager.getInstance().getCookie(URL);
                if(cookie==null||cookie.length()<8)throw new IllegalStateException("The signed-in Official session is missing.");
                AuthVault.save(MainActivity.this,sessionKey,cookie);
                JSONObject profileCache=new JSONObject();
                profileCache.put("profile",data.optJSONObject("profile"));
                profileCache.put("user",data.optJSONObject("user"));
                offlineStore.saveCache("profile",profileCache);
                JSONObject staffCache=new JSONObject();
                staffCache.put("profile",data.optJSONObject("staff"));
                offlineStore.saveCache("staff_profile",staffCache);
                CookieManager.getInstance().flush();
                SyncWork.schedulePeriodic(MainActivity.this);
                runOnUiThread(()->{
                    Toast.makeText(MainActivity.this,"Secure native sign-in successful.",Toast.LENGTH_SHORT).show();
                    showNativeWorkspace();
                    syncNow();
                });
            }catch(Exception e){
                android.util.Log.e("PRIME TRADE","Native sign-in could not be saved",e);
                runOnUiThread(()->nativeSignIn.setAuthError("Could not securely save this sign-in on the phone. Please retry."));
            }
        }
        private void onAuthenticated(String sessionKey){
            if(sessionKey==null||sessionKey.length()<12||sessionKey.length()>100)return;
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
                JSONObject records=data.optJSONObject("data");
                if(records!=null){
                    String[] names={"customers","products","invoices","expenses","stock"};
                    for(String name:names){JSONObject payload=new JSONObject();payload.put("rows",records.optJSONArray(name)==null?new JSONArray():records.optJSONArray(name));offlineStore.saveCache(name,payload);}
                    JSONObject paymentPayload=new JSONObject();paymentPayload.put("rows",records.optJSONArray("payments")==null?new JSONArray():records.optJSONArray("payments"));paymentPayload.put("outstandingInvoices",records.optJSONArray("dueInvoices")==null?new JSONArray():records.optJSONArray("dueInvoices"));offlineStore.saveCache("payments",paymentPayload);
                    if(records.optJSONObject("summary")!=null)offlineStore.saveCache("summary",records.optJSONObject("summary"));
                }
                JSONObject profile=new JSONObject();profile.put("profile",data.optJSONObject("profile"));profile.put("user",data.optJSONObject("user"));offlineStore.saveCache("profile",profile);
                JSONObject staff=new JSONObject();staff.put("profile",data.optJSONObject("staff"));offlineStore.saveCache("staff_profile",staff);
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
        if(web!=null)web.saveState(b);
        super.onSaveInstanceState(b);
    }

    @Override protected void onDestroy(){
        stopNativePresenceHeartbeat();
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