package com.primetrade.official;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    private static final String URL="https://prime-trade-v14.hatchable.site/";
    private static final String HOST="prime-trade-v14.hatchable.site";
    private static final int NAVY=0xFF0B1F34, GOLD=0xFFD9B36D, BG=0xFFF4F6F8, MUTED=0xFF748494;
    private WebView web;
    private TextView offline;
    private final List<Item> nav=new ArrayList<>();

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(NAVY);
        getWindow().setNavigationBarColor(NAVY);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        LinearLayout root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(BG);
        root.addView(header(),new LinearLayout.LayoutParams(-1,dp(66)));
        ProgressBar progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100); progress.setProgressTintList(ColorStateList.valueOf(GOLD));
        root.addView(progress,new LinearLayout.LayoutParams(-1,dp(2)));
        FrameLayout frame=new FrameLayout(this);
        web=new WebView(this); setupWeb(progress); frame.addView(web,new FrameLayout.LayoutParams(-1,-1));
        offline=new TextView(this); offline.setText("No internet connection\n\nReconnect to open your PRIME TRADE workspace, then tap here to retry. Offline bill entry is not enabled in this test build.");
        offline.setTextColor(NAVY); offline.setTextSize(14); offline.setGravity(Gravity.CENTER); offline.setPadding(dp(26),dp(26),dp(26),dp(26));
        offline.setBackgroundColor(BG); offline.setVisibility(View.GONE); offline.setOnClickListener(v->reload());
        frame.addView(offline,new FrameLayout.LayoutParams(-1,-1));
        root.addView(frame,new LinearLayout.LayoutParams(-1,0,1));
        root.addView(bottomNav(),new LinearLayout.LayoutParams(-1,dp(68)));
        setContentView(root);
        if(state!=null) web.restoreState(state); else web.loadUrl(URL);
    }

    private View header(){
        LinearLayout row=new LinearLayout(this); row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(dp(14),dp(5),dp(14),dp(5)); row.setBackgroundColor(NAVY);
        ImageView logo=new ImageView(this); logo.setImageResource(R.drawable.prime_trade_original_logo); logo.setScaleType(ImageView.ScaleType.FIT_CENTER); logo.setContentDescription("Original PRIME TRADE logo");
        row.addView(logo,new LinearLayout.LayoutParams(dp(48),dp(48)));
        LinearLayout words=new LinearLayout(this); words.setOrientation(LinearLayout.VERTICAL); words.setGravity(Gravity.CENTER_VERTICAL); words.setPadding(dp(10),0,0,0);
        TextView name=new TextView(this); name.setText("PRIME TRADE"); name.setTextColor(Color.WHITE); name.setTextSize(16); name.setTypeface(Typeface.DEFAULT,Typeface.BOLD); words.addView(name);
        TextView sub=new TextView(this); sub.setText("BUSINESS WORKSPACE"); sub.setTextColor(0xFFC2CFDA); sub.setTextSize(9); sub.setLetterSpacing(.13f); words.addView(sub);
        row.addView(words,new LinearLayout.LayoutParams(0,-1,1));
        TextView refresh=new TextView(this); refresh.setText("↻"); refresh.setTextColor(NAVY); refresh.setTextSize(22); refresh.setGravity(Gravity.CENTER); refresh.setBackground(round(GOLD,50)); refresh.setOnClickListener(v->reload());
        row.addView(refresh,new LinearLayout.LayoutParams(dp(40),dp(40))); return row;
    }

    private View bottomNav(){
        LinearLayout bar=new LinearLayout(this); bar.setGravity(Gravity.CENTER); bar.setPadding(dp(7),dp(5),dp(7),dp(5)); bar.setBackgroundColor(Color.WHITE); bar.setElevation(dp(8));
        addNav(bar,"⌂","Home",0); addNav(bar,"▤","Sales",1); addNav(bar,"▦","Stock",2); addNav(bar,"•••","More",3); select(0); return bar;
    }
    private void addNav(LinearLayout bar,String glyph,String text,int index){
        LinearLayout cell=new LinearLayout(this); cell.setOrientation(LinearLayout.VERTICAL); cell.setGravity(Gravity.CENTER); cell.setPadding(dp(3),dp(3),dp(3),dp(3));
        TextView icon=new TextView(this); icon.setText(glyph); icon.setTextSize(index==3?16:21); icon.setGravity(Gravity.CENTER); icon.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        TextView label=new TextView(this); label.setText(text); label.setTextSize(10); label.setGravity(Gravity.CENTER); label.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        cell.addView(icon,new LinearLayout.LayoutParams(-1,dp(27))); cell.addView(label,new LinearLayout.LayoutParams(-1,dp(17)));
        cell.setOnClickListener(v->{if(index==3){more();select(3);}else{go(index==0?"dashboard":index==1?"invoices":"products");select(index);}});
        bar.addView(cell,new LinearLayout.LayoutParams(0,-1,1)); nav.add(new Item(cell,icon,label));
    }
    private void select(int index){for(int i=0;i<nav.size();i++){Item x=nav.get(i);boolean active=i==index;x.icon.setTextColor(active?GOLD:MUTED);x.label.setTextColor(active?NAVY:MUTED);x.cell.setBackground(round(active?0x1AD9B36D:Color.TRANSPARENT,14));}}

    private void setupWeb(ProgressBar progress){
        WebSettings s=web.getSettings(); s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setDatabaseEnabled(true); s.setLoadWithOverviewMode(true); s.setUseWideViewPort(true);
        s.setSupportZoom(false); s.setBuiltInZoomControls(false); s.setDisplayZoomControls(false); s.setAllowFileAccess(false); s.setAllowContentAccess(false); s.setJavaScriptCanOpenWindowsAutomatically(false); s.setSupportMultipleWindows(false); s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setUserAgentString(s.getUserAgentString()+" PRIME-TRADE-Android/1.0"); CookieManager.getInstance().setAcceptCookie(true); CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
        web.addJavascriptInterface(new Bridge(),"PTNativeNav");
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest req){Uri u=req.getUrl();if(!"https".equalsIgnoreCase(u.getScheme()))return true;if(HOST.equalsIgnoreCase(u.getHost()))return false;Toast.makeText(MainActivity.this,"This link is outside the PRIME TRADE workspace.",Toast.LENGTH_SHORT).show();return true;}
            @Override public void onPageStarted(WebView v,String u,android.graphics.Bitmap icon){offline.setVisibility(View.GONE);progress.setVisibility(View.VISIBLE);}
            @Override public void onPageFinished(WebView v,String u){progress.setVisibility(View.GONE);offline.setVisibility(View.GONE);mobileBlueprint();observeNavigation();CookieManager.getInstance().flush();}
            @Override public void onReceivedError(WebView v,WebResourceRequest req,WebResourceError err){if(req.isForMainFrame())offline.setVisibility(View.VISIBLE);}
        });
        web.setWebChromeClient(new WebChromeClient(){@Override public void onProgressChanged(WebView v,int p){progress.setProgress(p);progress.setVisibility(p>=100?View.GONE:View.VISIBLE);}});
    }

    private void mobileBlueprint(){
        String css="html,body{max-width:100%!important;overflow-x:hidden!important;background:#F4F6F8!important}.sidebar,.topbar,#mobileMenu{display:none!important}.shell{display:block!important;grid-template-columns:1fr!important;min-height:0!important;width:100%!important}.main{display:block!important;min-width:0!important;width:100%!important;margin:0!important;padding:0!important;max-width:none!important}.content{width:100%!important;max-width:none!important;padding:15px 12px 26px!important;margin:0!important}.section{min-width:0!important}.welcome{gap:8px!important;margin-bottom:13px!important}.welcome h2{font-size:19px!important;line-height:1.25!important}.welcome p{font-size:11px!important}.stats{display:grid!important;grid-template-columns:repeat(2,minmax(0,1fr))!important;gap:9px!important;margin-bottom:13px!important}.stat{min-width:0!important;padding:13px!important;border-radius:13px!important}.stat-value{font-size:19px!important;margin:10px 0 4px!important;overflow-wrap:anywhere!important}.dashboard-grid{display:grid!important;grid-template-columns:1fr!important;gap:11px!important}.panel{border-radius:14px!important}.panel-head,.panel-body{padding:13px!important}.workspace-launcher{padding:12px!important;border-radius:14px!important}.workspace-shortcuts{display:grid!important;grid-template-columns:repeat(2,minmax(0,1fr))!important;gap:8px!important}.shortcut-card{min-height:64px!important;padding:8px!important}#pt-native-quick-actions{margin:2px 0 14px!important}#pt-native-quick-actions .pt-quick-heading{font-size:13px;font-weight:800;color:#0B1F34;margin:0 0 8px 2px}#pt-native-quick-actions .pt-quick-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:8px}#pt-native-quick-actions button{min-height:58px;border:1px solid #e0e7ed;border-radius:12px;background:#eaf0f5;color:#0B1F34;font-weight:700;font-size:12px;text-align:left;padding:10px;display:flex;align-items:center;gap:9px}#pt-native-quick-actions .pt-quick-icon{width:30px;height:30px;border-radius:9px;background:#fff;color:#D9B36D;display:grid;place-items:center;font-size:17px;flex:0 0 30px}input,select,textarea,button{max-width:100%}table{min-width:620px!important}.table-wrap{max-width:100%!important;overflow-x:auto!important;-webkit-overflow-scrolling:touch!important}@media(max-width:360px){.content{padding-left:9px!important;padding-right:9px!important}.stat{padding:10px!important}.stat-value{font-size:17px!important}}";
        String js="(function(){try{var id='pt-native-mobile-blueprint',old=document.getElementById(id);if(old)old.remove();var st=document.createElement('style');st.id=id;st.textContent="+quote(css)+";document.head.appendChild(st);var g=document.getElementById('googleButton');if(g)g.style.display='none';var f=document.getElementById('loginForm');if(f&&!document.getElementById('pt-native-email-note')){var n=document.createElement('p');n.id='pt-native-email-note';n.textContent='Android sign-in: use your verified email and the one-time code sent to your inbox.';n.style.cssText='font-size:11px;color:#526a72;text-align:center;margin:10px 0 0';f.parentNode.insertBefore(n,f.nextSibling);}var d=document.getElementById('section-dashboard');if(d&&!document.getElementById('pt-native-quick-actions')){var q=document.createElement('section');q.id='pt-native-quick-actions';q.innerHTML='<div class=\"pt-quick-heading\">Quick actions</div><div class=\"pt-quick-grid\"><button type=\"button\" data-pt-section=\"invoices\"><span class=\"pt-quick-icon\">＋</span>New invoice</button><button type=\"button\" data-pt-section=\"payments\"><span class=\"pt-quick-icon\">↗</span>Payment</button><button type=\"button\" data-pt-section=\"products\"><span class=\"pt-quick-icon\">▦</span>Products</button><button type=\"button\" data-pt-section=\"reports\"><span class=\"pt-quick-icon\">▤</span>Reports</button></div>';var stats=d.querySelector('.stats');if(stats)stats.insertAdjacentElement('afterend',q);else d.insertBefore(q,d.firstChild);q.querySelectorAll('[data-pt-section]').forEach(function(b){b.addEventListener('click',function(){var x=document.querySelector('#mainNav .nav-item[data-section=\"'+b.getAttribute('data-pt-section')+'\"]');if(x)x.click();});});}}catch(e){console.warn('PT mobile layout',e);}})();";
        web.evaluateJavascript(js,null);
    }
    private void observeNavigation(){web.evaluateJavascript("(function(){if(window.__ptNativeNavReady)return;window.__ptNativeNavReady=true;var notify=function(){var a=document.querySelector('#mainNav .nav-item.active');if(a&&window.PTNativeNav)window.PTNativeNav.onSectionChanged(a.getAttribute('data-section')||'');};var n=document.getElementById('mainNav');if(n)new MutationObserver(notify).observe(n,{subtree:true,attributes:true,attributeFilter:['class']});notify();})();",null);}
    private void go(String section){web.evaluateJavascript("(function(){var x=document.querySelector('#mainNav .nav-item[data-section=\""+section+"\"]');if(x&&!x.hidden)x.click();})();",null);}
    private void more(){
        Dialog d=new Dialog(this);LinearLayout p=new LinearLayout(this);p.setOrientation(LinearLayout.VERTICAL);p.setPadding(dp(18),dp(18),dp(18),dp(15));p.setBackground(round(Color.WHITE,22));
        TextView title=new TextView(this);title.setText("More PRIME TRADE sections");title.setTextColor(NAVY);title.setTextSize(17);title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);title.setPadding(dp(3),dp(2),0,dp(12));p.addView(title);
        String[][] options={{"Customers","customers"},{"Warehouse","warehouse"},{"Payments","payments"},{"Expenses","expenses"},{"Reports","reports"},{"My Profile / Settings","settings"}};
        for(String[] o:options){TextView b=new TextView(this);b.setText(o[0]+"   ›");b.setTextColor(NAVY);b.setTextSize(14);b.setGravity(Gravity.CENTER_VERTICAL);b.setPadding(dp(12),dp(12),dp(12),dp(12));b.setBackground(round(BG,10));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(45));lp.bottomMargin=dp(6);p.addView(b,lp);b.setOnClickListener(v->{d.dismiss();go(o[1]);select(3);});}
        TextView signout=new TextView(this);signout.setText("Sign out");signout.setTextColor(0xFFA94C46);signout.setTextSize(14);signout.setTypeface(Typeface.DEFAULT,Typeface.BOLD);signout.setPadding(dp(12),dp(12),dp(12),dp(12));p.addView(signout);signout.setOnClickListener(v->{d.dismiss();web.evaluateJavascript("var b=document.getElementById('signOutBtn');if(b)b.click();",null);});
        d.setContentView(p);d.show();if(d.getWindow()!=null){d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);d.getWindow().setGravity(Gravity.BOTTOM);d.getWindow().setLayout(getResources().getDisplayMetrics().widthPixels-dp(20),-2);d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);WindowManager.LayoutParams w=d.getWindow().getAttributes();w.dimAmount=.45f;d.getWindow().setAttributes(w);}
    }
    private void reload(){if(internet()){offline.setVisibility(View.GONE);web.reload();}else{offline.setVisibility(View.VISIBLE);Toast.makeText(this,"Please reconnect to the internet.",Toast.LENGTH_SHORT).show();}}
    private boolean internet(){try{ConnectivityManager c=(ConnectivityManager)getSystemService(Context.CONNECTIVITY_SERVICE);Network n=c==null?null:c.getActiveNetwork();NetworkCapabilities x=n==null?null:c.getNetworkCapabilities(n);return x!=null&&x.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);}catch(Exception e){return true;}}
    private GradientDrawable round(int color,int radius){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));return g;}
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private String quote(String s){return "'"+s.replace("\\","\\\\").replace("'","\\'").replace("\n","\\n")+"'";}
    private class Bridge{@JavascriptInterface public void onSectionChanged(String s){runOnUiThread(()->select("dashboard".equals(s)?0:"invoices".equals(s)?1:"products".equals(s)||"warehouse".equals(s)?2:3));}}
    private static class Item{final LinearLayout cell;final TextView icon,label;Item(LinearLayout c,TextView i,TextView l){cell=c;icon=i;label=l;}}
    @Override public void onBackPressed(){if(web!=null&&web.canGoBack())web.goBack();else super.onBackPressed();}
    @Override protected void onSaveInstanceState(Bundle b){if(web!=null)web.saveState(b);super.onSaveInstanceState(b);}
    @Override protected void onDestroy(){if(web!=null){web.stopLoading();web.setWebChromeClient(null);web.setWebViewClient(null);web.destroy();web=null;}super.onDestroy();}
}
