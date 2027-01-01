package com.primetrade.official;

// 1.5.1: User-facing identity is the permanent, role-neutral PRIME TRADE App ID.

import android.app.AlertDialog;
import android.content.Context;
import android.net.Uri;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.pdf.PdfDocument;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;
import android.os.CancellationSignal;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintDocumentInfo;
import android.print.PrintManager;
import android.print.PageRange;
import android.graphics.Typeface;
import android.text.InputType;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.fragment.app.FragmentActivity;
import androidx.core.content.FileProvider;

import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.codescanner.GmsBarcodeScanner;
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions;
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning;
import com.google.android.gms.common.ConnectionResult;
import com.google.android.gms.common.GoogleApiAvailability;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.common.moduleinstall.InstallStatusListener;
import com.google.android.gms.common.moduleinstall.ModuleInstall;
import com.google.android.gms.common.moduleinstall.ModuleInstallClient;
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest;
import com.google.android.gms.common.moduleinstall.ModuleInstallStatusUpdate;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FileInputStream;
import java.io.OutputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import java.nio.charset.StandardCharsets;
import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class NativeWorkspaceView extends LinearLayout {
    public interface LedgerAction { void open(long customerId); }
    public interface RemoteCallback { void complete(JSONObject data,String error); }
    public interface RemoteAction { void request(String path,String method,JSONObject body,RemoteCallback callback); }
    public interface DocumentUploadCallback { void complete(long documentId,String error); }
    public interface DocumentUploadAction { void upload(String documentType,DocumentUploadCallback callback); }
    public interface ProfilePhotoCallback { void complete(String avatarUrl,String error); }
    public interface ProfilePhotoAction { void choose(ProfilePhotoCallback callback); }
    public interface SectionChangeAction { void changed(String section); }
    private static final int NAVY=0xFF0C263A, GOLD=0xFFD7B477, BG=0xFFF0F4F6, MUTED=0xFF687D8A;
    private final FragmentActivity activity;
    private final OfflineStore store;
    private final Runnable syncAction;
    private final Runnable retryAction;
    private final Runnable onlineAction;
    private final Runnable signOutAction;
    private final LedgerAction ledgerAction;
    private final RemoteAction remoteAction;
    private final java.util.Map<String,JSONObject> sectionAnalyticsCache=new java.util.HashMap<>();
    private final DocumentUploadAction documentUploadAction;
    private final ProfilePhotoAction profilePhotoAction;
    private final SectionChangeAction sectionChangeAction;
    private final TextView status;
    private final LinearLayout statusCard;
    private SmartIconView lockControl;
    private SmartIconView alertsControl;
    private final Runnable appLockAction;
    private final Runnable checkAppUpdateAction;
    private final Runnable installAppUpdateAction;
    private String appUpdateStatus = "Connect to the internet to check for updates.";
    private String latestAppVersion = "";
    private String appUpdateNotes = "";
    private boolean appUpdateAvailable = false;
    private boolean appUpdateMandatory = false;
    // POS Tax is the canonical setting; legacy aliases are read only for older installations.
    private boolean posTaxEnabled=true;
    private double posTaxAmount=1.0;
    private final LinearLayout body;
    private final LinearLayout appBar;
    private final LinearLayout bottomNav;
    private final Handler messengerBadgeHandler=new Handler(Looper.getMainLooper());
    private TextView messengerUnreadBadge;
    private boolean messengerBadgeLoading=false;
    private final Runnable messengerBadgePoll=new Runnable(){
        @Override public void run(){
            if(!isAttachedToWindow())return;
            refreshMessengerUnreadBadge();
            messengerBadgeHandler.postDelayed(this,30_000L);
        }
    };
    private String section="dashboard";
    private String reportFrom="";
    private String reportTo="";
    private String recordFilterFrom="";
    private String recordFilterTo="";
    private String recordFilterState="All records";
    private String invoiceFilterFrom="";
    private String invoiceFilterTo="";
    private String invoiceFilterState="All statuses";
    private boolean profileRefreshRequested=false;
    private boolean dashboardProfileRefreshRequested=false;
    private boolean authorizationProfileRefreshInFlight=false;
    private long lastAuthorizationProfileRefreshAt=0L;
    private final java.util.ArrayList<Runnable> authorizationRefreshCallbacks=new java.util.ArrayList<>();

    private static final class InvoiceLineInput {
        final LinearLayout card,quantityShortcuts;
        final Spinner product,unit;
        final EditText customName,quantity,rate;
        final TextView unitHint;
        InvoiceLineInput(LinearLayout card,Spinner product,Spinner unit,EditText customName,EditText quantity,EditText rate,TextView unitHint,LinearLayout quantityShortcuts){
            this.card=card;this.product=product;this.unit=unit;this.customName=customName;this.quantity=quantity;this.rate=rate;
            this.unitHint=unitHint;this.quantityShortcuts=quantityShortcuts;
        }
    }

    /**
     * Consistent, resolution-independent vector icon used throughout the native Android UI.
     * Drawn locally with Canvas so the interface does not depend on emoji fonts or network assets.
     */
    private static final class SmartIconView extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private String icon;
        private int tint,background;

        SmartIconView(Context context,String icon,int tint,int background){
            super(context);
            this.icon=icon;
            this.tint=tint;
            this.background=background;
            setFocusable(true);
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        }

        void setIcon(String value){icon=value;invalidate();}
        void setTint(int value){tint=value;invalidate();}
        void setTileBackground(int value){background=value;invalidate();}

        private void stroke(){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.75f);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);paint.setColor(tint);}
        private void fill(){paint.setStyle(Paint.Style.FILL);paint.setColor(tint);}
        private void line(Canvas c,float x1,float y1,float x2,float y2){c.drawLine(x1,y1,x2,y2,paint);}
        private void circle(Canvas c,float x,float y,float r){c.drawCircle(x,y,r,paint);}
        private void path(Canvas c,float... points){
            Path p=new Path();p.moveTo(points[0],points[1]);
            for(int i=2;i+1<points.length;i+=2)p.lineTo(points[i],points[i+1]);
            c.drawPath(p,paint);
        }

        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            float scale=Math.min(getWidth(),getHeight())/24f;
            if(scale<=0)return;
            canvas.save();
            canvas.translate((getWidth()-24f*scale)/2f,(getHeight()-24f*scale)/2f);
            canvas.scale(scale,scale);
            if(background!=Color.TRANSPARENT){
                paint.setStyle(Paint.Style.FILL);paint.setColor(background);
                canvas.drawRoundRect(0.5f,0.5f,23.5f,23.5f,6.5f,6.5f,paint);
            }
            stroke();
            switch(icon){
                case "menu":
                    line(canvas,5,7,19,7);line(canvas,5,12,19,12);line(canvas,5,17,19,17);break;
                case "bell":
                case "notification": {
                    Path p=new Path();p.moveTo(5,17);p.cubicTo(7,15,6.5f,12,7,9.5f);
                    p.cubicTo(8,4.5f,16,4.5f,17,9.5f);p.cubicTo(17.5f,12,17,15,19,17);
                    canvas.drawPath(p,paint);line(canvas,5,17,19,17);line(canvas,9.5f,20,14.5f,20);
                    fill();circle(canvas,12,3.6f,0.8f);break;
                }
                case "lock":
                case "unlock": {
                    canvas.drawRoundRect(5,10,19,21,2,2,paint);
                    Path p=new Path();
                    if("unlock".equals(icon)){p.moveTo(8,10);p.lineTo(8,8);p.cubicTo(8,3.5f,15,2.5f,17,6);}
                    else {p.moveTo(8,10);p.lineTo(8,7.5f);p.cubicTo(8,2.5f,16,2.5f,16,7.5f);p.lineTo(16,10);}
                    canvas.drawPath(p,paint);circle(canvas,12,15,0.8f);line(canvas,12,16,12,18);break;
                }
                case "arrow-left":
                    line(canvas,19,12,5,12);path(canvas,12,5,5,12,12,19);break;
                case "home":
                    path(canvas,3,11,12,4,21,11);path(canvas,6,10,6,20,18,20,18,10);
                    line(canvas,10,20,10,14);line(canvas,10,14,14,14);line(canvas,14,14,14,20);break;
                case "customer":
                case "profile":
                    circle(canvas,12,8,3.2f);
                    {Path p=new Path();p.moveTo(4.5f,20);p.cubicTo(5,14.5f,19,14.5f,19.5f,20);canvas.drawPath(p,paint);}break;
                case "product":
                    path(canvas,3,8,12,3,21,8,12,13,3,8);
                    path(canvas,3,8,3,17,12,22,21,17,21,8);
                    line(canvas,12,13,12,22);line(canvas,7.5f,5.5f,16.5f,10.5f);break;
                case "warehouse":
                    path(canvas,2.5f,10,12,3.5f,21.5f,10);
                    path(canvas,5,9,5,21,19,21,19,9);
                    line(canvas,9,21,9,14);line(canvas,9,14,15,14);line(canvas,15,14,15,21);
                    line(canvas,7.5f,11.5f,7.5f,12);line(canvas,16.5f,11.5f,16.5f,12);break;
                case "memo":
                    canvas.drawRoundRect(5,2.5f,19,21.5f,2,2,paint);
                    line(canvas,8,8,16,8);line(canvas,8,12,16,12);line(canvas,8,16,14,16);
                    line(canvas,8,5,10,5);break;
                case "payment":
                    circle(canvas,12,12,9);
                    paint.setStyle(Paint.Style.FILL);paint.setTypeface(Typeface.create("sans-serif-medium",Typeface.BOLD));
                    paint.setTextAlign(Paint.Align.CENTER);paint.setTextSize(12);canvas.drawText("₹",12,16.2f,paint);
                    paint.setTypeface(Typeface.DEFAULT);break;
                case "expense":
                    circle(canvas,12,12,9);line(canvas,7,12,17,12);
                    line(canvas,12,7,12,17);break;
                case "sync": {
                    RectF r=new RectF(4,4,20,20);
                    canvas.drawArc(r,205,145,false,paint);
                    path(canvas,4.2f,5,4,10,9,9);
                    canvas.drawArc(r,25,145,false,paint);
                    path(canvas,19.8f,19,20,14,15,15);break;
                }
                case "report":
                    line(canvas,4,20,20,20);line(canvas,4,20,4,4);
                    canvas.drawRoundRect(7,12,10,19,1,1,paint);
                    canvas.drawRoundRect(12,8,15,19,1,1,paint);
                    canvas.drawRoundRect(17,5,20,19,1,1,paint);break;
                case "supplier":
                    canvas.drawRoundRect(3,7,15,17,1,1,paint);
                    path(canvas,15,10,18,10,21,14,21,17,15,17);
                    circle(canvas,7,18,1.8f);circle(canvas,18,18,1.8f);
                    line(canvas,5,10,11,10);break;
                case "game":
                    canvas.drawRoundRect(3,7,21,18,4,4,paint);
                    circle(canvas,8,12,1.2f);circle(canvas,8,15,1.2f);
                    line(canvas,8,10,8,17);line(canvas,5,13.5f,11,13.5f);
                    fill();circle(canvas,16,11,1.1f);circle(canvas,18.5f,14,1.1f);
                    stroke();break;
                case "settings":
                    circle(canvas,12,12,3.2f);
                    for(int i=0;i<8;i++){
                        double a=Math.PI*i/4;
                        float x1=12+(float)Math.cos(a)*6.3f,y1=12+(float)Math.sin(a)*6.3f;
                        float x2=12+(float)Math.cos(a)*9f,y2=12+(float)Math.sin(a)*9f;
                        line(canvas,x1,y1,x2,y2);
                    }
                    circle(canvas,12,12,7.1f);break;
                case "chart":
                    line(canvas,4,19,20,19);line(canvas,4,19,4,5);
                    path(canvas,6,15,10,11,13,13,19,6);break;
                default:
                    circle(canvas,12,12,8);circle(canvas,12,12,2);break;
            }
            canvas.restore();
        }
    }

    /** Seven-day cached invoice chart; it intentionally labels its data as a local snapshot. */
    private static final class SalesTrendView extends View {
        private final String[] labels;
        private final double[] values;
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float density;

        SalesTrendView(Context context,String[] labels,double[] values){
            super(context);this.labels=labels.clone();this.values=values.clone();
            this.density=context.getResources().getDisplayMetrics().density;
            setContentDescription("Seven day cached invoice sales trend in Pakistani rupees.");
        }
        private float d(float value){return value*density;}

        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            float width=getWidth(),height=getHeight();
            float left=d(8),right=width-d(8),top=d(17),bottom=height-d(27);
            float chartHeight=Math.max(d(30),bottom-top);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(d(1));paint.setColor(0xFFE8EDF3);
            for(int i=0;i<3;i++){
                float y=top+chartHeight*i/2f;canvas.drawLine(left,y,right,y,paint);
            }
            double max=0;for(double v:values)if(Double.isFinite(v)&&v>max)max=v;
            int count=Math.max(1,values.length);
            float slot=(right-left)/count;
            if(max<=0){
                paint.setStyle(Paint.Style.FILL);paint.setColor(0xFF8795A4);
                paint.setTextSize(d(10));paint.setTextAlign(Paint.Align.CENTER);
                canvas.drawText("No cached invoice sales in this period",width/2f,(top+bottom)/2f,paint);
            }
            for(int i=0;i<values.length;i++){
                float cx=left+slot*(i+.5f);
                if(max>0&&Double.isFinite(values[i])&&values[i]>0){
                    float barHeight=(float)(values[i]/max)*(chartHeight-d(5));
                    float barWidth=Math.min(d(22),slot*d(.52f));
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(i==values.length-1?0xFFD0A45D:0xFF3D75B8);
                    canvas.drawRoundRect(cx-barWidth/2f,bottom-barHeight,cx+barWidth/2f,bottom,d(4),d(4),paint);
                }
                paint.setStyle(Paint.Style.FILL);paint.setColor(0xFF748494);
                paint.setTextSize(d(9));paint.setTextAlign(Paint.Align.CENTER);
                String label=i<labels.length?labels[i]:"";
                canvas.drawText(label,cx,height-d(8),paint);
            }
        }
    }


    public NativeWorkspaceView(FragmentActivity activity, OfflineStore store, Runnable syncAction,
                               Runnable retryAction, Runnable onlineAction, Runnable signOutAction,
                               LedgerAction ledgerAction, RemoteAction remoteAction, DocumentUploadAction documentUploadAction,
                               ProfilePhotoAction profilePhotoAction, Runnable appLockAction,
                               Runnable checkAppUpdateAction, Runnable installAppUpdateAction,
                               SectionChangeAction sectionChangeAction) {
        super(activity);
        this.activity=activity;
        applyPreferredDirection();
        this.store=store;
        this.syncAction=syncAction;
        this.retryAction=retryAction;
        this.onlineAction=onlineAction;
        this.signOutAction=signOutAction;
        this.ledgerAction=ledgerAction;
        this.remoteAction=remoteAction;
        this.documentUploadAction=documentUploadAction;
        this.profilePhotoAction=profilePhotoAction;
        this.appLockAction=appLockAction;
        this.checkAppUpdateAction=checkAppUpdateAction;
        this.installAppUpdateAction=installAppUpdateAction;
        this.sectionChangeAction=sectionChangeAction;
        SharedPreferences workspacePrefs=activity.getSharedPreferences("pt_workspace_settings",Context.MODE_PRIVATE);
        this.posTaxEnabled=workspacePrefs.getBoolean("pos_tax_enabled",workspacePrefs.getBoolean("pus_tax_enabled",true));
        this.posTaxAmount=Math.max(0,workspacePrefs.getFloat("pos_tax_amount",workspacePrefs.getFloat("pus_tax_amount",1.0f)));
        setOrientation(VERTICAL);
        setBackground(PrimeTradeVisuals.createWorkspaceBackdrop(activity));
        setPadding(0,0,0,0);

        // Fixed native brand bar: no website chrome or visible WebView.
        appBar=new LinearLayout(activity);
        appBar.setOrientation(HORIZONTAL);
        appBar.setGravity(Gravity.CENTER_VERTICAL);
        appBar.setPadding(dp(12),dp(7),dp(12),dp(7));
        appBar.setBackground(PrimeGameUi.arcadeSurfaceDrawable(activity,
                0xFF06192D,0xFF0F5964,0x8876D7C8,16,0xFF76D7C8));
        appBar.setElevation(dp(4));
        PrimeGameUi.attachArcadeMotion(appBar);

        SmartIconView menu=new SmartIconView(activity,"menu",Color.WHITE,0x22FFFFFF);
        menu.setContentDescription("Open PRIME TRADE modules");
        appBar.addView(menu,new LinearLayout.LayoutParams(dp(46),dp(46)));
        menu.setOnClickListener(v->showModuleMenu());

        ImageView brandMark=new ImageView(activity);
        brandMark.setImageResource(R.mipmap.ic_launcher);
        brandMark.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        LinearLayout.LayoutParams logoLp=new LinearLayout.LayoutParams(dp(38),dp(38));
        logoLp.leftMargin=dp(5);
        appBar.addView(brandMark,logoLp);

        LinearLayout brandText=new LinearLayout(activity);
        brandText.setOrientation(VERTICAL);
        brandText.setPadding(dp(8),0,0,0);
        TextView brandName=new TextView(activity);
        brandName.setText("PRIME TRADE");
        brandName.setTextColor(Color.WHITE);
        brandName.setTextSize(16);
        brandName.setLetterSpacing(.035f);
        brandName.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
        TextView brandSub=new TextView(activity);
        brandSub.setText("BUSINESS MANAGEMENT  ·  MOBILE");
        brandSub.setTextColor(0xFFD9E7FA);
        brandSub.setTextSize(8);
        brandSub.setLetterSpacing(.09f);
        brandText.addView(brandName);
        brandText.addView(brandSub);
        appBar.addView(brandText,new LinearLayout.LayoutParams(0,-2,1));

        alertsControl=new SmartIconView(activity,"bell",Color.WHITE,0x22FFFFFF);
        alertsControl.setContentDescription("Notifications");
        appBar.addView(alertsControl,new LinearLayout.LayoutParams(dp(46),dp(46)));
        alertsControl.setOnClickListener(v->render("notifications"));

        lockControl=new SmartIconView(activity,"lock",0xFFFFE4A8,0x22FFFFFF);
        lockControl.setContentDescription("Lock PRIME TRADE app");
        LinearLayout.LayoutParams lockLp=new LinearLayout.LayoutParams(dp(46),dp(46));
        lockLp.leftMargin=dp(5);
        appBar.addView(lockControl,lockLp);
        lockControl.setOnClickListener(v->{
            if(this.appLockAction!=null)this.appLockAction.run();
        });

        addView(appBar,new LinearLayout.LayoutParams(-1,dp(62)));

        statusCard=new LinearLayout(activity);
        statusCard.setOrientation(HORIZONTAL);
        statusCard.setGravity(Gravity.CENTER_VERTICAL);
        statusCard.setPadding(dp(12),dp(6),dp(8),dp(6));
        statusCard.setBackground(PrimeGameUi.arcadeSurfaceDrawable(activity,
                0xFFFBFDFE,0xFFECF5F5,0x66A9D4D0,16,0xFF6EBCAC));
        LinearLayout.LayoutParams statusCardLp=new LinearLayout.LayoutParams(-1,-2);
        statusCardLp.setMargins(dp(12),dp(8),dp(12),dp(5));
        statusCard.setElevation(dp(2));
        PrimeGameUi.attachArcadeMotion(statusCard);
        status=new TextView(activity);
        status.setTextColor(0xFF526874);
        status.setTextSize(9);
        status.setMaxLines(3);
        status.setEllipsize(android.text.TextUtils.TruncateAt.END);
        status.setLineSpacing(dp(2),1f);
        status.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        statusCard.addView(status,new LinearLayout.LayoutParams(0,dp(38),1));

        Button refresh=smallButton("↻");
        refresh.setTextSize(17);
        refresh.setContentDescription("Sync now");
        refresh.setOnClickListener(v->syncAction.run());
        LinearLayout.LayoutParams refreshLp=new LinearLayout.LayoutParams(dp(48),dp(48));
        refreshLp.leftMargin=dp(5);
        statusCard.addView(refresh,refreshLp);

        Button retry=smallButton("!");
        retry.setTextSize(15);
        retry.setContentDescription("Retry failed sync");
        retry.setOnClickListener(v->retryAction.run());
        LinearLayout.LayoutParams retryLp=new LinearLayout.LayoutParams(dp(48),dp(48));
        retryLp.leftMargin=dp(5);
        statusCard.addView(retry,retryLp);
        statusCard.setContentDescription("Connection and sync status. Open notifications and sync details.");
        statusCard.setOnClickListener(v->render("sync_center"));
        addView(statusCard,statusCardLp);

        ScrollView scroll=new ScrollView(activity);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        body=new LinearLayout(activity);
        body.setOrientation(VERTICAL);
        body.setPadding(dp(compactUiEnabled()?13:18),dp(compactUiEnabled()?10:14),dp(compactUiEnabled()?13:18),dp(28));
        scroll.addView(body);
        LinearLayout.LayoutParams scrollLp=new LinearLayout.LayoutParams(-1,0,1);
        scrollLp.topMargin=dp(1);
        addView(scroll,scrollLp);

        bottomNav=new LinearLayout(activity);
        bottomNav.setOrientation(HORIZONTAL);
        bottomNav.setGravity(Gravity.CENTER);
        bottomNav.setPadding(dp(8),dp(5),dp(8),dp(5));
        bottomNav.setBackground(PrimeGameUi.arcadeSurfaceDrawable(activity,
                0xFF071B30,0xFF154657,0x88D9B878,20,0xFFD9B878));
        bottomNav.setElevation(dp(8));
        PrimeGameUi.attachArcadeMotion(bottomNav);
        bottomNav.addView(navItem("⌂","Home","dashboard"),new LinearLayout.LayoutParams(0,dp(54),1));
        bottomNav.addView(navItem("🔔","Notifications","notifications"),new LinearLayout.LayoutParams(0,dp(54),1));
        bottomNav.addView(navItem("⚙","Settings","settings"),new LinearLayout.LayoutParams(0,dp(54),1));
        bottomNav.addView(navItem("✉","Messages","chat"),new LinearLayout.LayoutParams(0,dp(54),1));
        addView(bottomNav,new LinearLayout.LayoutParams(-1,dp(66)));

        // Keep the fixed navigation chrome on the same smooth native depth system as every section.
        PrimeGameUi.applyArcadeDepth(appBar);
        PrimeGameUi.applyArcadeDepth(statusCard);
        PrimeGameUi.applyArcadeDepth(bottomNav);
        render("dashboard");
    }

    public void setAppLockEnabled(boolean enabled) {
        if(lockControl==null)return;
        lockControl.setIcon(enabled?"lock":"unlock");
        lockControl.setContentDescription(enabled?"Lock PRIME TRADE app":"App lock is disabled");
    }

    public void setAppUpdateInfo(String statusText, String latestVersion, String releaseNotes, boolean available) {
        setAppUpdateInfo(statusText,latestVersion,releaseNotes,available,false);
    }

    public void setAppUpdateInfo(String statusText, String latestVersion, String releaseNotes,
                                 boolean available, boolean mandatory) {
        appUpdateStatus = statusText == null ? "Update status unavailable." : statusText;
        latestAppVersion = latestVersion == null ? "" : latestVersion;
        appUpdateNotes = releaseNotes == null ? "" : releaseNotes;
        appUpdateAvailable = available;
        appUpdateMandatory = available && mandatory;
        if(available&&isGamingOnly())PrimeGameActivityLog.recordAppUpdateIfNew(activity,latestAppVersion);
        if(appUpdateMandatory){
            render("update_required");
            return;
        }
        if("update_required".equals(section)){
            render(isGamingOnly()?"game":"dashboard");
            return;
        }
        if ("dashboard".equals(section) || "settings".equals(section)
                || "game_settings".equals(section) || "game_notifications".equals(section)) render(section);
    }

    public void showGameZoneBlocked(String reason){
        try{
            section="game";
            appBar.setVisibility(View.GONE);
            bottomNav.setVisibility(View.GONE);
            statusCard.setVisibility(View.GONE);
            body.removeAllViews();
            heading("Game Zone access paused","The Owner has paused Game Zone for this account. Business modules remain controlled separately.");
            empty(reason==null||reason.trim().isEmpty()
                    ?"Contact your PRIME TRADE Owner to request restoration. Temporary pauses expire automatically; you can check access again below."
                    :reason.trim()+"\n\nTemporary pauses expire automatically. Check access again after the pause ends, or contact your PRIME TRADE Owner.");
            Button checkAccess=primaryButton("↻  Check Game Zone access");
            checkAccess.setOnClickListener(v->{
                checkAccess.setEnabled(false);
                remoteAction.request("/api/staff/profile","GET",null,(data,error)->{
                    if(error!=null||data==null){
                        checkAccess.setEnabled(true);
                        Toast.makeText(activity,error==null?"Could not check Game Zone access. Connect and retry.":error,Toast.LENGTH_LONG).show();
                        return;
                    }
                    JSONObject profile=data.optJSONObject("profile");
                    boolean allowed=data.optBoolean("game_access",profile!=null&&profile.optBoolean("game_access",false));
                    boolean blocked=data.optBoolean("game_access_blocked",profile!=null&&profile.optBoolean("game_access_blocked",false));
                    if(allowed&&!blocked&&profile!=null){
                        store.saveCache("staff_profile",data);
                        Toast.makeText(activity,"Game Zone access is active again.",Toast.LENGTH_SHORT).show();
                        render("game");
                    }else{
                        String detail=data.optString("game_access_reason",
                                profile==null?"The Owner has not restored Game Zone access yet."
                                :profile.optString("game_access_reason","The Owner has not restored Game Zone access yet."));
                        String until=data.optString("game_access_blocked_until",
                                profile==null?"":profile.optString("game_access_blocked_until",""));
                        if(!until.isEmpty())detail+="\nTemporary pause ends: "+until;
                        checkAccess.setEnabled(true);
                        showGameZoneBlocked(detail);
                    }
                });
            });
            body.addView(checkAccess,new LinearLayout.LayoutParams(-1,dp(48)));
            LinearLayout.LayoutParams signOutLp=new LinearLayout.LayoutParams(-1,dp(48));
            signOutLp.topMargin=dp(9);
            Button signOut=actionButton("Sign out");
            signOut.setOnClickListener(v->signOutAction.run());
            body.addView(signOut,signOutLp);
        }catch(RuntimeException error){
            android.util.Log.e("PRIME TRADE","Could not show Game Zone access block message.",error);
        }
    }

    public void render(String nextSection) {
        String requestedSection=nextSection==null?"dashboard":nextSection;
        if(isGamingOnly()&&!isGameSection(requestedSection)){
            if("notifications".equals(requestedSection))requestedSection="game_notifications";
            else if("settings".equals(requestedSection))requestedSection="game_settings";
            else if("files".equals(requestedSection))requestedSection="game_files";
            else if("chat".equals(requestedSection)&&canOpenSection("chat"))requestedSection="chat";
            else requestedSection="game";
        }
        // A trusted, checksum-verified release can lock every account, including Game Zone-only.
        // The update screen is native and does not depend on business-module permissions.
        if(appUpdateMandatory && appUpdateAvailable)requestedSection="update_required";
        boolean protectedOnlineMatch=hasProtectedOnlineMatch();
        if (!"update_required".equals(requestedSection)
                && PrimeFriendlyArenaView.shouldBlockArenaNavigation(section, requestedSection, protectedOnlineMatch)) {
            Toast.makeText(activity,
                    "LIVE MATCH PROTECTED · Finish or explicitly cancel the match before changing screens.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        if (!"update_required".equals(requestedSection)
                && PrimeFriendlyArenaView.shouldReuseArenaView(section, requestedSection, protectedOnlineMatch)) {
            updateStatus();
            updateNavigation();
            return;
        }
        section=requestedSection;
        boolean gameMode=isGameSection(requestedSection)||"update_required".equals(requestedSection);
        appBar.setVisibility(gameMode?View.GONE:View.VISIBLE);
        bottomNav.setVisibility(gameMode?View.GONE:View.VISIBLE);
        statusCard.setVisibility(!gameMode&&isOwner()?View.VISIBLE:View.GONE);
        if(alertsControl!=null)alertsControl.setVisibility(!gameMode&&canSeeBusinessNotifications()?View.VISIBLE:View.GONE);
        int bodyHorizontal=gameMode?8:(compactUiEnabled()?13:18);
        body.setPadding(dp(bodyHorizontal),dp(gameMode?5:(compactUiEnabled()?10:14)),
                dp(bodyHorizontal),dp(gameMode?7:28));
        try {
            if(!"profile".equals(requestedSection))profileRefreshRequested=false;
            if(!"dashboard".equals(requestedSection))dashboardProfileRefreshRequested=false;
            if(sectionChangeAction!=null)sectionChangeAction.changed(section);
            body.removeAllViews();
            updateStatus();
            updateNavigation();
            if("update_required".equals(section)){
                renderMandatoryUpdate();
                return;
            }
            if(!canOpenSection(section)){
                heading("This section is not enabled","Your PRIME TRADE Owner controls access to every business area.");
                empty("No records or details are available here until the Owner grants the matching permission.");
                return;
            }
            String required=requiredModule(section);
            if(required!=null&&!allowed(required)){
                heading("This section is not enabled","Your PRIME TRADE Owner controls access to each business module.");
                empty("Your account does not currently have permission for "+required+". The server will continue to enforce the same access rule when online.");
                return;
            }
            if (gameMode) addGameConnectivityBanner();
            switch(section) {
                case "invoices": renderInvoices(); break;
                case "customers": renderCustomers(); break;
                case "suppliers": renderSuppliers(); break;
                case "products": renderProducts(); break;
                case "smart_inventory": renderSmartInventory(); break;
                case "payments": renderList("payments","Payments","customer_name","amount",()->addPayment()); break;
                case "expenses": renderList("expenses","Expenses","title","amount",()->addExpense()); break;
                case "warehouse": renderWarehouse(); break;
                case "reports": renderReports(); break;
                case "chat": renderChat(); break;
                case "rank-requests": renderRankRequests(); break;
                case "profile": renderProfile(); break;
                case "settings": renderSettings(); break;
                case "notifications": renderNotifications(); break;
                case "sync_center": renderSyncCenter(); break;
                case "game": renderGameZone(); break;
                case "game_coach": renderGameZone(); PrimeNativeGameCoach.open(activity,remoteAction); break;
                case "game_notifications": renderGameNotifications(); break;
                case "game_online": renderGameOnline(); break;
                case "game_friends": renderGameFriendsChat(); break;
                case "game_ludo": renderLudoArena(); break;
                case "game_store": renderGameStore(); break;
                case "game_tournaments": renderNativeTournamentCenter(); break;
                case "game_analytics": renderNativeGameAnalytics(); break;
                case "game_training": renderNexusTrainingCircuit(); break;
                case "game_files": renderGameFiles(); break;
                case "game_settings": renderGameSettings(); break;
                case "game_snake": renderPrimeSnake(); break;
                case "game_block": renderBlockPuzzle(); break;
                case "game_sort": renderSortPuzzle(); break;
                case "game_word": renderWordConnect(); break;
                case "game_chess": renderChess(); break;
                case "game_reflex": renderTapRushReflex(); break;
                case "game_merge": renderExpandedGame("merge"); break;
                case "game_memory": renderExpandedGame("memory"); break;
                case "game_sudoku": renderExpandedGame("sudoku"); break;
                case "game_tetris": renderExpandedGame("tetris"); break;
                case "game_connect": renderExpandedGame("connect"); break;
                case "game_checkers": renderExpandedGame("checkers"); break;
                case "game_tictactoe": renderNativeNewGame("tictactoe"); break;
                case "game_mines": renderNativeNewGame("mines"); break;
                case "game_lights": renderNativeNewGame("lights"); break;
                case "game_snooker": renderSportsGame("snooker"); break;
                case "game_racing": renderSportsGame("racing"); break;
                default: renderDashboard();
            }
            if(!gameMode)appendNativeSectionAnalytics(requestedSection);
            // Apply native depth feedback to authorised business controls as well as arcade cards.
            PrimeGameUi.applyArcadeDepth(body);
            PrimeTradeVisuals.applyWorkspaceFinish(body, gameMode);
            animateWorkspaceTransition();
        } catch(RuntimeException error) {
            showRenderFailure(requestedSection,error);
        }
    }

    private String nativeAnalyticsSection(String value){
        if("chat".equals(value))return "";
        if("smart_inventory".equals(value))return "warehouse";
        if("update_required".equals(value)||"profile".equals(value)||"notifications".equals(value)
                ||"sync_center".equals(value)||"game".equals(value)||isGameSection(value))return "";
        switch(value){
            case "dashboard":case "customers":case "suppliers":case "products":
            case "warehouse":case "invoices":case "payments":case "expenses":
            case "reports":case "rank-requests":case "settings":return value;
            default:return "";
        }
    }

    private void appendNativeSectionAnalytics(String nativeSection){
        final String analyticsSection=nativeAnalyticsSection(nativeSection);
        if(analyticsSection.isEmpty()||remoteAction==null)return;
        LinearLayout panel=new LinearLayout(activity);
        panel.setOrientation(VERTICAL);
        panel.setPadding(dp(13),dp(13),dp(13),dp(13));
        panel.setBackground(gradient(0xFFFFFFFF,0xFFF2F8F6,16,0xFFD9E8E2));
        panel.setElevation(dp(3));
        LinearLayout.LayoutParams panelLp=new LinearLayout.LayoutParams(-1,-2);
        panelLp.topMargin=dp(14);panelLp.bottomMargin=dp(14);
        body.addView(panel,panelLp);

        TextView kicker=new TextView(activity);
        kicker.setText("PRIME TRADE · SMART SECTION ANALYTICS");
        kicker.setTextColor(0xFF2A8D7D);kicker.setTextSize(8);kicker.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        panel.addView(kicker,new LinearLayout.LayoutParams(-1,-2));
        TextView title=new TextView(activity);
        title.setText("Performance & percentages");
        title.setTextColor(0xFF183D43);title.setTextSize(16);title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        LinearLayout.LayoutParams titleLp=new LinearLayout.LayoutParams(-1,-2);titleLp.topMargin=dp(3);
        panel.addView(title,titleLp);
        TextView state=new TextView(activity);
        state.setText("Loading verified section aggregates…");state.setTextColor(0xFF728984);state.setTextSize(9);
        LinearLayout.LayoutParams stateLp=new LinearLayout.LayoutParams(-1,-2);stateLp.topMargin=dp(4);
        panel.addView(state,stateLp);

        LinearLayout filters=new LinearLayout(activity);filters.setOrientation(HORIZONTAL);filters.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams filterLp=new LinearLayout.LayoutParams(-1,-2);filterLp.topMargin=dp(10);filterLp.bottomMargin=dp(8);
        panel.addView(filters,filterLp);
        final String[] periods={"today","7d","30d","6m"};
        final String[] labels={"TODAY","7 DAYS","30 DAYS","6 MONTHS"};
        final String[] activePeriod={"30d"};
        LinearLayout kpiGrid=new LinearLayout(activity);kpiGrid.setOrientation(VERTICAL);
        panel.addView(kpiGrid,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout charts=new LinearLayout(activity);charts.setOrientation(VERTICAL);
        LinearLayout.LayoutParams chartsLp=new LinearLayout.LayoutParams(-1,-2);chartsLp.topMargin=dp(7);
        panel.addView(charts,chartsLp);
        TextView note=new TextView(activity);
        note.setTextColor(0xFF788D88);note.setTextSize(8);note.setPadding(0,dp(8),0,0);
        panel.addView(note,new LinearLayout.LayoutParams(-1,-2));

        Runnable[] loadHolder=new Runnable[1];
        for(int i=0;i<periods.length;i++){
            final String period=periods[i];
            Button filter=actionButton(labels[i]);
            filter.setTextSize(8);filter.setAllCaps(false);
            LinearLayout.LayoutParams flp=new LinearLayout.LayoutParams(0,dp(34),1);
            if(i>0)flp.leftMargin=dp(5);
            filters.addView(filter,flp);
            filter.setOnClickListener(v->{
                activePeriod[0]=period;
                for(int j=0;j<filters.getChildCount();j++){
                    View child=filters.getChildAt(j);
                    if(child instanceof Button){
                        Button button=(Button)child;
                        button.setAlpha(j==java.util.Arrays.asList(periods).indexOf(period)?1f:.64f);
                    }
                }
                if(loadHolder[0]!=null)loadHolder[0].run();
            });
        }
        for(int i=0;i<filters.getChildCount();i++)filters.getChildAt(i).setAlpha(i==2?1f:.64f);
        loadHolder[0]=()->{
            String period=activePeriod[0];
            String cacheKey=analyticsSection+"|"+period;
            JSONObject cached=sectionAnalyticsCache.get(cacheKey);
            if(cached!=null){
                renderNativeSectionAnalytics(cached,kpiGrid,charts,note,state);
                return;
            }
            state.setText("Loading "+period+" aggregate measurements…");
            charts.removeAllViews();kpiGrid.removeAllViews();
            remoteAction.request("/api/section-analytics?section="+Uri.encode(analyticsSection)+"&period="+Uri.encode(period),
                    "GET",null,(data,error)->activity.runOnUiThread(()->{
                if(body.indexOfChild(panel)<0)return;
                if(error!=null||data==null||!data.optBoolean("ok",false)){
                    state.setText(error!=null?error:data==null?"Analytics are unavailable.":data.optString("error","Analytics are unavailable."));
                    note.setText("Business records have not been changed.");
                    charts.removeAllViews();kpiGrid.removeAllViews();
                    return;
                }
                sectionAnalyticsCache.put(cacheKey,data);
                renderNativeSectionAnalytics(data,kpiGrid,charts,note,state);
            }));
        };
        loadHolder[0].run();
    }

    private void renderNativeSectionAnalytics(JSONObject data,LinearLayout kpiGrid,LinearLayout charts,TextView note,TextView state){
        kpiGrid.removeAllViews();charts.removeAllViews();
        JSONArray kpis=data.optJSONArray("kpis");
        LinearLayout row=null;
        if(kpis!=null){
            for(int i=0;i<kpis.length();i++){
                JSONObject item=kpis.optJSONObject(i);if(item==null)continue;
                if(i%2==0){
                    row=new LinearLayout(activity);row.setOrientation(HORIZONTAL);
                    LinearLayout.LayoutParams rowLp=new LinearLayout.LayoutParams(-1,-2);
                    if(i>0)rowLp.topMargin=dp(7);
                    kpiGrid.addView(row,rowLp);
                }
                LinearLayout metric=new LinearLayout(activity);metric.setOrientation(VERTICAL);metric.setPadding(dp(9),dp(9),dp(9),dp(9));
                metric.setBackground(outlined(0xFFF9FCFA,11,0xFFE0ECE7));
                TextView label=new TextView(activity);label.setText(item.optString("label","Metric"));label.setTextColor(0xFF718681);label.setTextSize(8);label.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
                TextView value=new TextView(activity);value.setText(nativeAnalyticsValue(item));value.setTextColor(0xFF1B4548);value.setTextSize(15);value.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
                LinearLayout.LayoutParams valueLp=new LinearLayout.LayoutParams(-1,-2);valueLp.topMargin=dp(3);
                metric.addView(label);metric.addView(value,valueLp);
                if(item.has("percentage")&&!item.isNull("percentage")){
                    double pct=Math.max(0,Math.min(100,item.optDouble("percentage",0)));
                    TextView percentage=new TextView(activity);percentage.setText(String.format(Locale.US,"%.1f%%",pct));percentage.setTextColor(0xFF258B79);percentage.setTextSize(8);percentage.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
                    LinearLayout.LayoutParams pctLp=new LinearLayout.LayoutParams(-1,-2);pctLp.topMargin=dp(2);
                    metric.addView(percentage,pctLp);
                    ProgressBar bar=new ProgressBar(activity,null,android.R.attr.progressBarStyleHorizontal);
                    bar.setMax(100);bar.setProgress((int)Math.round(pct));bar.setProgressTintList(android.content.res.ColorStateList.valueOf(0xFF39A995));bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFFE4EEEA));
                    LinearLayout.LayoutParams barLp=new LinearLayout.LayoutParams(-1,dp(4));barLp.topMargin=dp(5);metric.addView(bar,barLp);
                }
                LinearLayout.LayoutParams metricLp=new LinearLayout.LayoutParams(0,-2,1);
                if(i%2==0)metricLp.rightMargin=dp(4);else metricLp.leftMargin=dp(4);
                row.addView(metric,metricLp);
            }
            if(kpis.length()%2==1&&row!=null){
                View filler=new View(activity);row.addView(filler,new LinearLayout.LayoutParams(0,dp(2),1));
            }
        }
        JSONArray chartsArray=data.optJSONArray("charts");
        if(chartsArray!=null){
            for(int i=0;i<chartsArray.length();i++){
                JSONObject chart=chartsArray.optJSONObject(i);if(chart==null)continue;
                TextView heading=new TextView(activity);heading.setText(chart.optString("name","Analytics chart"));heading.setTextColor(0xFF27484A);heading.setTextSize(10);heading.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
                LinearLayout.LayoutParams headingLp=new LinearLayout.LayoutParams(-1,-2);headingLp.topMargin=dp(i==0?6:13);headingLp.bottomMargin=dp(4);
                charts.addView(heading,headingLp);
                NativeSectionChartView visual=new NativeSectionChartView(activity,chart);
                charts.addView(visual,new LinearLayout.LayoutParams(-1,visual.getDesiredHeight()));
            }
        }
        JSONArray notes=data.optJSONArray("notes");
        StringBuilder noteText=new StringBuilder();
        if(notes!=null)for(int i=0;i<notes.length();i++){if(i>0)noteText.append(" · ");noteText.append(notes.optString(i));}
        note.setText(noteText.toString());
        String period=data.optString("period","30d");
        state.setText("Updated "+new java.text.SimpleDateFormat("dd MMM, hh:mm a",Locale.US).format(new Date())+" PKT · "+period+" · aggregate-only");
    }

    private String nativeAnalyticsValue(JSONObject item){
        if(item==null||!item.has("value")||item.isNull("value"))return "—";
        double value=item.optDouble("value",0);
        String unit=item.optString("unit","count");
        if("percent".equals(unit))return String.format(Locale.US,"%.1f%%",value);
        if("PKR".equals(unit))return "PKR "+String.format(Locale.US,"%,.0f",value);
        if("units".equals(unit))return String.format(Locale.US,"%,.0f units",value);
        return String.format(Locale.US,"%,.1f",value).replace(".0","");
    }

    private final class NativeSectionChartView extends View{
        private final JSONObject chart;
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        NativeSectionChartView(Context context,JSONObject chart){super(context);this.chart=chart;setLayerType(View.LAYER_TYPE_SOFTWARE,null);}
        int getDesiredHeight(){
            JSONArray items=chart.optJSONArray("items"),points=chart.optJSONArray("points");
            int count=items!=null?items.length():points!=null?points.length():0;
            return dp(items!=null?Math.max(118,Math.min(260,42+count*29)):155);
        }
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            float w=getWidth(),h=getHeight(),pad=dp(9);
            paint.setStyle(Paint.Style.FILL);paint.setColor(0xFFF4F8F6);
            canvas.drawRoundRect(new RectF(0,0,w,h),dp(10),dp(10),paint);
            JSONArray items=chart.optJSONArray("items");
            if(items!=null){drawBreakdown(canvas,items,w,h,pad);return;}
            JSONArray points=chart.optJSONArray("points");
            if(points==null||points.length()==0){
                paint.setColor(0xFF82938D);paint.setTextSize(dp(10));
                canvas.drawText("No saved activity for this period.",pad,h/2,paint);return;
            }
            drawTrend(canvas,points,w,h,pad);
        }
        private void drawBreakdown(Canvas canvas,JSONArray items,float w,float h,float pad){
            int count=Math.min(items.length(),7);
            float labelX=pad,barX=dp(12),barW=Math.max(dp(80),w-dp(100)),startY=dp(9),step=dp(29);
            for(int i=0;i<count;i++){
                JSONObject item=items.optJSONObject(i);if(item==null)continue;
                String label=item.optString("label","Other");if(label.length()>21)label=label.substring(0,19)+"…";
                double pct=Math.max(0,Math.min(100,item.optDouble("percentage",0)));
                paint.setStyle(Paint.Style.FILL);paint.setTextSize(dp(8));paint.setTypeface(Typeface.DEFAULT);
                paint.setColor(0xFF526A65);canvas.drawText(label,labelX,startY+dp(8),paint);
                paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setColor(0xFF258B79);
                canvas.drawText(String.format(Locale.US,"%.1f%%",pct),w-dp(48),startY+dp(8),paint);
                RectF track=new RectF(barX,startY+dp(13),barX+barW,startY+dp(19));
                paint.setColor(0xFFE1ECE7);canvas.drawRoundRect(track,dp(4),dp(4),paint);
                int[] colors={0xFF2E9B88,0xFFD6AA61,0xFF6691D2,0xFFC57EA5,0xFF7EA65C,0xFFD17E69,0xFF5AADC2};
                paint.setColor(colors[i%colors.length]);
                RectF fill=new RectF(barX,startY+dp(13),barX+barW*(float)pct/100f,startY+dp(19));
                canvas.drawRoundRect(fill,dp(4),dp(4),paint);
                startY+=step;
            }
        }
        private void drawTrend(Canvas canvas,JSONArray points,float w,float h,float pad){
            int count=points.length(),display=Math.min(count,8);
            double max=1;for(int i=0;i<count;i++)max=Math.max(max,points.optJSONObject(i)==null?0:points.optJSONObject(i).optDouble("value",0));
            float top=dp(13),bottom=h-dp(22),left=dp(22),right=w-dp(10),plotH=bottom-top,plotW=right-left;
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(1));paint.setColor(0xFFDCE8E2);
            for(int g=0;g<3;g++){float y=top+plotH*g/2f;canvas.drawLine(left,y,right,y,paint);}
            boolean bars="count".equals(chart.optString("unit"))||"units".equals(chart.optString("unit"))||"invoices".equals(chart.optString("unit"))||"messages".equals(chart.optString("unit"))||"accounts".equals(chart.optString("unit"));
            Path path=new Path();boolean started=false;
            paint.setStyle(Paint.Style.FILL);
            for(int i=0;i<display;i++){
                int sourceIndex=count-display+i;JSONObject point=points.optJSONObject(sourceIndex);if(point==null)continue;
                double value=Math.max(0,point.optDouble("value",0));
                float x=left+(display==1?plotW/2f:i*plotW/Math.max(1,display-1));
                float y=bottom-(float)(value/max)*plotH;
                if(bars){
                    float bw=Math.min(dp(24),plotW/Math.max(1,display)*.55f);
                    paint.setColor(0xFF3A9F8F);canvas.drawRoundRect(new RectF(x-bw/2f,y,x+bw/2f,bottom),dp(3),dp(3),paint);
                }else{
                    if(!started){path.moveTo(x,y);started=true;}else path.lineTo(x,y);
                    paint.setColor(0xFF3A9F8F);canvas.drawCircle(x,y,dp(3),paint);
                }
                if(i==0||i==display-1||display<=4){
                    paint.setColor(0xFF738780);paint.setTextSize(dp(7));paint.setTypeface(Typeface.DEFAULT);
                    String label=point.optString("label","");if(label.length()>7)label=label.substring(label.length()-5);
                    canvas.drawText(label,x-dp(10),h-dp(7),paint);
                }
            }
            if(!bars&&started){
                paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(2));paint.setStrokeCap(Paint.Cap.ROUND);paint.setColor(0xFF3A9F8F);canvas.drawPath(path,paint);
            }
        }
    }

    /** Subtle 3D page entrance used by every native workspace module. */
    private void animateWorkspaceTransition() {
        body.animate().cancel();
        if (PrimeGameUi.reducedMotionEnabled(activity)) {
            body.setAlpha(1f);
            body.setTranslationY(0f);
            body.setRotationX(0f);
            return;
        }
        body.setCameraDistance(dp(2600));
        body.setPivotX(Math.max(1, body.getWidth()) * .5f);
        body.setPivotY(0f);
        body.setAlpha(.94f);
        body.setTranslationY(dp(7));
        body.setRotationX(-1.15f);
        body.animate()
                .alpha(1f)
                .translationY(0f)
                .rotationX(0f)
                .setDuration(245L)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.35f))
                .start();
    }

    /**
     * A faulty section must not close the whole Android app. Keep the workspace alive,
     * retain the local database untouched, and offer a safe retry or dashboard route.
     */
    private void showRenderFailure(String failedSection,RuntimeException error) {
        android.util.Log.e("PRIME TRADE","Workspace section failed to render: "+failedSection,error);
        try {
            body.removeAllViews();
            LinearLayout panel=new LinearLayout(activity);
            panel.setOrientation(VERTICAL);
            panel.setPadding(dp(18),dp(18),dp(18),dp(18));
            panel.setBackground(outlined(Color.WHITE,16,0xFFE2A46F));

            TextView title=new TextView(activity);
            title.setText("This section could not be opened");
            title.setTextColor(NAVY);
            title.setTextSize(18);
            title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
            panel.addView(title);

            TextView detail=new TextView(activity);
            String kind=error==null?"UnknownError":error.getClass().getSimpleName();
            detail.setText(isGamingOnly()
                    ? "PRIME TRADE Game Zone is still open. You can retry this game or return to Game Zone.\n\nDiagnostic code: "+kind
                    : "PRIME TRADE has kept this workspace open. Your saved records were not intentionally changed. You can retry this section or return to Dashboard.\n\nDiagnostic code: "+kind);
            detail.setTextColor(MUTED);
            detail.setTextSize(13);
            LinearLayout.LayoutParams detailLp=new LinearLayout.LayoutParams(-1,-2);
            detailLp.topMargin=dp(9);
            panel.addView(detail,detailLp);

            Button retry=new Button(activity);
            retry.setText("Try this section again");
            retry.setOnClickListener(v->render(failedSection));
            LinearLayout.LayoutParams retryLp=new LinearLayout.LayoutParams(-1,-2);
            retryLp.topMargin=dp(14);
            panel.addView(retry,retryLp);

            Button home=new Button(activity);
            home.setText(isGamingOnly()?"Return to Game Zone":"Return to Dashboard");
            home.setOnClickListener(v->render(isGamingOnly()?"game":"dashboard"));
            LinearLayout.LayoutParams homeLp=new LinearLayout.LayoutParams(-1,-2);
            homeLp.topMargin=dp(7);
            panel.addView(home,homeLp);

            body.addView(panel,new LinearLayout.LayoutParams(-1,-2));
            body.setContentDescription("Workspace remained open after a section error. "+kind);
        } catch(RuntimeException displayError) {
            android.util.Log.e("PRIME TRADE","Could not display workspace recovery panel.",displayError);
        }
    }

    public void updateStatus() {
        if(status==null)return;
        if(isGamingOnly()){status.setText("GAME ZONE ONLY · Business data and business sync are unavailable for this account.");return;}
        int pending=store.pendingCount(),failed=store.failedCount();
        String line=androidOnline()
                ? "Internet validated"
                : "OFFLINE MODE · Your entries are saved on this phone";
        if(pending<0)line += " · LOCAL QUEUE STATUS UNKNOWN — DO NOT SIGN OUT OR CLEAR APP DATA";
        else line += " · " + pending + " saved / pending record(s)";
        if(failed<0)line += " · Error status could not be verified";
        else if(failed>0)line += " · " + failed + " need attention";
        line += "\n" + store.latestSyncLabel();
        if(failed!=0)line += "\n" + (store.lastError()==null?"A queued record needs attention.":store.lastError());
        String integrity=store.integrityWarning();
        if(integrity!=null)line += "\nDATA INTEGRITY WARNING · "+integrity;
        status.setText(line);
    }
    private String requiredModule(String page) {
        switch(page){
            case "dashboard": return "dashboard";
            case "invoices": return "cash_memos";
            case "settings": return "settings";
            case "game": return "game";
            case "game_store": return "game";
            case "game_tournaments": return "game";
            case "game_analytics": return "game";
            case "game_training": return "game";
            case "customers": return "customers";
            case "products": return "products";
            case "smart_inventory": return "products";
            case "payments": return "payments";
            case "expenses": return "expenses";
            case "warehouse": return "warehouse";
            case "suppliers": return "warehouse";
            case "reports": return "reports";
            case "chat": return "messages";
            default: return null;
        }
    }

    private boolean allowed(String module) {
        JSONObject profile=currentStaffProfile();
        return PrimeAccessPolicy.hasModule(profile.optString("role",""),
                profile.optBoolean("permissions_owner_confirmed",false),currentPermissionSet(),module,
                profile.optString("department",""));
    }
    public boolean isGamingOnly(){
        JSONObject profile=currentStaffProfile();
        String role=profile.optString("role","");
        return PrimeAccessPolicy.isGameOnly(role)
                ||"applicant".equalsIgnoreCase(role)
                ||(!"owner".equalsIgnoreCase(role)&&!profile.optBoolean("permissions_owner_confirmed",false));
    }

    private PrimeFriendlyArenaView onlineArenaView() {
        if (!"game_online".equals(section)) return null;
        for (int i = 0; i < body.getChildCount(); i++) {
            View child = body.getChildAt(i);
            if (child instanceof PrimeFriendlyArenaView) return (PrimeFriendlyArenaView) child;
        }
        return null;
    }

    public boolean hasProtectedOnlineMatch() {
        PrimeFriendlyArenaView arena = onlineArenaView();
        return arena != null && arena.hasProtectedMatch();
    }

    private void refreshMessengerUnreadBadge(){
        if(remoteAction==null||messengerBadgeLoading||!androidOnline()||messengerUnreadBadge==null)return;
        messengerBadgeLoading=true;
        remoteAction.request("/api/chat?action=conversations","GET",null,(data,error)->{
            messengerBadgeLoading=false;
            if(error!=null||data==null||messengerUnreadBadge==null)return;
            JSONArray rows=data.optJSONArray("conversations");
            int unread=0;
            if(rows!=null)for(int i=0;i<rows.length();i++){
                JSONObject conversation=rows.optJSONObject(i);
                if(conversation!=null)unread+=Math.max(0,conversation.optInt("unread_count",0));
            }
            messengerUnreadBadge.setText(unread>99?"99+":String.valueOf(unread));
            messengerUnreadBadge.setVisibility(unread>0?View.VISIBLE:View.GONE);
            messengerUnreadBadge.setContentDescription(unread+" unread PRIME TRADE messages");
        });
    }

    public void onHostPause() {
        messengerBadgeHandler.removeCallbacks(messengerBadgePoll);
        PrimeFriendlyArenaView arena = onlineArenaView();
        if (arena != null) arena.onHostPause();
    }

    public void onHostResume() {
        messengerBadgeHandler.removeCallbacks(messengerBadgePoll);
        refreshMessengerUnreadBadge();
        messengerBadgeHandler.postDelayed(messengerBadgePoll,30_000L);
        PrimeFriendlyArenaView arena = onlineArenaView();
        if (arena != null) arena.onHostResume();
    }
    private boolean isOwner(){return "owner".equalsIgnoreCase(currentStaffProfile().optString("role",""));}
    private boolean canViewBusinessRecords(String type) {
        JSONObject profile=currentStaffProfile();
        return PrimeAccessPolicy.canViewBusinessRecords(profile.optString("role",""),
                profile.optBoolean("permissions_owner_confirmed",false),type);
    }
    private boolean canDownloadBusinessRecords() {
        JSONObject profile=currentStaffProfile();
        return PrimeAccessPolicy.canDownloadBusinessRecords(profile.optString("role",""),
                profile.optBoolean("permissions_owner_confirmed",false));
    }
    private boolean isBusinessRecordReadOnly() {
        JSONObject profile=currentStaffProfile();
        return PrimeAccessPolicy.isBusinessRecordReadOnly(profile.optString("role",""),
                profile.optBoolean("permissions_owner_confirmed",false));
    }
    private boolean isConfirmedBranchAdmin() {
        JSONObject profile=currentStaffProfile();
        String role=profile.optString("role","");
        return profile.optBoolean("permissions_owner_confirmed",false)
                &&("admin".equals(role)||"deputy_admin".equals(role));
    }
    private java.util.Set<String> currentPermissionSet(){
        java.util.Set<String> permissions=new java.util.HashSet<>();
        JSONArray raw=currentStaffProfile().optJSONArray("permissions");
        if(raw!=null)for(int i=0;i<raw.length();i++){String value=raw.optString(i,"");if(!value.isEmpty())permissions.add(value);}
        return permissions;
    }
    private boolean canSeeBusinessNotifications(){
        JSONObject p=currentStaffProfile();
        return PrimeAccessPolicy.canSeeBusinessNotifications(p.optString("role",""),
                p.optBoolean("permissions_owner_confirmed",false),currentPermissionSet(),
                p.optString("department",""));
    }
    private boolean canOpenSection(String page){
        if("sync_center".equals(page))return isOwner();
        JSONObject p=currentStaffProfile();
        return PrimeAccessPolicy.canOpenSection(p.optString("role",""),
                p.optBoolean("permissions_owner_confirmed",false),currentPermissionSet(),page,
                p.optString("department",""));
    }

    private double availableStock(JSONObject product) {
        long productId=product.optLong("id");
        double available=product.optDouble("stock_quantity");
        for(OfflineStore.Pending pending:store.getPending()){
            try{
                if("stock".equals(pending.type)&&pending.body.optLong("product_id")==productId){
                    available += "in".equals(pending.body.optString("direction"))?pending.body.optDouble("quantity"):-pending.body.optDouble("quantity");
                }else if("invoices".equals(pending.type)){
                    JSONArray items=pending.body.optJSONArray("items");
                    if(items!=null)for(int i=0;i<items.length();i++){
                        JSONObject line=items.optJSONObject(i);
                        if(line!=null&&line.optLong("product_id")==productId)available-=line.optDouble("quantity");
                    }
                }
            }catch(Exception ignored){}
        }
        return Math.max(0,available);
    }

    private boolean androidOnline() {
        android.net.ConnectivityManager cm=(android.net.ConnectivityManager)activity.getSystemService(Context.CONNECTIVITY_SERVICE);
        if(cm==null)return false;
        android.net.Network network=cm.getActiveNetwork();
        android.net.NetworkCapabilities caps=network==null?null:cm.getNetworkCapabilities(network);
        return caps!=null
                && caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
                && caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }

    private JSONObject currentStaffProfile() {
        JSONObject cached=store.readCache("staff_profile");
        JSONObject profile=cached==null?null:cached.optJSONObject("profile");
        return profile==null?new JSONObject():profile;
    }

    private String authorizationFingerprint(JSONObject profile) {
        if(profile==null)return "";
        JSONArray permissions=profile.optJSONArray("permissions");
        return profile.optString("user_id","")+"|"+profile.optString("email","")+"|"
                +profile.optString("role","")+"|"+profile.optBoolean("permissions_owner_confirmed",false)+"|"
                +profile.optString("department","")+"|"+profile.optString("branch_id","")+"|"
                +(permissions==null?"[]":permissions.toString());
    }

    private boolean isRestrictedCachedProfile(JSONObject profile) {
        if(profile==null)return true;
        String role=profile.optString("role","").trim().toLowerCase(Locale.ROOT);
        return PrimeAccessPolicy.isGameOnly(role)||"applicant".equals(role)
                ||(!"owner".equals(role)&&!profile.optBoolean("permissions_owner_confirmed",false));
    }

    private boolean hasConfirmedBusinessAccess(JSONObject profile) {
        if(profile==null)return false;
        String role=profile.optString("role","").trim().toLowerCase(Locale.ROOT);
        if("owner".equals(role))return true;
        if("game_only".equals(role)||"applicant".equals(role)
                ||!profile.optBoolean("permissions_owner_confirmed",false))return false;
        JSONArray permissions=profile.optJSONArray("permissions");
        if(permissions==null)return false;
        String[] businessModules={"dashboard","customers","cash_memos","products",
                "warehouse","payments","expenses","reports"};
        for(int i=0;i<permissions.length();i++){
            String value=permissions.optString(i,"");
            for(String module:businessModules)if(module.equals(value))return true;
        }
        return false;
    }

    private String firstAllowedWorkspaceSection() {
        String[] candidates={"dashboard","customers","invoices","payments","expenses",
                "reports","products","warehouse","suppliers","profile","game"};
        for(String candidate:candidates)if(canOpenSection(candidate))return candidate;
        return "game";
    }

    private void completeAuthorizationRefreshCallbacks() {
        if(authorizationRefreshCallbacks.isEmpty())return;
        java.util.ArrayList<Runnable> callbacks=
                new java.util.ArrayList<>(authorizationRefreshCallbacks);
        authorizationRefreshCallbacks.clear();
        activity.runOnUiThread(()->{
            for(Runnable callback:callbacks){
                try{callback.run();}
                catch(RuntimeException error){
                    android.util.Log.e("PRIME TRADE","Authorization refresh callback failed.",error);
                }
            }
        });
    }

    /**
     * Re-read Owner-approved access from the Official server. The cached profile is
     * never treated as the source of truth after sign-in, app resume, or an access
     * change. This also lets a Game Zone-only cached screen recover automatically
     * when the Owner later approves an employee rank.
     */
    public void refreshAuthorizationProfile(boolean navigateToGrantedWorkspace) {
        refreshAuthorizationProfile(navigateToGrantedWorkspace,null);
    }

    public void refreshAuthorizationProfile(boolean navigateToGrantedWorkspace,Runnable completion) {
        if(completion!=null)authorizationRefreshCallbacks.add(completion);
        if(remoteAction==null||!androidOnline()){
            completeAuthorizationRefreshCallbacks();
            return;
        }
        if(authorizationProfileRefreshInFlight)return;
        long now=System.currentTimeMillis();
        if(now-lastAuthorizationProfileRefreshAt<5000L){
            completeAuthorizationRefreshCallbacks();
            return;
        }

        JSONObject previous=currentStaffProfile();
        String previousUserId=previous.optString("user_id","").trim();
        String previousEmail=previous.optString("email","").trim();
        String previousFingerprint=authorizationFingerprint(previous);
        boolean previousRestricted=isRestrictedCachedProfile(previous);
        authorizationProfileRefreshInFlight=true;
        lastAuthorizationProfileRefreshAt=now;

        remoteAction.request("/api/staff/profile","GET",null,(fresh,error)->activity.runOnUiThread(()->{
            authorizationProfileRefreshInFlight=false;
            JSONObject incoming=fresh==null?null:fresh.optJSONObject("profile");
            if(incoming==null){
                if(error!=null&&!error.trim().isEmpty())
                    android.util.Log.w("PRIME TRADE","Owner-approved access refresh failed: "+error);
                completeAuthorizationRefreshCallbacks();
                return;
            }

            String incomingUserId=incoming.optString("user_id","").trim();
            String incomingEmail=incoming.optString("email","").trim();
            if(!previousUserId.isEmpty()&&!incomingUserId.isEmpty()
                    &&!previousUserId.equals(incomingUserId)){
                android.util.Log.e("PRIME TRADE","Rejected a profile refresh for a different account ID.");
                completeAuthorizationRefreshCallbacks();
                return;
            }
            if(!previousEmail.isEmpty()&&!incomingEmail.isEmpty()
                    &&!previousEmail.equalsIgnoreCase(incomingEmail)){
                android.util.Log.e("PRIME TRADE","Rejected a profile refresh for a different account email.");
                completeAuthorizationRefreshCallbacks();
                return;
            }

            saveProfileCache(fresh);
            boolean businessAccess=hasConfirmedBusinessAccess(incoming);
            boolean changed=!previousFingerprint.equals(authorizationFingerprint(incoming));
            if(navigateToGrantedWorkspace&&previousRestricted&&businessAccess){
                Toast.makeText(activity,
                        "Owner-approved access synced · "+PrimeAccessPolicy.rankLabelForRole(incoming.optString("role","")),
                        Toast.LENGTH_LONG).show();
                render(firstAllowedWorkspaceSection());
            }else if(changed){
                String next=canOpenSection(section)?section
                        :(businessAccess?firstAllowedWorkspaceSection():"game");
                render(next);
            }
            completeAuthorizationRefreshCallbacks();
        }));
    }

    /** Rank badge: a visual label only; all access decisions still use PrimeAccessPolicy. */
    private TextView createRankBadge(JSONObject profile) {
        String role=profile==null?"":profile.optString("role","");
        TextView badge=new TextView(activity);
        boolean gameOnly=PrimeAccessPolicy.isGameOnly(role);
        String label=gameOnly?"GAME ONLY  ·  "+PrimeAccessPolicy.rankLabelForRole(role)
                :PrimeAccessPolicy.rankCodeForRole(role)+"  ·  "+PrimeAccessPolicy.rankLabelForRole(role);
        badge.setText(label);
        badge.setTextColor(PrimeAccessPolicy.rankTextColorForRole(role));
        badge.setTextSize(8);
        badge.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        badge.setLetterSpacing(0.06f);
        badge.setPadding(dp(9),dp(6),dp(9),dp(6));
        badge.setBackground(outlined(PrimeAccessPolicy.rankBackgroundForRole(role),22,PrimeAccessPolicy.rankBorderForRole(role)));
        badge.setContentDescription(PrimeAccessPolicy.isGameOnly(role)
                ?"Separate non-employee Game Zone profile. It has no business rank or business permissions."
                :"Operational "+PrimeAccessPolicy.rankCodeForRole(role)+" "+PrimeAccessPolicy.rankLabelForRole(role)
                +", Blueprint score "+PrimeAccessPolicy.rankScoreForRole(role)+" out of 100. Display only; permissions remain separately Owner-approved.");
        return badge;
    }

    private void renderDashboard() {
        JSONObject profile=currentStaffProfile();
        String displayName=profile.optString("display_name",
                profile.optString("full_name",profile.optString("name","PRIME TRADE Member")));
        if(displayName==null||displayName.trim().isEmpty())displayName="PRIME TRADE Member";
        displayName=displayName.trim();
        String appId=profile.optString("app_id","");
        String avatarUrl=profile.optString("avatar_url","");

        // Request profile refresh after layout; update visible identity in place to prevent screen jumps.
        Calendar localClock=Calendar.getInstance(TimeZone.getTimeZone("Asia/Karachi"));
        int hour=localClock.get(Calendar.HOUR_OF_DAY);
        String greeting=hour<12?"Good morning":hour<17?"Good afternoon":"Good evening";

        LinearLayout welcome=new LinearLayout(activity);
        welcome.setOrientation(HORIZONTAL);
        welcome.setGravity(Gravity.CENTER_VERTICAL);
        welcome.setPadding(dp(15),dp(14),dp(14),dp(14));
        welcome.setBackground(gradient(0xFF0B263A,0xFF1A7169,23,0x99D7B36D));
        welcome.setElevation(dp(6));
        welcome.setMinimumHeight(dp(96));

        String[] names=displayName.split("\\s+");
        String initials=names.length>1
                ?names[0].substring(0,1)+names[names.length-1].substring(0,1)
                :displayName.substring(0,1);
        FrameLayout avatarFrame=new FrameLayout(activity);
        avatarFrame.setBackground(outlined(0xFFFFE6A8,40,0xFFFFF1C9));
        avatarFrame.setClipToOutline(true);
        ImageView avatarPhoto=new ImageView(activity);
        avatarPhoto.setScaleType(ImageView.ScaleType.CENTER_CROP);
        avatarPhoto.setVisibility(View.GONE);
        TextView avatarFallback=new TextView(activity);
        avatarFallback.setText(initials.toUpperCase(Locale.ROOT));
        avatarFallback.setTextColor(0xFF08265F);
        avatarFallback.setTextSize(18);
        avatarFallback.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        avatarFallback.setGravity(Gravity.CENTER);
        avatarFrame.addView(avatarPhoto,new FrameLayout.LayoutParams(-1,-1));
        avatarFrame.addView(avatarFallback,new FrameLayout.LayoutParams(-1,-1));
        welcome.addView(avatarFrame,new LinearLayout.LayoutParams(dp(58),dp(58)));
        if(!avatarUrl.trim().isEmpty())loadProfilePhoto(avatarPhoto,avatarFallback,avatarUrl);

        LinearLayout identity=new LinearLayout(activity);
        identity.setOrientation(VERTICAL);
        identity.setPadding(dp(11),0,dp(4),0);
        TextView hello=new TextView(activity);
        hello.setText(greeting+"  ·  YOUR BUSINESS COMMAND CENTRE");
        hello.setTextColor(0xFFD9E7FA);
        hello.setTextSize(11);
        TextView name=new TextView(activity);
        name.setText(displayName);
        name.setTextColor(Color.WHITE);
        name.setTextSize(16);
        name.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
        name.setMaxLines(1);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        TextView appIdentity=new TextView(activity);
        appIdentity.setText("PRIME TRADE ID  ·  "+(appId.isEmpty()?"Sync to load":appId));
        appIdentity.setTextColor(0xFFFFE0A0);
        appIdentity.setTextSize(9);
        identity.addView(hello);
        identity.addView(name);
        identity.addView(appIdentity);
        LinearLayout.LayoutParams dashboardRankLp=new LinearLayout.LayoutParams(-2,-2);
        dashboardRankLp.topMargin=dp(5);
        identity.addView(createRankBadge(profile),dashboardRankLp);
        welcome.addView(identity,new LinearLayout.LayoutParams(0,-2,1));

        boolean internetAvailable=androidOnline();
        TextView connection=new TextView(activity);
        connection.setText(internetAvailable?"● ONLINE":"● OFFLINE");
        connection.setTextColor(Color.WHITE);
        connection.setTextSize(9);
        connection.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        connection.setGravity(Gravity.CENTER);
        connection.setPadding(dp(9),dp(7),dp(9),dp(7));
        connection.setBackground(round(internetAvailable?0xFF16864A:0xFF8A6330,30));
        connection.setContentDescription(internetAvailable?"Validated internet connection":"Offline mode");
        welcome.addView(connection,new LinearLayout.LayoutParams(-2,dp(32)));
        body.addView(welcome);
        if (appUpdateAvailable) renderDashboardUpdateCard();

        if(!dashboardProfileRefreshRequested&&androidOnline()&&remoteAction!=null){
            dashboardProfileRefreshRequested=true;
            remoteAction.request("/api/staff/profile","GET",null,(fresh,error)->{
                if(fresh!=null){
                    saveProfileCache(fresh);
                    if(!"dashboard".equals(section))return;
                    JSONObject refreshed=currentStaffProfile();
                    String refreshedName=refreshed.optString("display_name",
                            refreshed.optString("full_name",refreshed.optString("name","PRIME TRADE Member")));
                    if(refreshedName==null||refreshedName.trim().isEmpty())refreshedName="PRIME TRADE Member";
                    refreshedName=refreshedName.trim();
                    String[] refreshedParts=refreshedName.split("\\s+");
                    String refreshedInitials=refreshedParts.length>1
                            ?refreshedParts[0].substring(0,1)+refreshedParts[refreshedParts.length-1].substring(0,1)
                            :refreshedName.substring(0,1);
                    name.setText(refreshedName);
                    String refreshedAppId=refreshed.optString("app_id","");
                    appIdentity.setText("PRIME TRADE ID  ·  "+(refreshedAppId.isEmpty()?"Sync to load":refreshedAppId));
                    avatarFallback.setText(refreshedInitials.toUpperCase(Locale.ROOT));
                    String refreshedAvatar=refreshed.optString("avatar_url","").trim();
                    if(refreshedAvatar.isEmpty()){
                        avatarPhoto.setImageDrawable(null);
                        avatarPhoto.setVisibility(View.GONE);
                        avatarFallback.setVisibility(View.VISIBLE);
                    }else if(!refreshedAvatar.equals(avatarUrl)){
                        avatarPhoto.setVisibility(View.GONE);
                        avatarFallback.setVisibility(View.VISIBLE);
                        loadProfilePhoto(avatarPhoto,avatarFallback,refreshedAvatar);
                    }
                }else{
                    dashboardProfileRefreshRequested=false;
                    if(error!=null&&!error.isEmpty())android.util.Log.w("PRIME TRADE","Dashboard profile refresh was not completed: "+error);
                }
            });
        }

        // Keep full cached rows for totals and trend calculations. Recent activity uses
        // a bounded top-three selection instead of sorting every record on every render.
        JSONArray invoices=store.rows("invoices");
        JSONArray customers=store.rows("customers");
        JSONArray products=store.rows("products");
        JSONArray payments=store.rows("payments");
        JSONArray expenses=store.rows("expenses");
        JSONArray stock=store.rows("stock");
        String businessDay=today();
        double salesToday=0,receiptsToday=0,receivables=0;
        int ordersToday=0,stockAlerts=0;
        for(int i=0;i<invoices.length();i++){
            JSONObject invoice=invoices.optJSONObject(i);
            if(invoice==null)continue;
            double total=invoice.optDouble("total");
            double paid=invoice.optDouble("paid_amount");
            receivables+=Math.max(0,total-paid);
            if(businessDay.equals(dateOf(invoice,"invoices"))){
                salesToday+=total;
                ordersToday++;
            }
        }
        for(int i=0;i<payments.length();i++){
            JSONObject payment=payments.optJSONObject(i);
            if(payment!=null&&businessDay.equals(dateOf(payment,"payments")))receiptsToday+=payment.optDouble("amount");
        }
        for(int i=0;i<products.length();i++){
            JSONObject product=products.optJSONObject(i);
            if(product==null)continue;
            double threshold=product.optDouble("reorder_level");
            if(threshold>0&&availableStock(product)<=threshold)stockAlerts++;
        }

        cardTitle("Business overview");
        if(canDownloadBusinessRecords()){
            List<String[]> metrics=new ArrayList<>();
            if(allowed("cash_memos"))metrics.add(new String[]{"Sales today",money(salesToday)});
            if(allowed("payments"))metrics.add(new String[]{"Receipts today",money(receiptsToday)});
            if(allowed("payments")&&allowed("customers"))metrics.add(new String[]{"Receivables",money(receivables)});
            if(allowed("cash_memos"))metrics.add(new String[]{"Orders today",String.valueOf(ordersToday)});
            if(allowed("products")||allowed("warehouse"))metrics.add(new String[]{"Low-stock items",String.valueOf(stockAlerts)});
            if(isOwner()){int queued=store.pendingCount();metrics.add(new String[]{"Pending sync",queued<0?"Check status":String.valueOf(queued)});}
            if(!metrics.isEmpty())metricGrid(metrics.toArray(new String[0][]));
        }else{
            List<String[]> metrics=new ArrayList<>();
            if(allowed("customers"))metrics.add(new String[]{"Customers",String.valueOf(customers.length())});
            if(allowed("products"))metrics.add(new String[]{"Menu Editor",String.valueOf(products.length())});
            if(allowed("cash_memos"))metrics.add(new String[]{"Orders today",String.valueOf(ordersToday)});
            metricGrid(metrics.toArray(new String[0][]));
        }

        if(canDownloadBusinessRecords()){cardTitle("Sales performance");addWeeklySalesTrend(invoices);}
        if(isOwner()||(!isBusinessRecordReadOnly()&&(allowed("cash_memos")||allowed("payments")||allowed("expenses")))){
            cardTitle("Quick actions");LinearLayout actions=new LinearLayout(activity);actions.setOrientation(HORIZONTAL);actions.setGravity(Gravity.CENTER);
            int count=0;
            if(allowed("cash_memos")&&!isBusinessRecordReadOnly()){actions.addView(quickAction("memo","New memo","Create a customer cash memo",true,()->addInvoice()),new LinearLayout.LayoutParams(0,dp(68),1));count++;}
            if(allowed("payments")&&!isBusinessRecordReadOnly()){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(68),1);if(count>0)lp.leftMargin=dp(6);actions.addView(quickAction("payment","Payment","Record a customer payment",true,()->addPayment()),lp);count++;}
            if(allowed("expenses")&&!isBusinessRecordReadOnly()){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(68),1);if(count>0)lp.leftMargin=dp(6);actions.addView(quickAction("expense","Expense","Record a business expense",true,()->addExpense()),lp);count++;}
            if(isOwner()){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(68),1);if(count>0)lp.leftMargin=dp(6);actions.addView(quickAction("sync","Sync","Sync saved records with Official",true,()->syncAction.run()),lp);count++;}
            if(count>0)body.addView(actions);
        }

        addNativeDailyActionCard(products,invoices,businessDay);
        addNativeDailyTargetsCard();
        addNativeOperationsDeskCard();
        addNativeBusinessHealthCard();
        addNativeBusinessIntelligenceCard();

        if(allowed("game")){
            LinearLayout gameCard = new LinearLayout(activity);
            gameCard.setOrientation(HORIZONTAL);
            gameCard.setGravity(Gravity.CENTER_VERTICAL);
            gameCard.setPadding(dp(12), dp(10), dp(12), dp(10));
            gameCard.setBackground(gradient(0xFF102B3D,0xFF285B67,18,0xFFD6AA61));
            gameCard.setElevation(dp(3));
            gameCard.setMinimumHeight(dp(70));
            LinearLayout.LayoutParams gameCardLp = new LinearLayout.LayoutParams(-1, -2);
            gameCardLp.topMargin = dp(10);
            gameCardLp.bottomMargin = dp(4);
            SmartIconView gameIcon = new SmartIconView(activity, "game", 0xFF76531F, 0xFFFFE5A8);
            gameCard.addView(gameIcon, new LinearLayout.LayoutParams(dp(42), dp(42)));
            LinearLayout gameCopy = new LinearLayout(activity);
            gameCopy.setOrientation(VERTICAL);
            gameCopy.setPadding(dp(10), 0, dp(8), 0);
            TextView gameTitle = new TextView(activity);
            gameTitle.setText("Need a quick break?");
            gameTitle.setTextColor(Color.WHITE);
            gameTitle.setTextSize(12);
            gameTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            TextView gameDescription = new TextView(activity);
            gameDescription.setText("6 premium games · Personal records · Works offline");
            gameDescription.setTextColor(0xFFDCE9ED);
            gameDescription.setTextSize(9);
            gameCopy.addView(gameTitle);
            gameCopy.addView(gameDescription);
            gameCard.addView(gameCopy, new LinearLayout.LayoutParams(0, -2, 1));
            Button playGame = smallButton("PLAY");
            playGame.setTextColor(0xFF173247);
            playGame.setBackground(gradient(0xFFF5D99B,0xFFD6AA61,12,0xFFFFE9B8));
            playGame.setContentDescription("Open PRIME TRADE Game Zone with six offline games");
            playGame.setOnClickListener(v -> render("game"));
            gameCard.addView(playGame, new LinearLayout.LayoutParams(dp(74), dp(40)));
            gameCard.setOnClickListener(v -> render("game"));
            body.addView(gameCard, gameCardLp);
        }

        cardTitle("Available modules");
        String[][] moduleRows={
                {"Customers","Menu Editor","Warehouse"},
                {"Cash memos","Payments","Expenses"},
                {"Reports","Suppliers","My profile"},
                {"Notifications","App settings",""},
                {"Rank Requests","",""},
                {"Smart Inventory","",""}
        };
        String[][] glyphs={
                {"customer","product","warehouse"},
                {"memo","payment","expense"},
                {"report","supplier","profile"},
                {"notification","settings",""},
                {"shield","",""},
                {"chart","",""}
        };
        String[][] pages={
                {"customers","products","warehouse"},
                {"invoices","payments","expenses"},
                {"reports","suppliers","profile"},
                {"notifications","settings",""},
                {"rank-requests","",""},
                {"smart_inventory","",""}
        };
        String[][] permissions={
                {"customers","products","warehouse"},
                {"cash_memos","payments","expenses"},
                {"reports","warehouse",""},
                {"","",""},
                {"","",""},
                {"products","",""}
        };
        int[] accents={0xFF1768D2,0xFF2875E8,0xFF159B70,0xFF2368D7,
                0xFF159A69,0xFFE05B4D,0xFF2477B8,0xFF82633A,
                0xFF52657D,0xFF2875A8,0xFF566C83,0xFF8A6FC4,0xFF159C83};
        LinearLayout moduleGrid=new LinearLayout(activity);
        moduleGrid.setOrientation(VERTICAL);
        int accentIndex=0;
        for(int rowIndex=0;rowIndex<moduleRows.length;rowIndex++){
            LinearLayout row=new LinearLayout(activity);
            for(int col=0;col<3;col++){
                if(moduleRows[rowIndex][col].isEmpty()||!canOpenSection(pages[rowIndex][col]))continue;
                LinearLayout tile=moduleTile(glyphs[rowIndex][col],moduleRows[rowIndex][col],
                        accents[accentIndex++],pages[rowIndex][col],permissions[rowIndex][col]);
                LinearLayout.LayoutParams tileLp=new LinearLayout.LayoutParams(0,dp(108),1);
                if(col>0)tileLp.leftMargin=dp(7);
                row.addView(tile,tileLp);
            }
            LinearLayout.LayoutParams rowLp=new LinearLayout.LayoutParams(-1,-2);
            rowLp.bottomMargin=dp(7);
            if(row.getChildCount()>0)moduleGrid.addView(row,rowLp);
        }
        if(moduleGrid.getChildCount()>0)body.addView(moduleGrid);

        cardTitle("Recent activity");
        if(canViewBusinessRecords("invoices")){
            TextView invoicesTitle=new TextView(activity);
            invoicesTitle.setText("Recent cash memos");
            invoicesTitle.setTextColor(0xFF657587);
            invoicesTitle.setTextSize(10);
            invoicesTitle.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
            LinearLayout.LayoutParams labelLp=new LinearLayout.LayoutParams(-1,-2);
            labelLp.bottomMargin=dp(5);
            body.addView(invoicesTitle,labelLp);
            addRecentRows(latestRowsByDate(invoices,"invoices",3),"invoices","invoice_no","customer_name","total");
        }
        if(canViewBusinessRecords("payments")){
            TextView paymentsTitle=new TextView(activity);
            paymentsTitle.setText("Recent payments");
            paymentsTitle.setTextColor(0xFF657587);
            paymentsTitle.setTextSize(10);
            paymentsTitle.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
            LinearLayout.LayoutParams labelLp=new LinearLayout.LayoutParams(-1,-2);
            labelLp.bottomMargin=dp(5);
            body.addView(paymentsTitle,labelLp);
            addRecentRows(latestRowsByDate(payments,"payments",3),"payments","customer_name","method","amount");
        }
        if(canViewBusinessRecords("expenses")){
            TextView expensesTitle=new TextView(activity);
            expensesTitle.setText("Recent expenses");
            expensesTitle.setTextColor(0xFF657587);
            expensesTitle.setTextSize(10);
            expensesTitle.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
            LinearLayout.LayoutParams labelLp=new LinearLayout.LayoutParams(-1,-2);
            labelLp.bottomMargin=dp(5);
            body.addView(expensesTitle,labelLp);
            addRecentRows(latestRowsByDate(expenses,"expenses",3),"expenses","title","category","amount");
        }
        if(canViewBusinessRecords("stock")){
            TextView stockTitle=new TextView(activity);
            stockTitle.setText("Recent stock movements");
            stockTitle.setTextColor(0xFF657587);
            stockTitle.setTextSize(10);
            stockTitle.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
            LinearLayout.LayoutParams labelLp=new LinearLayout.LayoutParams(-1,-2);
            labelLp.bottomMargin=dp(5);
            body.addView(stockTitle,labelLp);
            addRecentRows(latestRowsByDate(stock,"stock",3),"stock","product_name","movement_type","quantity");
        }

        if(isOwner()){
            int pending=store.pendingCount();
            int failed=store.failedCount();
            TextView queueNote=new TextView(activity);
            if(pending<0||failed<0){
                queueNote.setText("Local sync status needs review. Keep this app installed and do not clear app data until the queue can be verified.");
            }else if(failed>0){
                queueNote.setText("Sync attention required: "+failed+" record(s) need review. Saved entries remain on this phone.");
            }else if(pending>0){
                queueNote.setText(pending+" saved record(s) are waiting for Official confirmation. They remain encrypted on this phone.");
            }else{
                queueNote.setText("All caught up. No local records are waiting for sync.");
            }
            queueNote.setTextColor(MUTED);
            queueNote.setTextSize(10);
            queueNote.setLineSpacing(dp(2),1f);
            queueNote.setPadding(dp(11),dp(10),dp(11),dp(10));
            queueNote.setBackground(outlined(0xFFFAF7F0,12,0xFFE8DCC3));
            LinearLayout.LayoutParams noteLp=new LinearLayout.LayoutParams(-1,-2);
            noteLp.topMargin=dp(8);
            body.addView(queueNote,noteLp);
        }
    }

    /** Read-only daily priorities derived from the already-authorized local snapshot. */
    private void addNativeDailyActionCard(JSONArray products,JSONArray invoices,String businessDay) {
        JSONObject profile=currentStaffProfile();
        if(!hasConfirmedBusinessAccess(profile)||PrimeAccessPolicy.isGameOnly(profile.optString("role","")))return;
        boolean inventoryAccess=allowed("products")||allowed("warehouse");
        boolean receivableAccess=allowed("payments");
        if(!inventoryAccess&&!receivableAccess)return;

        int lowStock=0,emptyStock=0,overdueInvoices=0;
        double overdueBalance=0d;
        List<String> lowNames=new ArrayList<>();
        for(int i=0;i<products.length();i++){
            JSONObject product=products.optJSONObject(i);
            if(product==null)continue;
            double threshold=product.optDouble("reorder_level");
            if(threshold<=0)continue;
            double available=availableStock(product);
            if(available<=threshold){
                lowStock++;
                if(available<=0)emptyStock++;
                if(lowNames.size()<3)lowNames.add(product.optString("name","Product"));
            }
        }
        if(receivableAccess){
            for(int i=0;i<invoices.length();i++){
                JSONObject invoice=invoices.optJSONObject(i);
                if(invoice==null)continue;
                String status=invoice.optString("status","").toLowerCase(Locale.ROOT);
                if(status.contains("cancel")||status.contains("void"))continue;
                double balance=Math.max(0,invoice.optDouble("total")-invoice.optDouble("paid_amount"));
                String due=invoice.optString("due_date","");
                if(balance>0&&!due.isEmpty()&&due.compareTo(businessDay)<0){
                    overdueInvoices++;
                    overdueBalance+=balance;
                }
            }
        }
        cardTitle("SMART DAILY BRIEF");
        if(inventoryAccess){
            if(lowStock>0){
                String examples=lowNames.isEmpty()?"":(" · "+android.text.TextUtils.join(", ",lowNames));
                addListRow("Stock needs review",lowStock+" product(s) at or below reorder level"+examples,
                        emptyStock>0?emptyStock+" out of stock":"REORDER CHECK");
            }else{
                addListRow("Inventory watch","No low-stock alerts in the locally loaded product snapshot.",
                        products.length()+" products loaded");
            }
        }
        if(receivableAccess){
            addListRow(overdueInvoices>0?"Overdue collections":"Customer collections",
                    overdueInvoices>0?(overdueInvoices+" overdue invoice(s) · "+money(overdueBalance)+" outstanding. Verify the original bills before follow-up.")
                            :"No overdue invoices found in the locally loaded payment snapshot.",
                    overdueInvoices>0?"FOLLOW-UP REVIEW":"CLEAR");
        }
        addListRow("Data freshness",store.latestSyncLabel(),
                androidOnline()?"Online connection validated":"Offline snapshot · reconnect to refresh");
        if(isOwner()){
            Button openSync=actionButton("Open Sync Center");
            openSync.setOnClickListener(v->render("sync_center"));
            LinearLayout.LayoutParams openLp=new LinearLayout.LayoutParams(-1,dp(42));
            openLp.bottomMargin=dp(10);
            body.addView(openSync,openLp);
        }
    }

    /** Shared Official daily targets with a secure local snapshot for offline visibility. */
    private void addNativeDailyTargetsCard() {
        JSONObject profile=currentStaffProfile();
        String role=profile.optString("role","").trim();
        boolean owner="owner".equalsIgnoreCase(role);
        boolean ownerAssistant="owner_assistant".equalsIgnoreCase(role)&&allowed("dashboard");
        if(!owner&&!ownerAssistant)return;

        String cacheIdentity=profile.optString("workspace_owner_id","").trim()+"|"+
                profile.optString("user_id",profile.optString("email","")).trim()+"|"+role+"|"+
                profile.optString("branch_id","").trim();
        String cacheScope=cacheIdentity.isEmpty()?"unavailable":
                java.util.UUID.nameUUIDFromBytes(cacheIdentity.getBytes(StandardCharsets.UTF_8)).toString();
        SharedPreferences preferences=activity.getSharedPreferences(
                "pt_daily_goal_cache_"+cacheScope,Context.MODE_PRIVATE);
        JSONObject cached=new JSONObject();
        try{cached=new JSONObject(preferences.getString("snapshot","{}"));}catch(Exception ignored){}
        final PrimeDailyTargetsView[] cardRef=new PrimeDailyTargetsView[1];

        PrimeDailyTargetsView card=new PrimeDailyTargetsView(activity,owner&&androidOnline(),cached,
                new PrimeDailyTargetsView.Actions(){
            private void setStatus(String value,boolean warning){
                if(cardRef[0]!=null)cardRef[0].setConnectionState(value,warning);
            }

            @Override public void refresh(){
                if(remoteAction==null||!androidOnline()){
                    setStatus("OFFLINE · SAVED SNAPSHOT",true);
                    return;
                }
                setStatus("SYNCING OFFICIAL GOALS",false);
                remoteAction.request("/api/daily-targets","GET",null,(data,error)->activity.runOnUiThread(()->{
                    if(!"dashboard".equals(section))return;
                    if(error!=null&&!error.trim().isEmpty()||data==null||!data.optBoolean("ok",false)){
                        setStatus("SYNC FAILED · SAVED SNAPSHOT",true);
                        return;
                    }
                    preferences.edit().putString("snapshot",data.toString()).apply();
                    cardRef[0].setData(data);
                    setStatus("SYNCED · "+data.optString("date",today())+" · PKT",false);
                }));
            }

            @Override public void save(JSONObject targets){
                if(!owner){setStatus("OWNER APPROVAL REQUIRED",true);return;}
                if(remoteAction==null||!androidOnline()){
                    setStatus("CONNECT TO SAVE OWNER GOALS",true);
                    return;
                }
                setStatus("SAVING OWNER GOALS",false);
                remoteAction.request("/api/daily-targets","POST",targets,(data,error)->activity.runOnUiThread(()->{
                    if(!"dashboard".equals(section))return;
                    if(error!=null&&!error.trim().isEmpty()||data==null||!data.optBoolean("ok",false)){
                        String message=error==null||error.trim().isEmpty()
                                ?(data==null?"Daily goals could not be saved.":data.optString("error","Daily goals could not be saved."))
                                :error;
                        setStatus(message,true);
                        Toast.makeText(activity,message,Toast.LENGTH_LONG).show();
                        return;
                    }
                    preferences.edit().putString("snapshot",data.toString()).apply();
                    cardRef[0].setData(data);
                    setStatus("GOALS SAVED · "+data.optString("date",today())+" · PKT",false);
                    Toast.makeText(activity,"Daily business goals saved. Transactions were not changed.",Toast.LENGTH_LONG).show();
                }));
            }
        });
        cardRef[0]=card;
        LinearLayout.LayoutParams cardLp=new LinearLayout.LayoutParams(-1,-2);
        cardLp.topMargin=dp(12);
        cardLp.bottomMargin=dp(5);
        body.addView(card,cardLp);

        if(!cached.optBoolean("ok",false))card.setConnectionState(
                androidOnline()?"LOADING SIGNED GOALS":"OFFLINE · NO SAVED GOAL SNAPSHOT",true);
        else card.setConnectionState(androidOnline()?"SAVED SNAPSHOT · REFRESHING":"OFFLINE · SAVED SNAPSHOT",!androidOnline());

        if(androidOnline()&&remoteAction!=null){
            remoteAction.request("/api/daily-targets","GET",null,(data,error)->activity.runOnUiThread(()->{
                if(!"dashboard".equals(section))return;
                if(error!=null&&!error.trim().isEmpty()||data==null||!data.optBoolean("ok",false)){
                    card.setConnectionState("SYNC FAILED · SAVED SNAPSHOT",true);
                    return;
                }
                preferences.edit().putString("snapshot",data.toString()).apply();
                card.setData(data);
                card.setConnectionState("SYNCED · "+data.optString("date",today())+" · PKT",false);
            }));
        }
    }


    /** Shared Official task workflow with an Android Keystore-encrypted offline snapshot. */
    private void addNativeOperationsDeskCard() {
        JSONObject profile=currentStaffProfile();
        String role=profile.optString("role","").trim();
        if(role.isEmpty()||"game_only".equalsIgnoreCase(role))return;

        String cacheIdentity=profile.optString("workspace_owner_id",
                profile.optString("user_id",profile.optString("email",""))).trim();
        String cacheScope=cacheIdentity.isEmpty()?"unavailable":
                java.util.UUID.nameUUIDFromBytes(cacheIdentity.getBytes(StandardCharsets.UTF_8)).toString();
        SharedPreferences preferences=activity.getSharedPreferences(
                "pt_operations_desk_cache_"+cacheScope,Context.MODE_PRIVATE);
        JSONObject cached=new JSONObject();
        try {
            String protectedSnapshot=preferences.getString("snapshot","");
            if(!protectedSnapshot.isEmpty())cached=new JSONObject(LocalDataCipher.decrypt(protectedSnapshot));
        } catch(Exception ignored) { cached=new JSONObject(); }

        final PrimeOperationsDeskView[] cardRef=new PrimeOperationsDeskView[1];
        PrimeOperationsDeskView card=new PrimeOperationsDeskView(activity,cached,
                new PrimeOperationsDeskView.Actions() {
            private void setStatus(String value,boolean warning) {
                if(cardRef[0]!=null)cardRef[0].setConnectionState(value,warning);
            }
            private void applySnapshot(JSONObject response,String successLabel) {
                if(response==null||!response.optBoolean("ok",false)) {
                    setStatus(response==null?"SYNC FAILED · SAVED SNAPSHOT":
                            response.optString("error","SYNC FAILED · SAVED SNAPSHOT"),true);
                    return;
                }
                JSONObject snapshot=response.optJSONObject("snapshot");
                if(snapshot==null)snapshot=response;
                if(!snapshot.optBoolean("ok",false)) {
                    setStatus("SYNC FAILED · SAVED SNAPSHOT",true);
                    return;
                }
                try {
                    preferences.edit().putString("snapshot",LocalDataCipher.encrypt(snapshot.toString())).apply();
                } catch(Exception encryptionError) {
                    setStatus("LIVE DATA LOADED · OFFLINE CACHE NOT SAVED",true);
                }
                if(cardRef[0]!=null)cardRef[0].setData(snapshot);
                setStatus(successLabel,false);
            }

            @Override public void refresh() {
                if(remoteAction==null||!androidOnline()) {
                    setStatus("OFFLINE · ENCRYPTED SAVED SNAPSHOT",true);
                    return;
                }
                setStatus("SYNCING OFFICIAL TASKS",false);
                remoteAction.request("/api/operations-tasks","GET",null,(data,error)->activity.runOnUiThread(()->{
                    if(!"dashboard".equals(section))return;
                    if(error!=null&&!error.trim().isEmpty()) {
                        setStatus("SYNC FAILED · ENCRYPTED SNAPSHOT KEPT",true);
                        return;
                    }
                    applySnapshot(data,"TASKS SYNCED");
                }));
            }

            @Override public void create(JSONObject task) {
                if(remoteAction==null||!androidOnline()) {
                    setStatus("CONNECT TO ASSIGN A TASK",true);
                    Toast.makeText(activity,"Connect to the internet before assigning a task.",Toast.LENGTH_LONG).show();
                    return;
                }
                setStatus("SAVING TASK ASSIGNMENT",false);
                remoteAction.request("/api/operations-tasks","POST",task,(data,error)->activity.runOnUiThread(()->{
                    if(!"dashboard".equals(section))return;
                    if(error!=null&&!error.trim().isEmpty()) {
                        setStatus(error,true);
                        Toast.makeText(activity,error,Toast.LENGTH_LONG).show();
                        return;
                    }
                    applySnapshot(data,"TASK ASSIGNED");
                    Toast.makeText(activity,"Task assigned. Business ledgers were not changed.",Toast.LENGTH_LONG).show();
                }));
            }

            @Override public void update(long taskId,int version,String action,String note,String assigneeUserId) {
                if(remoteAction==null||!androidOnline()) {
                    setStatus("CONNECT TO UPDATE THIS TASK",true);
                    return;
                }
                JSONObject request=new JSONObject();
                try {
                    request.put("task_id",taskId);
                    request.put("version",version);
                    request.put("action",action);
                    request.put("note",note==null?"":note);
                    if(assigneeUserId!=null&&!assigneeUserId.trim().isEmpty())
                        request.put("assigned_to_user_id",assigneeUserId);
                } catch(Exception ignored) {}
                setStatus("SAVING TASK UPDATE",false);
                remoteAction.request("/api/operations-tasks","PATCH",request,(data,error)->activity.runOnUiThread(()->{
                    if(!"dashboard".equals(section))return;
                    if(error!=null&&!error.trim().isEmpty()) {
                        setStatus(error,true);
                        Toast.makeText(activity,error,Toast.LENGTH_LONG).show();
                        return;
                    }
                    applySnapshot(data,"TASK UPDATED");
                    Toast.makeText(activity,"Task workflow updated.",Toast.LENGTH_SHORT).show();
                }));
            }
        });
        cardRef[0]=card;
        LinearLayout.LayoutParams cardLp=new LinearLayout.LayoutParams(-1,-2);
        cardLp.topMargin=dp(12);
        cardLp.bottomMargin=dp(5);
        body.addView(card,cardLp);

        card.setConnectionState(androidOnline()?"SAVED SNAPSHOT · REFRESHING":"OFFLINE · ENCRYPTED SAVED SNAPSHOT",!androidOnline());
        if(androidOnline()&&remoteAction!=null) {
            remoteAction.request("/api/operations-tasks","GET",null,(data,error)->activity.runOnUiThread(()->{
                if(!"dashboard".equals(section))return;
                if(error!=null&&!error.trim().isEmpty()||data==null||!data.optBoolean("ok",false)) {
                    card.setConnectionState("SYNC FAILED · ENCRYPTED SNAPSHOT KEPT",true);
                    return;
                }
                try {
                    preferences.edit().putString("snapshot",LocalDataCipher.encrypt(data.toString())).apply();
                } catch(Exception encryptionError) {
                    card.setConnectionState("LIVE TASKS LOADED · OFFLINE CACHE NOT SAVED",true);
                }
                card.setData(data);
                card.setConnectionState("SYNCED · OFFICIAL TASKS",false);
            }));
        }
    }

    /** Owner-approved, read-only AI review. The Official API re-checks every permission server-side. */

    /** Shared, read-only operational alerts and percentages from the Official Business Health API. */
    private void addNativeBusinessHealthCard() {
        JSONObject profile=currentStaffProfile();
        String role=profile.optString("role","").trim();
        if(role.isEmpty()||PrimeAccessPolicy.isGameOnly(role))return;
        boolean visible=isOwner()||"owner_assistant".equals(role)||allowed("products")||allowed("warehouse")
                ||allowed("cash_memos")||allowed("payments")||allowed("reports")||allowed("expenses")
                ||allowed("tasks");
        if(!visible)return;

        String cacheIdentity=profile.optString("workspace_owner_id","").trim()+"|"+
                profile.optString("user_id",profile.optString("email","")).trim()+"|"+role+"|"+
                profile.optString("branch_id","").trim();
        String cacheScope=java.util.UUID.nameUUIDFromBytes(cacheIdentity.getBytes(StandardCharsets.UTF_8)).toString();
        SharedPreferences preferences=activity.getSharedPreferences(
                "pt_business_health_cache_"+cacheScope,Context.MODE_PRIVATE);
        JSONObject cached=new JSONObject();
        try {
            String protectedSnapshot=preferences.getString("snapshot","");
            if(!protectedSnapshot.isEmpty())cached=new JSONObject(LocalDataCipher.decrypt(protectedSnapshot));
        }catch(Exception ignored){cached=new JSONObject();}

        final PrimeBusinessHealthView[] cardRef=new PrimeBusinessHealthView[1];
        PrimeBusinessHealthView card=new PrimeBusinessHealthView(activity,cached,new PrimeBusinessHealthView.Actions(){
            @Override public void refresh() {
                if(remoteAction==null||!androidOnline()){
                    if(cardRef[0]!=null)cardRef[0].setConnection("OFFLINE · ENCRYPTED SAVED BUSINESS SNAPSHOT",true);
                    return;
                }
                if(cardRef[0]!=null)cardRef[0].setConnection("VERIFYING LIVE BUSINESS RECORDS",false);
                remoteAction.request("/api/business-health","GET",null,(data,error)->activity.runOnUiThread(()->{
                    if(!"dashboard".equals(section))return;
                    if(error!=null&&!error.trim().isEmpty()||data==null||!data.optBoolean("ok",false)){
                        if(cardRef[0]!=null)cardRef[0].setConnection("LIVE CHECK FAILED · SAVED SNAPSHOT KEPT",true);
                        return;
                    }
                    try {
                        preferences.edit().putString("snapshot",LocalDataCipher.encrypt(data.toString())).apply();
                    }catch(Exception encryptionError){
                        if(cardRef[0]!=null)cardRef[0].setConnection("LIVE DATA LOADED · OFFLINE CACHE NOT SAVED",true);
                    }
                    if(cardRef[0]!=null){
                        cardRef[0].setData(data);
                        cardRef[0].setConnection("SYNCED · OFFICIAL BUSINESS RECORDS",false);
                    }
                }));
            }

            @Override public void createFollowUp(JSONObject alert) {
                if(remoteAction==null||!androidOnline()) {
                    Toast.makeText(activity,"Connect to assign a follow-up task.",Toast.LENGTH_LONG).show();
                    return;
                }
                remoteAction.request("/api/operations-tasks","GET",null,(taskData,taskError)->activity.runOnUiThread(()->{
                    if(taskError!=null&&!taskError.trim().isEmpty()||taskData==null||!taskData.optBoolean("ok",false)) {
                        Toast.makeText(activity,taskError==null?"Operations Desk is unavailable.":taskError,Toast.LENGTH_LONG).show();
                        return;
                    }
                    if(!taskData.optBoolean("can_manage",false)) {
                        Toast.makeText(activity,"Your account can review alerts but cannot assign tasks.",Toast.LENGTH_LONG).show();
                        return;
                    }
                    JSONArray branchRows=taskData.optJSONArray("branches");
                    JSONArray assigneeRows=taskData.optJSONArray("assignees");
                    final java.util.ArrayList<JSONObject> branchOptions=new java.util.ArrayList<>();
                    final java.util.ArrayList<JSONObject> allAssignees=new java.util.ArrayList<>();
                    if(branchRows!=null)for(int i=0;i<branchRows.length();i++){
                        JSONObject item=branchRows.optJSONObject(i);if(item!=null)branchOptions.add(item);
                    }
                    if(assigneeRows!=null)for(int i=0;i<assigneeRows.length();i++){
                        JSONObject item=assigneeRows.optJSONObject(i);if(item!=null)allAssignees.add(item);
                    }
                    if(branchOptions.isEmpty()||allAssignees.isEmpty()) {
                        Toast.makeText(activity,"No active branch or eligible employee is available.",Toast.LENGTH_LONG).show();
                        return;
                    }

                    LinearLayout form=new LinearLayout(activity);
                    form.setOrientation(LinearLayout.VERTICAL);
                    form.setPadding(dp(18),dp(8),dp(18),dp(3));
                    TextView intro=new TextView(activity);
                    intro.setText("Convert this verified Business Health alert into an assigned Operations Desk task. The original business record will remain unchanged.");
                    intro.setTextColor(0xFF587078);intro.setTextSize(12);
                    form.addView(intro);

                    EditText taskTitle=new EditText(activity);
                    taskTitle.setSingleLine(true);
                    taskTitle.setText("Follow-up: "+alert.optString("title","Business alert"));
                    taskTitle.setHint("Task title");
                    taskTitle.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(140)});
                    form.addView(taskTitle);

                    EditText description=new EditText(activity);
                    description.setGravity(Gravity.TOP);
                    description.setMinLines(3);
                    description.setMaxLines(5);
                    description.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                            |android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                            |android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
                    description.setText(alert.optString("message","Review the source record.")+
                            "\nRecommended action: "+alert.optString("next_step","Review the source record.")+
                            "\nSource: Business Health · "+alert.optString("id","alert"));
                    description.setHint("Action details");
                    description.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(1500)});
                    form.addView(description);

                    TextView branchLabel=new TextView(activity);
                    branchLabel.setText("ASSIGNMENT BRANCH");branchLabel.setTextColor(0xFF355660);
                    branchLabel.setTextSize(10);branchLabel.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
                    form.addView(branchLabel);
                    Spinner branchSpinner=new Spinner(activity);
                    java.util.ArrayList<String> branchLabels=new java.util.ArrayList<>();
                    for(JSONObject branch:branchOptions)branchLabels.add(branch.optString("branch_name",branch.optString("branch_code","Branch")));
                    branchSpinner.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,branchLabels));
                    form.addView(branchSpinner);

                    TextView assigneeLabel=new TextView(activity);
                    assigneeLabel.setText("ASSIGN TO EMPLOYEE");assigneeLabel.setTextColor(0xFF355660);
                    assigneeLabel.setTextSize(10);assigneeLabel.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
                    form.addView(assigneeLabel);
                    Spinner assigneeSpinner=new Spinner(activity);
                    final java.util.ArrayList<JSONObject> visibleAssignees=new java.util.ArrayList<>();
                    form.addView(assigneeSpinner);

                    Runnable updateAssignees=()->{
                        int selected=branchSpinner.getSelectedItemPosition();
                        if(selected<0||selected>=branchOptions.size())return;
                        long branchId=branchOptions.get(selected).optLong("id",-1);
                        visibleAssignees.clear();
                        for(JSONObject person:allAssignees)
                            if(person.optLong("branch_id",-2)==branchId)visibleAssignees.add(person);
                        java.util.ArrayList<String> labels=new java.util.ArrayList<>();
                        for(JSONObject person:visibleAssignees)
                            labels.add(person.optString("display_name",person.optString("staff_code",person.optString("user_id")))+
                                    " · "+person.optString("role","employee"));
                        assigneeSpinner.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,labels));
                    };
                    int preferredBranch=profile.optInt("branch_id",0),preferredIndex=0;
                    for(int i=0;i<branchOptions.size();i++)if(branchOptions.get(i).optInt("id",0)==preferredBranch)preferredIndex=i;
                    branchSpinner.setSelection(preferredIndex);
                    updateAssignees.run();
                    branchSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
                        @Override public void onItemSelected(AdapterView<?> parent,View view,int position,long id){updateAssignees.run();}
                        @Override public void onNothingSelected(AdapterView<?> parent){}
                    });

                    AlertDialog dialog=new AlertDialog.Builder(activity)
                            .setTitle("Create Business Follow-up")
                            .setView(new ScrollView(activity){{addView(form);}})
                            .setNegativeButton("Cancel",(d,w)->{})
                            .setPositiveButton("Create & assign",null)
                            .create();
                    dialog.setOnShowListener(ignored->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
                        String title=taskTitle.getText().toString().trim();
                        String details=description.getText().toString().trim();
                        int branchIndex=branchSpinner.getSelectedItemPosition();
                        int assigneeIndex=assigneeSpinner.getSelectedItemPosition();
                        if(title.length()<2||details.isEmpty()||branchIndex<0||assigneeIndex<0||assigneeIndex>=visibleAssignees.size()){
                            Toast.makeText(activity,"Enter task details and choose an employee in the selected branch.",Toast.LENGTH_LONG).show();
                            return;
                        }
                        JSONObject body=new JSONObject();
                        String alertCategory=alert.optString("category","general");
                        String category="general";
                        if("inventory".equals(alertCategory))category="warehouse";
                        else if("purchasing".equals(alertCategory))category="purchasing";
                        else if("collections".equals(alertCategory))category="sales";
                        else if("controls".equals(alertCategory))category="finance";
                        String severity=alert.optString("severity","medium");
                        String priority="critical".equals(severity)?"urgent":"high".equals(severity)?"high":"normal";
                        try{
                            body.put("title",title);body.put("description",details);
                            body.put("category",category);body.put("priority",priority);
                            body.put("branch_id",branchOptions.get(branchIndex).optLong("id"));
                            body.put("assigned_to_user_id",visibleAssignees.get(assigneeIndex).optString("user_id"));
                            body.put("due_at",JSONObject.NULL);
                        }catch(Exception ignoredBuild){}
                        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
                        remoteAction.request("/api/operations-tasks","POST",body,(created,error)->activity.runOnUiThread(()->{
                            if(error!=null&&!error.trim().isEmpty()||created==null||!created.optBoolean("ok",false)){
                                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                                Toast.makeText(activity,error==null?"Task could not be created.":error,Toast.LENGTH_LONG).show();
                                return;
                            }
                            dialog.dismiss();
                            if(cardRef[0]!=null)cardRef[0].setConnection("FOLLOW-UP TASK CREATED · REFRESHING ALERTS",false);
                            Toast.makeText(activity,"Follow-up task assigned and recorded in the audit history.",Toast.LENGTH_LONG).show();
                            remoteAction.request("/api/business-health","GET",null,(fresh,freshError)->activity.runOnUiThread(()->{
                                if("dashboard".equals(section)&&freshError==null&&fresh!=null&&fresh.optBoolean("ok",false)){
                                    try{preferences.edit().putString("snapshot",LocalDataCipher.encrypt(fresh.toString())).apply();}catch(Exception ignoredCache){}
                                    if(cardRef[0]!=null){cardRef[0].setData(fresh);cardRef[0].setConnection("SYNCED · FOLLOW-UP TASK ASSIGNED",false);}
                                }
                            }));
                        }));
                    }));
                    dialog.show();
                }));
            }

            @Override public void openSection(String target) {
                if(target==null||target.trim().isEmpty())return;
                switch(target){
                    case "warehouse": if(canOpenSection("warehouse"))render("warehouse"); break;
                    case "invoices": if(canOpenSection("invoices"))render("invoices"); break;
                    case "cash": if(canOpenSection("invoices"))render("invoices"); break;
                    case "suppliers": if(canOpenSection("suppliers"))render("suppliers"); break;
                    case "reports": if(canOpenSection("reports"))render("reports"); break;
                    case "operations": if(canOpenSection("dashboard"))render("dashboard"); break;
                    case "tasks": if(canOpenSection("dashboard"))render("dashboard"); break;
                    case "expenses": if(canOpenSection("expenses"))render("expenses"); break;
                    default: break;
                }
            }
        });
        cardRef[0]=card;
        LinearLayout.LayoutParams cardLp=new LinearLayout.LayoutParams(-1,-2);
        cardLp.topMargin=dp(12);
        cardLp.bottomMargin=dp(5);
        body.addView(card,cardLp);
        if(androidOnline()&&remoteAction!=null){
            card.setConnection("SAVED SNAPSHOT · REFRESHING OFFICIAL DATA",false);
            remoteAction.request("/api/business-health","GET",null,(data,error)->activity.runOnUiThread(()->{
                if(!"dashboard".equals(section))return;
                if(error!=null&&!error.trim().isEmpty()||data==null||!data.optBoolean("ok",false)){
                    card.setConnection("LIVE CHECK UNAVAILABLE · SAVED SNAPSHOT KEPT",true);
                    return;
                }
                try{
                    preferences.edit().putString("snapshot",LocalDataCipher.encrypt(data.toString())).apply();
                }catch(Exception encryptionError){
                    card.setConnection("LIVE DATA LOADED · OFFLINE CACHE NOT SAVED",true);
                }
                card.setData(data);
                card.setConnection("SYNCED · OFFICIAL BUSINESS RECORDS",false);
            }));
        }else{
            card.setConnection("OFFLINE · ENCRYPTED SAVED BUSINESS SNAPSHOT",true);
        }
    }

    private void addNativeBusinessIntelligenceCard() {
        JSONObject profile=currentStaffProfile();
        String role=profile.optString("role","");
        if(!hasConfirmedBusinessAccess(profile)||PrimeAccessPolicy.isGameOnly(role))return;
        if(!(allowed("reports")||allowed("cash_memos")||allowed("payments")
                ||allowed("products")||allowed("warehouse")))return;

        LinearLayout panel=new LinearLayout(activity);
        panel.setOrientation(VERTICAL);
        panel.setPadding(dp(14),dp(13),dp(14),dp(13));
        panel.setBackground(gradient(0xFF102F45,0xFF145D5A,17,0x88D9B77B));
        panel.setElevation(dp(4));

        TextView kicker=new TextView(activity);
        kicker.setText("PRIME TRADE  ·  BUSINESS INTELLIGENCE");
        kicker.setTextColor(0xFFFFDDA0);
        kicker.setTextSize(8);
        kicker.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        kicker.setLetterSpacing(.10f);
        panel.addView(kicker);

        TextView title=new TextView(activity);
        title.setText("AI Business Review");
        title.setTextColor(Color.WHITE);
        title.setTextSize(16);
        title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        LinearLayout.LayoutParams titleLp=new LinearLayout.LayoutParams(-1,-2);
        titleLp.topMargin=dp(4);
        panel.addView(title,titleLp);

        TextView detail=new TextView(activity);
        detail.setText("Read-only analysis of your approved sales, receivables, stock and purchasing data. It never edits a bill, payment or stock record.");
        detail.setTextColor(0xFFE1ECE8);
        detail.setTextSize(9);
        detail.setLineSpacing(dp(2),1f);
        LinearLayout.LayoutParams detailLp=new LinearLayout.LayoutParams(-1,-2);
        detailLp.topMargin=dp(4);
        panel.addView(detail,detailLp);

        TextView result=new TextView(activity);
        result.setText("Generate a review to see evidence-based business observations and safe next steps.");
        result.setTextColor(0xFF173247);
        result.setTextSize(10);
        result.setLineSpacing(dp(3),1f);
        result.setPadding(dp(11),dp(10),dp(11),dp(10));
        result.setBackground(round(0xFFF4F7F5,12));
        result.setContentDescription("Read-only PRIME TRADE AI business review result");
        LinearLayout.LayoutParams resultLp=new LinearLayout.LayoutParams(-1,-2);
        resultLp.topMargin=dp(10);
        panel.addView(result,resultLp);

        TextView scope=new TextView(activity);
        scope.setText("Only Owner-approved modules are sent to the analysis service. No business records are changed.");
        scope.setTextColor(0xFFC8DDD7);
        scope.setTextSize(8);
        scope.setLineSpacing(dp(2),1f);
        LinearLayout.LayoutParams scopeLp=new LinearLayout.LayoutParams(-1,-2);
        scopeLp.topMargin=dp(7);
        panel.addView(scope,scopeLp);

        Button generate=primaryButton("Generate AI business review");
        LinearLayout.LayoutParams buttonLp=new LinearLayout.LayoutParams(-1,dp(46));
        buttonLp.topMargin=dp(10);
        panel.addView(generate,buttonLp);
        generate.setOnClickListener(v->{
            if(remoteAction==null||!androidOnline()){
                result.setText("Connect to the internet to request the live AI review. Your saved business records remain unchanged.");
                return;
            }
            generate.setEnabled(false);
            generate.setText("Analyzing approved business data…");
            result.setText("Checking the latest permitted business aggregates. This is a read-only request.");
            remoteAction.request("/api/business-assistant","POST",new JSONObject(),(data,error)->activity.runOnUiThread(()->{
                if(!"dashboard".equals(section))return;
                generate.setEnabled(true);
                generate.setText("Generate AI business review");
                if(error!=null&&!error.trim().isEmpty()||data==null||!data.optBoolean("ok",false)){
                    String message=error!=null&&!error.trim().isEmpty()?error:
                            data==null?"The AI review returned no response.":data.optString("error","The AI review could not be completed.");
                    result.setText("AI review unavailable: "+message);
                    return;
                }
                String analysis=data.optString("analysis","").trim();
                if(analysis.isEmpty()){
                    result.setText("The AI service returned an empty review. Retry after checking the connection.");
                    return;
                }
                result.setText(analysis);
                JSONObject metrics=data.optJSONObject("metrics");
                JSONObject integrity=metrics==null?null:metrics.optJSONObject("integrity");
                if(integrity!=null){
                    scope.setText("SCOPE · "+data.optString("scope","Owner-approved modules")
                            +" · Integrity indicators: "+integrity.optInt("invoice_mismatches",0)+" invoice, "
                            +integrity.optInt("supplier_bill_mismatches",0)+" supplier-bill, "
                            +integrity.optInt("stock_mismatches",0)+" stock. Aggregate-only; review manually.");
                }else{
                    scope.setText("SCOPE · "+data.optString("scope","Owner-approved modules")
                            +" · Reconciliation details are not included in this account's Reports permission.");
                }
            }));
        });
        LinearLayout.LayoutParams panelLp=new LinearLayout.LayoutParams(-1,-2);
        panelLp.topMargin=dp(12);
        panelLp.bottomMargin=dp(8);
        body.addView(panel,panelLp);
    }

    private LinearLayout quickAction(String glyph,String label,String description,boolean enabled,Runnable action) {
        LinearLayout item=new LinearLayout(activity);
        item.setOrientation(VERTICAL);
        item.setGravity(Gravity.CENTER);
        item.setPadding(dp(4),dp(8),dp(4),dp(8));
        android.graphics.drawable.GradientDrawable surface=gradient(
                enabled?0xFFFFFFFF:0xFFF2F5F8,
                enabled?0xFFF2F7FA:0xFFEDF1F4,17,
                enabled?0xFFD6E2EA:0xFFE2E8ED);
        item.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x263B7892),surface,null));
        item.setElevation(enabled?dp(3):0);
        item.setMinimumHeight(dp(68));
        View accentLine=new View(activity);
        accentLine.setBackground(gradient(enabled?0xFF19A58F:0xFF9AA4AE,
                enabled?0xFFD6AA61:0xFFC2CBD2,3,0));
        LinearLayout.LayoutParams accentLp=new LinearLayout.LayoutParams(dp(28),dp(3));
        accentLp.bottomMargin=dp(3);
        item.addView(accentLine,accentLp);
        SmartIconView icon=new SmartIconView(activity,glyph,enabled?0xFF8F6A31:0xFF9AA4AE,
                enabled?0xFFFFF6E6:0xFFF2F5F8);
        item.addView(icon,new LinearLayout.LayoutParams(dp(31),dp(31)));
        TextView title=new TextView(activity);
        title.setText(label);
        title.setTextColor(enabled?NAVY:0xFF87929D);
        title.setTextSize(9);
        title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        title.setMaxLines(2);
        item.addView(title,new LinearLayout.LayoutParams(-1,-2));
        item.setContentDescription(description+(enabled?"":" — not enabled for this account"));
        item.setFocusable(true);
        item.setClickable(true);
        item.setAlpha(enabled?1f:.62f);
        item.setOnClickListener(v->{
            if(!enabled){
                Toast.makeText(activity,"Your PRIME TRADE Owner has not enabled this module.",Toast.LENGTH_LONG).show();
                return;
            }
            if(hapticsEnabled())v.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
            action.run();
        });
        return item;
    }

    private LinearLayout moduleTile(String glyph,String label,int accent,String page,String permission) {
        boolean enabled=permission==null||permission.isEmpty()||allowed(permission);
        LinearLayout tile=new LinearLayout(activity);
        tile.setOrientation(VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setPadding(dp(6),dp(8),dp(6),dp(9));
        tile.setMinimumHeight(dp(106));
        android.graphics.drawable.GradientDrawable tileSurface=gradient(
                enabled?0xFFFFFFFF:0xFFF4F6F8,
                enabled?0xFFF1F6F9:0xFFEEF1F4,18,
                enabled?PrimeGameUi.blend(accent,0xFFDCE5ED,.54f):0xFFE2E7EC);
        tile.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x243B7892),tileSurface,null));
        tile.setElevation(enabled?dp(2):0);
        View accentRail=new View(activity);
        accentRail.setBackground(gradient(enabled?accent:0xFF9AA4AE,
                enabled?PrimeGameUi.blend(accent,Color.WHITE,.35f):0xFFC4CCD3,3,0));
        tile.addView(accentRail,new LinearLayout.LayoutParams(dp(36),dp(3)));
        SmartIconView icon=new SmartIconView(activity,glyph,Color.WHITE,
                enabled?accent:0xFF9AA4AE);
        LinearLayout.LayoutParams iconLp=new LinearLayout.LayoutParams(dp(45),dp(45));
        iconLp.topMargin=dp(3);
        tile.addView(icon,iconLp);
        TextView title=new TextView(activity);
        title.setText(label);
        title.setTextColor(enabled?NAVY:0xFF89939E);
        title.setTextSize(10.5f);
        title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        title.setMaxLines(2);
        LinearLayout.LayoutParams titleLp=new LinearLayout.LayoutParams(-1,-2);
        titleLp.topMargin=dp(7);
        tile.addView(title,titleLp);
        tile.setAlpha(enabled?1f:.66f);
        tile.setContentDescription(label+(enabled?" module":" module, access not assigned"));
        tile.setFocusable(true);
        tile.setClickable(true);
        tile.setOnClickListener(v->{
            if(!enabled){
                Toast.makeText(activity,"Your PRIME TRADE Owner has not enabled "+label+".",Toast.LENGTH_LONG).show();
                return;
            }
            if(hapticsEnabled())v.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
            render(page);
        });
        return tile;
    }

    private void addWeeklySalesTrend(JSONArray invoices) {
        Calendar base=Calendar.getInstance(TimeZone.getTimeZone("Asia/Karachi"));
        String[] labels=new String[7];
        double[] totals=new double[7];
        Map<String,Integer> indexByDate=new HashMap<>();
        SimpleDateFormat dayLabel=new SimpleDateFormat("EEE",Locale.ENGLISH);
        dayLabel.setTimeZone(TimeZone.getTimeZone("Asia/Karachi"));
        for(int i=0;i<7;i++){
            Calendar day=(Calendar)base.clone();
            day.add(Calendar.DAY_OF_YEAR,i-6);
            String key=dateFormat().format(day.getTime());
            labels[i]=dayLabel.format(day.getTime());
            indexByDate.put(key,i);
        }
        for(int i=0;i<invoices.length();i++){
            JSONObject invoice=invoices.optJSONObject(i);
            if(invoice==null)continue;
            Integer index=indexByDate.get(dateOf(invoice,"invoices"));
            if(index!=null){
                double amount=invoice.optDouble("total");
                if(Double.isFinite(amount)&&amount>0)totals[index]+=amount;
            }
        }

        cardTitle("Sales trend · last 7 days");
        LinearLayout card=new LinearLayout(activity);
        card.setOrientation(VERTICAL);
        card.setPadding(dp(13),dp(10),dp(13),dp(8));
        card.setBackground(outlined(Color.WHITE,16,0xFFE2E8EF));
        card.setElevation(dp(2));

        LinearLayout heading=new LinearLayout(activity);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        SmartIconView trendIcon=new SmartIconView(activity,"chart",0xFF8A6732,0xFFFFF6E6);
        heading.addView(trendIcon,new LinearLayout.LayoutParams(dp(29),dp(29)));
        TextView title=new TextView(activity);
        title.setText("Daily invoice sales");
        title.setTextColor(NAVY);
        title.setTextSize(11);
        title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        LinearLayout.LayoutParams titleLp=new LinearLayout.LayoutParams(0,-2,1);
        titleLp.leftMargin=dp(8);
        heading.addView(title,titleLp);
        TextView currency=new TextView(activity);
        currency.setText("PKR");
        currency.setTextColor(0xFF866631);
        currency.setTextSize(9);
        currency.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        heading.addView(currency);
        card.addView(heading);

        TextView caption=new TextView(activity);
        caption.setText(store.pendingCount()>0
                ?"Cached invoice snapshot · includes entries awaiting Official sync"
                :"Cached invoice snapshot · dates use Asia/Karachi");
        caption.setTextColor(MUTED);
        caption.setTextSize(9);
        LinearLayout.LayoutParams captionLp=new LinearLayout.LayoutParams(-1,-2);
        captionLp.topMargin=dp(4);
        card.addView(caption,captionLp);

        SalesTrendView chart=new SalesTrendView(activity,labels,totals);
        card.addView(chart,new LinearLayout.LayoutParams(-1,dp(126)));
        LinearLayout.LayoutParams cardLp=new LinearLayout.LayoutParams(-1,-2);
        cardLp.bottomMargin=dp(5);
        body.addView(card,cardLp);
    }


    private void renderProfile() {
        JSONObject profile=currentStaffProfile();
        String displayName=profile.optString("display_name",
                profile.optString("full_name",profile.optString("name","PRIME TRADE Member")));
        if(displayName.trim().isEmpty())displayName="PRIME TRADE Member";
        String email=profile.optString("email","Not available");
        String appId=profile.optString("app_id","");
        String phone=profile.optString("phone","");
        String avatarUrl=profile.optString("avatar_url","");

        heading("My profile","Manage your own name, phone number and photo directly from this Android app.");

        LinearLayout account=new LinearLayout(activity);
        account.setOrientation(HORIZONTAL);
        account.setGravity(Gravity.CENTER_VERTICAL);
        account.setPadding(dp(14),dp(13),dp(12),dp(13));
        account.setBackground(gradient(0xFF173744,0xFF28515A,17,0x55CBA568));

        FrameLayout avatarFrame=new FrameLayout(activity);
        avatarFrame.setBackground(round(0xFFFFE6A8,17));
        avatarFrame.setClipToOutline(true);
        ImageView avatarPhoto=new ImageView(activity);
        avatarPhoto.setScaleType(ImageView.ScaleType.CENTER_CROP);
        avatarPhoto.setVisibility(View.GONE);
        TextView avatarFallback=new TextView(activity);
        String[] nameParts=displayName.trim().split("\\s+");
        String initials=nameParts.length>1
                ?nameParts[0].substring(0,1)+nameParts[nameParts.length-1].substring(0,1)
                :displayName.substring(0,1);
        avatarFallback.setText(initials.toUpperCase(Locale.ROOT));
        avatarFallback.setTextColor(0xFF08265F);
        avatarFallback.setTextSize(18);
        avatarFallback.setGravity(Gravity.CENTER);
        avatarFallback.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        avatarFrame.addView(avatarPhoto,new FrameLayout.LayoutParams(-1,-1));
        avatarFrame.addView(avatarFallback,new FrameLayout.LayoutParams(-1,-1));
        account.addView(avatarFrame,new LinearLayout.LayoutParams(dp(62),dp(62)));
        if(!avatarUrl.trim().isEmpty())loadProfilePhoto(avatarPhoto,avatarFallback,avatarUrl);

        LinearLayout info=new LinearLayout(activity);
        info.setOrientation(VERTICAL);
        info.setPadding(dp(11),0,dp(5),0);
        TextView name=new TextView(activity);
        name.setText(displayName);
        name.setTextColor(Color.WHITE);
        name.setTextSize(15);
        name.setMaxLines(2);
        name.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        TextView appIdentity=new TextView(activity);
        appIdentity.setText("PRIME TRADE ID  ·  "+(appId.isEmpty()?"Sync to load":appId));
        appIdentity.setTextColor(0xFFFFE2A2);
        appIdentity.setTextSize(9);
        info.addView(name);
        info.addView(appIdentity);
        LinearLayout.LayoutParams profileRankLp=new LinearLayout.LayoutParams(-2,-2);
        profileRankLp.topMargin=dp(6);
        info.addView(createRankBadge(profile),profileRankLp);
        account.addView(info,new LinearLayout.LayoutParams(0,-2,1));
        body.addView(account);

        Button changePhoto=smallButton("✦  Change profile photo");
        LinearLayout.LayoutParams photoLp=new LinearLayout.LayoutParams(-1,dp(43));
        photoLp.topMargin=dp(8);
        photoLp.bottomMargin=dp(8);
        body.addView(changePhoto,photoLp);
        changePhoto.setOnClickListener(v->{
            if(!androidOnline()){
                Toast.makeText(activity,"Connect to the internet to update your profile photo. Other saved records are not affected.",Toast.LENGTH_LONG).show();
                return;
            }
            changePhoto.setEnabled(false);
            if(profilePhotoAction==null){
                changePhoto.setEnabled(true);
                Toast.makeText(activity,"Photo upload is not available in this app build.",Toast.LENGTH_LONG).show();
                return;
            }
            profilePhotoAction.choose((url,error)->{
                changePhoto.setEnabled(true);
                if(error!=null&&!error.isEmpty()){
                    Toast.makeText(activity,error,Toast.LENGTH_LONG).show();
                    return;
                }
                if(url==null||url.trim().isEmpty()){
                    Toast.makeText(activity,"Official did not return a profile photo URL.",Toast.LENGTH_LONG).show();
                    return;
                }
                jsonPut(profile,"avatar_url",url);
                JSONObject cachedResponse=new JSONObject();
                jsonPut(cachedResponse,"profile",profile);
                saveProfileCache(cachedResponse);
                Toast.makeText(activity,"Profile photo updated successfully.",Toast.LENGTH_LONG).show();
                render("profile");
            });
        });

        cardTitle("EDIT YOUR PROFILE");
        LinearLayout editBox=formBox();
        EditText editableName=field(editBox,"Full name *",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        editableName.setText(displayName);
        EditText editablePhone=field(editBox,"Phone number",InputType.TYPE_CLASS_PHONE);
        editablePhone.setText(phone);
        TextView editNote=new TextView(activity);
        editNote.setText("Your email and PRIME TRADE App ID are protected account identifiers. Contact business support if either one needs a correction.");
        editNote.setTextColor(MUTED);
        editNote.setTextSize(9);
        editNote.setLineSpacing(dp(2),1f);
        LinearLayout.LayoutParams noteLp=new LinearLayout.LayoutParams(-1,-2);
        noteLp.topMargin=dp(2);
        editBox.addView(editNote,noteLp);
        LinearLayout.LayoutParams editLp=new LinearLayout.LayoutParams(-1,-2);
        editLp.bottomMargin=dp(7);
        body.addView(editBox,editLp);
        TextView saveStatus=new TextView(activity);
        saveStatus.setText(androidOnline()?"Changes are saved to the Official PRIME TRADE workspace.":"Connect to the internet before saving profile details.");
        saveStatus.setTextColor(MUTED);
        saveStatus.setTextSize(9);
        body.addView(saveStatus);
        Button save=primaryButton("✓  Save profile changes");
        body.addView(save);
        save.setEnabled(androidOnline());
        save.setOnClickListener(v->{
            String updatedName=text(editableName).trim(),updatedPhone=text(editablePhone).trim();
            if(updatedName.isEmpty()){
                editableName.setError("Your name is required.");
                editableName.requestFocus();
                return;
            }
            if(!androidOnline()){
                saveStatus.setText("No internet connection. Profile changes were not submitted.");
                saveStatus.setTextColor(0xFFB04E43);
                return;
            }
            JSONObject payload=new JSONObject();
            jsonPut(payload,"display_name",updatedName);
            jsonPut(payload,"phone",updatedPhone);
            save.setEnabled(false);
            save.setText("Saving to Official…");
            saveStatus.setText("Updating your secure PRIME TRADE employee profile…");
            remoteAction.request("/api/staff/profile","POST",payload,(data,error)->{
                save.setEnabled(true);
                save.setText("✓  Save profile changes");
                if(error!=null&&!error.isEmpty()||data==null){
                    saveStatus.setText(error==null||error.isEmpty()?"Official profile update returned no data.":error);
                    saveStatus.setTextColor(0xFFB04E43);
                    return;
                }
                JSONObject updated=data.optJSONObject("profile");
                if(updated==null){
                    saveStatus.setText("Official returned an incomplete profile. Refresh before trying again.");
                    saveStatus.setTextColor(0xFFB04E43);
                    return;
                }
                saveProfileCache(data);
                saveStatus.setText("Profile saved successfully in PRIME TRADE Official.");
                saveStatus.setTextColor(0xFF18734A);
                Toast.makeText(activity,"Your profile has been updated.",Toast.LENGTH_SHORT).show();
                render("profile");
            });
        });

        cardTitle("PROTECTED ACCOUNT INFORMATION");
        addListRow("Email address",email,"Sign-in identity");
        addListRow("PRIME TRADE App ID",appId.isEmpty()?"Assigning…":appId,"Permanent role-neutral app identity");
        String profileRole=profile.optString("role","");
        String rankSummary=PrimeAccessPolicy.isGameOnly(profileRole)
                ?"GAME ONLY · GAME ZONE PLAYER"
                :PrimeAccessPolicy.rankCodeForRole(profileRole)+" · "+PrimeAccessPolicy.rankLabelForRole(profileRole)
                +" · "+PrimeAccessPolicy.rankScoreForRole(profileRole)+" / 100";
        addListRow("Operational rank",rankSummary,
                "Server-derived responsibility label only; the Owner-approved module permissions and branch scope are enforced separately.");

        JSONArray permissions=profile.optJSONArray("permissions");
        StringBuilder access=new StringBuilder();
        if("owner".equalsIgnoreCase(profile.optString("role"))){
            access.append("All PRIME TRADE modules");
        }else if(permissions!=null&&permissions.length()>0){
            for(int i=0;i<permissions.length();i++){
                if(access.length()>0)access.append(" · ");
                access.append(permissions.optString(i));
            }
        }else{
            access.append("No module permissions are listed in the saved profile");
        }
        cardTitle("ASSIGNED MODULE ACCESS");
        addListRow("Permissions",access.toString(),"Controlled by PRIME TRADE Owner");

        if(!profileRefreshRequested&&androidOnline()&&remoteAction!=null){
            profileRefreshRequested=true;
            refreshAuthorizationProfile(false);
        }
    }

    private void saveProfileCache(JSONObject response) {
        if(response==null)return;
        JSONObject incoming=response.optJSONObject("profile");
        if(incoming!=null&&incoming.optString("avatar_url","").trim().isEmpty()){
            JSONObject cached=store.readCache("staff_profile");
            JSONObject previous=cached==null?null:cached.optJSONObject("profile");
            String oldUrl=previous==null?"":previous.optString("avatar_url","").trim();
            if(oldUrl.startsWith("https://"))jsonPut(incoming,"avatar_url",oldUrl);
        }
        store.saveCache("staff_profile",response);
    }

    private void loadProfilePhoto(ImageView image,TextView fallback,String source) {
        if(source==null||!source.trim().toLowerCase(Locale.ROOT).startsWith("https://"))return;
        image.setTag(source);
        new Thread(()->{
            HttpsURLConnection connection=null;
            Bitmap bitmap=null;
            try{
                URL currentUrl=new URL(source);
                for(int redirect=0;redirect<=3;redirect++){
                    if(!"https".equalsIgnoreCase(currentUrl.getProtocol()))throw new IllegalStateException("Profile photo redirects must remain on HTTPS.");
                    connection=(HttpsURLConnection)currentUrl.openConnection();
                    connection.setInstanceFollowRedirects(false);
                    connection.setConnectTimeout(12000);
                    connection.setReadTimeout(15000);
                    connection.setUseCaches(false);
                    connection.setRequestProperty("Accept","image/jpeg,image/png,image/webp");
                    int code=connection.getResponseCode();
                    if(code>=300&&code<400){
                        String location=connection.getHeaderField("Location");
                        connection.disconnect();connection=null;
                        if(location==null||location.trim().isEmpty()||redirect==3)throw new IllegalStateException("Profile photo storage redirect could not be completed.");
                        currentUrl=new URL(currentUrl,location);
                        continue;
                    }
                    String mime=connection.getContentType()==null?"":connection.getContentType().toLowerCase(Locale.ROOT);
                    if(code<200||code>=300||!mime.startsWith("image/"))throw new IllegalStateException("Profile image response was not a valid image.");
                    int declared=connection.getContentLength();
                    if(declared>2*1024*1024)throw new IllegalStateException("Profile image exceeds the allowed size.");
                    try(InputStream input=connection.getInputStream();ByteArrayOutputStream output=new ByteArrayOutputStream()){
                        byte[] buffer=new byte[8192];int count;
                        while((count=input.read(buffer))!=-1){
                            if(output.size()+count>2*1024*1024)throw new IllegalStateException("Profile image exceeds the allowed size.");
                            output.write(buffer,0,count);
                        }
                        byte[] bytes=output.toByteArray();
                        bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length);
                    }
                    break;
                }
            }catch(Exception ignored){
                bitmap=null;
            }finally{
                if(connection!=null)connection.disconnect();
            }
            Bitmap result=bitmap;
            if(result!=null)activity.runOnUiThread(()->{
                if(source.equals(image.getTag())){
                    image.setImageBitmap(result);
                    image.setVisibility(View.VISIBLE);
                    fallback.setVisibility(View.GONE);
                }
            });
        }).start();
    }

    private boolean isGameSection(String value) {
        return "game".equals(value) || (value != null && value.startsWith("game_"));
    }

    private void addGameCard(String title, String description, String tag, String destination, int accent) {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(14), dp(13), dp(13), dp(13));
        android.graphics.drawable.Drawable arcadeCardFace = PrimeGameUi.arcadeSurfaceDrawable(
                activity, PrimeGameUi.blend(accent, 0xFF173C4B, .20f), 0xFF071D2C,
                PrimeGameUi.blend(accent, 0xFFFFEBC5, .34f), 17, accent);
        card.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x44FFFFFF), arcadeCardFace, null));
        card.setElevation(dp(6));
        card.setClipToOutline(true);
        card.setMinimumHeight(dp(132));
        card.setFocusable(true);
        card.setClickable(true);

        String artStyle = destination.endsWith("tictactoe") ? "tictactoe"
                : destination.endsWith("mines") ? "mines"
                : destination.endsWith("lights") ? "lights"
                : destination.endsWith("merge") ? "merge"
                : destination.endsWith("memory") ? "memory"
                : destination.endsWith("sudoku") ? "sudoku"
                : destination.endsWith("tetris") ? "tetris"
                : destination.endsWith("connect") ? "connect"
                : destination.endsWith("checkers") ? "checkers"
                : destination.endsWith("block") ? "block"
                : destination.endsWith("sort") ? "sort"
                : destination.endsWith("word") ? "word"
                : destination.endsWith("chess") ? "chess" : "snake";
        PrimeGameHeroArt icon = new PrimeGameHeroArt(activity, artStyle, accent,
                PrimeGameUi.blend(accent, 0xFFFFFFFF, .20f));
        card.addView(icon, new LinearLayout.LayoutParams(dp(70), dp(70)));

        LinearLayout copy = new LinearLayout(activity);
        copy.setOrientation(VERTICAL);
        copy.setPadding(dp(12), 0, dp(6), 0);
        TextView kicker = new TextView(activity);
        kicker.setText(tag.toUpperCase(Locale.ROOT));
        kicker.setTextColor(0xFFFFD987);
        kicker.setTextSize(7.5f);
        kicker.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        kicker.setLetterSpacing(.08f);
        TextView name = new TextView(activity);
        name.setText(title);
        name.setTextColor(Color.WHITE);
        name.setTextSize(17);
        name.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        TextView detail = new TextView(activity);
        detail.setText(description);
        detail.setTextColor(0xFFDCE9EA);
        detail.setTextSize(10);
        detail.setMaxLines(2);
        copy.addView(kicker);
        LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(-1, -2);
        nameLp.topMargin = dp(3);
        copy.addView(name, nameLp);
        LinearLayout.LayoutParams detailLp = new LinearLayout.LayoutParams(-1, -2);
        detailLp.topMargin = dp(3);
        copy.addView(detail, detailLp);
        card.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));

        Button play = smallButton("PLAY  →");
        play.setTextColor(0xFF18364B);
        play.setBackground(gradient(0xFFFFF0CA, 0xFFD3A45C, 12, 0xFFFFF6DB));
        play.setElevation(dp(3));
        play.setContentDescription("Play " + title);
        play.setOnClickListener(v -> render(destination));
        card.addView(play, new LinearLayout.LayoutParams(dp(84), dp(44)));
        card.setOnClickListener(v -> render(destination));

        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(-1, -2);
        cardLp.bottomMargin = dp(11);
        body.addView(card, cardLp);
        PrimeGameUi.attachArcadeMotion(card);
        PrimeGameUi.applyArcadeDepth(card);
    }

    private void renderTapRushReflex() {
        heading("TAP RUSH REFLEX", "Five-round reaction training · Offline · Your best score stays on this device.");
        PrimeTapRushReflexGameView game = new PrimeTapRushReflexGameView(activity);
        LinearLayout.LayoutParams gameLp = new LinearLayout.LayoutParams(-1, -2);
        gameLp.topMargin = dp(4);
        body.addView(game, gameLp);
    }


    /** Premium, functional arena launcher for the independent native Android Game Zone. */
    private void addGameEvolutionDeck() {
        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(VERTICAL);
        panel.setPadding(dp(13), dp(15), dp(13), dp(13));
        GradientDrawable face = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF123B59, 0xFF0A263F, 0xFF071A2E});
        face.setCornerRadius(dp(21));
        face.setStroke(dp(1), 0x6676C6D9);
        panel.setBackground(face);
        panel.setElevation(dp(5));

        TextView kicker = new TextView(activity);
        kicker.setText("PRIME TRADE  ·  NEXT-GENERATION GAME WORLD");
        kicker.setTextColor(0xFF86DCE6);
        kicker.setTextSize(8);
        kicker.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        kicker.setLetterSpacing(.12f);
        panel.addView(kicker);

        TextView title = new TextView(activity);
        title.setText("CHOOSE YOUR ARENA");
        title.setTextColor(Color.WHITE);
        title.setTextSize(21);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setLetterSpacing(-.025f);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(-1, -2);
        titleLp.topMargin = dp(5);
        panel.addView(title, titleLp);

        TextView subtitle = new TextView(activity);
        subtitle.setText("Standalone Android graphics · Native controls · Offline-first arcade play");
        subtitle.setTextColor(0xFFB7D1E1);
        subtitle.setTextSize(9);
        LinearLayout.LayoutParams subtitleLp = new LinearLayout.LayoutParams(-1, -2);
        subtitleLp.topMargin = dp(4);
        subtitleLp.bottomMargin = dp(12);
        panel.addView(subtitle, subtitleLp);

        TextView liveTag = new TextView(activity);
        liveTag.setText("LIVE MULTIPLAYER  ·  PRIVATE ROOMS  ·  RANKED PLAY");
        liveTag.setTextColor(0xFFB7F1E0);
        liveTag.setTextSize(8);
        liveTag.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        liveTag.setPadding(dp(9), dp(8), dp(9), dp(8));
        liveTag.setBackground(gradient(0xFF104B4A, 0xFF0A3037, 10, 0x8878DCC7));
        panel.addView(liveTag);

        addGameEvolutionCard(panel, "LIVE NETWORK", "MULTIPLAYER ARENA",
                "Private rooms, invitations and server-validated turns for four supported competitive games.",
                "game_online", "♟", 0xFF64DCCB);

        TextView sportsTag = new TextView(activity);
        sportsTag.setText("IMMERSIVE SPORTS  ·  NATIVE ANDROID RENDERER");
        sportsTag.setTextColor(0xFFFFD994);
        sportsTag.setTextSize(8);
        sportsTag.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        sportsTag.setPadding(dp(9), dp(8), dp(9), dp(8));
        sportsTag.setBackground(gradient(0xFF4B3C27, 0xFF2C2830, 10, 0x88E4BE7B));
        LinearLayout.LayoutParams sportsLp = new LinearLayout.LayoutParams(-1, -2);
        sportsLp.topMargin = dp(6);
        panel.addView(sportsTag, sportsLp);

        addGameEvolutionCard(panel, "CUE · ANGLE · BALL PHYSICS", "SNOOKER & 8-BALL POOL",
                "Perspective table, cue aiming, shot power, ball collisions and pocket play. Android renderer: 2.5D.",
                "game_snooker", "🎱", 0xFF51D4A7);
        addGameEvolutionCard(panel, "CIRCUIT · GARAGE · BOOST", "CAR RACING PRO",
                "Perspective race circuit, selectable cars, rival traffic, boost controls and staged progression. Android renderer: 2.5D.",
                "game_racing", "🏎", 0xFF67C8FF);
        addGameEvolutionCard(panel, "FULL BOARD · LEGAL MOVES", "CHESS PRO",
                "Complete square chess board, sculpted raised pieces and legal move interaction.",
                "game_chess", "♞", 0xFFEBCB8A);

        TextView note = new TextView(activity);
        note.setText("The Android sports renderers use native 2.5D perspective, device-adaptive lighting, local physics and touch controls. Every game tile stays inside the Android-native arcade.");
        note.setTextColor(0xFF9CB8CA);
        note.setTextSize(8);
        note.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams noteLp = new LinearLayout.LayoutParams(-1, -2);
        noteLp.topMargin = dp(7);
        panel.addView(note, noteLp);

        LinearLayout.LayoutParams panelLp = new LinearLayout.LayoutParams(-1, -2);
        panelLp.topMargin = dp(12);
        panelLp.bottomMargin = dp(9);
        body.addView(panel, panelLp);
        PrimeGameUi.attachArcadeMotion(panel);
        PrimeGameUi.applyArcadeDepth(panel);
    }

    private void addGameEvolutionCard(LinearLayout parent, String kicker, String title,
            String description, String destination, String symbol, int accent) {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(10), dp(10), dp(9), dp(10));
        card.setMinimumHeight(dp(88));
        GradientDrawable face = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{PrimeGameUi.blend(accent, 0xFF173B54, .22f), 0xFF09243C, 0xFF071A2E});
        face.setCornerRadius(dp(14));
        face.setStroke(dp(1), PrimeGameUi.blend(accent, 0x667BCBE0, .42f));
        card.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x44FFFFFF), face, null));
        card.setElevation(dp(3));
        card.setClipToOutline(true);
        card.setFocusable(true);
        card.setClickable(true);

        TextView emblem = new TextView(activity);
        emblem.setText(symbol);
        emblem.setTextSize(25);
        emblem.setGravity(Gravity.CENTER);
        emblem.setTextColor(0xFF213247);
        emblem.setBackground(gradient(PrimeGameUi.blend(accent, 0xFFFFFFFF, .52f),
                PrimeGameUi.blend(accent, 0xFF754A2D, .24f), 12, 0xCCFFFFFF));
        emblem.setElevation(dp(2));
        card.addView(emblem, new LinearLayout.LayoutParams(dp(46), dp(46)));

        LinearLayout copy = new LinearLayout(activity);
        copy.setOrientation(VERTICAL);
        copy.setPadding(dp(10), 0, dp(5), 0);
        TextView tag = new TextView(activity);
        tag.setText(kicker);
        tag.setTextColor(PrimeGameUi.blend(accent, 0xFFFFFFFF, .28f));
        tag.setTextSize(7);
        tag.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        tag.setLetterSpacing(.08f);
        TextView name = new TextView(activity);
        name.setText(title);
        name.setTextColor(Color.WHITE);
        name.setTextSize(11);
        name.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        TextView detail = new TextView(activity);
        detail.setText(description);
        detail.setTextColor(0xFFC5D9E5);
        detail.setTextSize(8);
        detail.setMaxLines(3);
        detail.setLineSpacing(dp(1), 1f);
        copy.addView(tag);
        LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(-1, -2);
        nameLp.topMargin = dp(3);
        copy.addView(name, nameLp);
        LinearLayout.LayoutParams detailLp = new LinearLayout.LayoutParams(-1, -2);
        detailLp.topMargin = dp(3);
        copy.addView(detail, detailLp);
        card.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));

        TextView arrow = new TextView(activity);
        arrow.setText("↗");
        arrow.setTextColor(0xFFFFD993);
        arrow.setTextSize(20);
        arrow.setGravity(Gravity.CENTER);
        card.addView(arrow, new LinearLayout.LayoutParams(dp(24), dp(42)));
        card.setContentDescription(kicker + ". " + title + ". " + description + ". Open.");
        card.setOnClickListener(v -> render(destination));

        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(-1, -2);
        cardLp.topMargin = dp(8);
        parent.addView(card, cardLp);
        PrimeGameUi.attachArcadeMotion(card);
        PrimeGameUi.applyArcadeDepth(card);
    }

    private void renderGameStore() {
        heading("GAME STORE · PLAYER COLLECTION","A separate collection for each Game Zone title. Credits, purchase limits and ownership are checked by PRIME TRADE Official.");
        if(!androidOnline()||remoteAction==null){
            empty("Connect to PRIME TRADE Official to load your wallet, Game Store collections and membership limits. Your offline games remain available.");
            Button back=primaryButton("←  Return to Game Zone");
            back.setOnClickListener(v->render("game"));
            body.addView(back,new LinearLayout.LayoutParams(-1,dp(48)));
            return;
        }
        TextView loading=new TextView(activity);
        loading.setText("Connecting securely to your Game Store…");
        loading.setTextColor(0xFF4E6676);
        loading.setTextSize(11);
        loading.setGravity(Gravity.CENTER);
        loading.setPadding(dp(12),dp(20),dp(12),dp(20));
        body.addView(loading,new LinearLayout.LayoutParams(-1,-2));
        remoteAction.request("/api/game-zone-store","GET",null,(data,error)->activity.runOnUiThread(()->{
            if(!"game_store".equals(section))return;
            body.removeView(loading);
            if(error!=null&&!error.trim().isEmpty()||data==null){
                empty(error==null||error.trim().isEmpty()?"The Game Store returned no data. Please retry.":error);
                Button retry=primaryButton("↻  Retry Game Store");
                retry.setOnClickListener(v->render("game_store"));
                body.addView(retry,new LinearLayout.LayoutParams(-1,dp(48)));
                return;
            }
            JSONObject wallet=data.optJSONObject("wallet"),membership=data.optJSONObject("membership"),limits=data.optJSONObject("limits");
            if(wallet==null)wallet=new JSONObject();if(membership==null)membership=new JSONObject();if(limits==null)limits=new JSONObject();
            long balance=Math.max(0,wallet.optLong("balance",0));
            long cap=Math.max(0,membership.optLong("monthly_store_credit_cap",250));
            long remainingCredits=Math.max(0,limits.optLong("remaining_monthly_credits",cap));
            int monthlyItems=Math.max(0,limits.optInt("monthly_item_limit",2));
            int remainingItems=Math.max(0,limits.optInt("remaining_monthly_items",monthlyItems));
            cardTitle("YOUR GAME CREDITS WALLET");
            addListRow("Available Game Credits",String.format(Locale.ROOT,"%d CR",balance),"NO CASH VALUE · NO CASHOUT");
            addListRow("Membership services","Temporarily paused. Existing records are preserved.","NEW REQUESTS CLOSED");
            addListRow("Monthly Store allowance",String.format(Locale.ROOT,"%d / %d credits remaining",remainingCredits,cap),"MONTHLY SPEND LIMIT");
            addListRow("Monthly item limit",String.format(Locale.ROOT,"%d / %d item slots remaining",remainingItems,monthlyItems),"COLLECTION LIMIT");
            cardTitle("SELECT A GAME · OPEN ITS STORE");
            JSONArray items=data.optJSONArray("items"),owned=data.optJSONArray("owned_items");
            if(items==null)items=new JSONArray();if(owned==null)owned=new JSONArray();
            ArrayList<String> gameCodes=new ArrayList<>(),gameLabels=new ArrayList<>();
            for(int i=0;i<items.length();i++){
                JSONObject item=items.optJSONObject(i);if(item==null)continue;
                String code=item.optString("game_code","").trim();
                if(code.isEmpty()||gameCodes.contains(code))continue;
                gameCodes.add(code);gameLabels.add(gameStoreGameName(code));
            }
            if(gameCodes.isEmpty()){
                empty("No Game Store items are available yet. The Owner can publish items from the Official Game Zone Store.");
                return;
            }
            Spinner gamePicker=new Spinner(activity);
            ArrayAdapter<String> gameAdapter=new ArrayAdapter<>(activity,android.R.layout.simple_spinner_item,gameLabels);
            gameAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            gamePicker.setAdapter(gameAdapter);
            LinearLayout.LayoutParams pickerLp=new LinearLayout.LayoutParams(-1,dp(48));
            pickerLp.bottomMargin=dp(10);body.addView(gamePicker,pickerLp);
            LinearLayout gameItems=new LinearLayout(activity);gameItems.setOrientation(VERTICAL);
            body.addView(gameItems,new LinearLayout.LayoutParams(-1,-2));
            renderNativeGameStoreItems(gameItems,items,owned,gameCodes.get(0),balance,remainingCredits,remainingItems);
            final JSONArray itemRows=items,ownedRows=owned;
            gamePicker.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
                @Override public void onItemSelected(AdapterView<?> parent,View view,int position,long id){
                    if(position>=0&&position<gameCodes.size())
                        renderNativeGameStoreItems(gameItems,itemRows,ownedRows,gameCodes.get(position),balance,remainingCredits,remainingItems);
                }
                @Override public void onNothingSelected(AdapterView<?> parent){}
            });
            TextView note=new TextView(activity);
            note.setText("Membership plans are temporarily paused. Store items remain available through earned Game Credits. Equipment, themes, frames and victory effects are cosmetic only and never change game strength, match rules or tournament outcomes. Online payments and cash withdrawals are not enabled.");
            note.setTextColor(0xFF637785);note.setTextSize(9);note.setLineSpacing(dp(2),1f);
            LinearLayout.LayoutParams noteLp=new LinearLayout.LayoutParams(-1,-2);
            noteLp.topMargin=dp(12);body.addView(note,noteLp);
            Button back=primaryButton("←  Return to Game Zone");
            back.setOnClickListener(v->render("game"));
            LinearLayout.LayoutParams backLp=new LinearLayout.LayoutParams(-1,dp(48));
            backLp.topMargin=dp(12);body.addView(back,backLp);
        }));
    }

    private String gameStoreGameName(String code){
        switch(code){
            case "chess":return "CHESS PRO";
            case "checkers":return "CHECKERS PRO";
            case "connect":return "CONNECT FOUR";
            case "tictactoe":return "TIC-TAC-TOE ARENA";
            case "block":return "BLOCK PUZZLE";
            case "sort":return "SORT PUZZLE";
            case "merge":return "2048 MERGE";
            case "word":return "WORD CONNECT";
            case "sudoku":return "SUDOKU PRO";
            case "memory":return "MEMORY MATCH";
            case "snake":return "PRIME SNAKE";
            case "tetris":return "TETRIS PRO";
            case "reflex":return "TAP RUSH REFLEX";
            case "mines":return "MINESWEEPER PRO";
            case "lights":return "LIGHTS OUT";
            default:return code.toUpperCase(Locale.ROOT);
        }
    }

    private void renderNativeGameStoreItems(LinearLayout host,JSONArray items,JSONArray owned,String gameCode,long balance,long remainingCredits,int remainingItems){
        if(host==null)return;
        host.removeAllViews();
        int count=0;
        for(int i=0;i<items.length();i++){
            JSONObject item=items.optJSONObject(i);if(item==null||!gameCode.equals(item.optString("game_code","")))continue;
            count++;
            String itemCode=item.optString("item_code",""),name=item.optString("item_name","Game Store item"),description=item.optString("description","Cosmetic collection item");
            long price=Math.max(0,item.optLong("credit_price",0));
            JSONObject purchase=null;
            for(int j=0;j<owned.length();j++){
                JSONObject row=owned.optJSONObject(j);
                if(row!=null&&itemCode.equals(row.optString("item_code",""))){purchase=row;break;}
            }
            boolean isOwned=purchase!=null,isEquipped=isOwned&&purchase.optBoolean("is_equipped",false);
            LinearLayout card=new LinearLayout(activity);card.setOrientation(VERTICAL);card.setPadding(dp(13),dp(12),dp(13),dp(12));
            card.setBackground(gradient(0xFF143B50,0xFF09283A,14,0x66D7B36F));card.setElevation(dp(3));
            TextView emblem=new TextView(activity);
            String art=itemCode.endsWith("signature_theme")?"✦":itemCode.endsWith("pro_kit")?"♜":itemCode.endsWith("victory_effect")?"⚡":itemCode.endsWith("arena_equipment")?"◈":itemCode.endsWith("avatar_frame")?"⬡":itemCode.endsWith("victory_trail")?"✧":"◆";
            emblem.setText(art);emblem.setTextColor(0xFFFFD58B);emblem.setTextSize(item.optBoolean("is_featured",false)?30:27);emblem.setGravity(Gravity.CENTER);
            emblem.setBackground(item.optBoolean("is_featured",false)
                    ?gradient(0xFF6C5B32,0xFF15394B,13,0x99E4C77F)
                    :gradient(0xFF21536A,0xFF0C2A43,13,0x66A8D7DA));
            LinearLayout.LayoutParams emblemLp=new LinearLayout.LayoutParams(dp(56),dp(48));emblemLp.bottomMargin=dp(8);card.addView(emblem,emblemLp);
            TextView title=new TextView(activity);title.setText(name);title.setTextColor(Color.WHITE);title.setTextSize(12);title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
            card.addView(title);
            TextView category=new TextView(activity);
            category.setText((item.optBoolean("is_featured",false)?"✦ FEATURED  ·  ":"")
                    +item.optString("item_group","cosmetic").replace("_"," ").toUpperCase(Locale.ROOT));
            category.setTextColor(0xFFFFD58B);category.setTextSize(7);category.setTypeface(Typeface.DEFAULT,Typeface.BOLD);category.setLetterSpacing(.08f);
            LinearLayout.LayoutParams categoryLp=new LinearLayout.LayoutParams(-1,-2);categoryLp.topMargin=dp(4);card.addView(category,categoryLp);
            TextView detail=new TextView(activity);detail.setText(description+"\n"+price+" Game Credits");detail.setTextColor(0xFFD5E4E9);detail.setTextSize(9);detail.setLineSpacing(dp(2),1f);
            LinearLayout.LayoutParams detailLp=new LinearLayout.LayoutParams(-1,-2);detailLp.topMargin=dp(5);card.addView(detail,detailLp);
            Button action;
            if(isEquipped){
                action=actionButton("✓  EQUIPPED");
                action.setEnabled(false);
            }else if(isOwned){
                action=primaryButton("EQUIP ITEM");
            }else{
                String label=balance<price?"NEED MORE CREDITS":remainingItems<=0?"MONTHLY ITEM LIMIT":remainingCredits<price?"MONTHLY CREDIT LIMIT":"UNLOCK · "+price+" CR";
                action=primaryButton(label);
                action.setEnabled(balance>=price&&remainingItems>0&&remainingCredits>=price);
            }
            action.setOnClickListener(v->{
                if(remoteAction==null||!androidOnline()){Toast.makeText(activity,"Connect to PRIME TRADE Official to update your collection.",Toast.LENGTH_LONG).show();return;}
                JSONObject request=new JSONObject();
                try{request.put("action",isOwned?"equip_item":"purchase");request.put("item_code",itemCode);}catch(JSONException exception){Toast.makeText(activity,"Could not prepare the store request.",Toast.LENGTH_LONG).show();return;}
                action.setEnabled(false);
                remoteAction.request("/api/game-zone-store","POST",request,(result,error)->activity.runOnUiThread(()->{
                    if(!"game_store".equals(section))return;
                    if(error!=null&&!error.trim().isEmpty()||result==null){
                        Toast.makeText(activity,error==null||error.trim().isEmpty()?"The Store returned no result.":error,Toast.LENGTH_LONG).show();
                        action.setEnabled(true);return;
                    }
                    Toast.makeText(activity,result.optString("message",isOwned?"Item equipped in your collection.":"Item unlocked in your collection."),Toast.LENGTH_LONG).show();
                    render("game_store");
                }));
            });
            LinearLayout.LayoutParams actionLp=new LinearLayout.LayoutParams(-1,dp(42));
            actionLp.topMargin=dp(9);card.addView(action,actionLp);
            LinearLayout.LayoutParams cardLp=new LinearLayout.LayoutParams(-1,-2);
            cardLp.bottomMargin=dp(9);host.addView(card,cardLp);
        }
        if(count==0)emptyNativeStore(host,gameStoreGameName(gameCode));
    }

    private void emptyNativeStore(LinearLayout host,String gameName){
        TextView empty=new TextView(activity);
        empty.setText("No items are currently available in the "+gameName+" Store.");
        empty.setTextColor(0xFF647987);empty.setTextSize(10);empty.setGravity(Gravity.CENTER);empty.setPadding(dp(12),dp(18),dp(12),dp(18));
        host.addView(empty,new LinearLayout.LayoutParams(-1,-2));
    }

    private void openNativeGameMembershipPicker(){
        Toast.makeText(activity,"Game Zone Memberships are temporarily paused. Existing membership records are preserved; the Game Store remains open.",Toast.LENGTH_LONG).show();
    }

    private void renderNativeTournamentCenter(){
        heading("NEXUS TOURNAMENT CENTER","A verified tournament workflow: create registration, invite players, lock the roster, check in, start the seeded bracket and confirm each result.");
        if(!androidOnline()||remoteAction==null){
            empty("Connect to PRIME TRADE Official to create or join a tournament. Your local single-player games remain available offline.");
            Button back=primaryButton("←  Return to Game Zone");back.setOnClickListener(v->render("game"));body.addView(back,new LinearLayout.LayoutParams(-1,dp(48)));return;
        }
        LinearLayout controls=new LinearLayout(activity);controls.setOrientation(HORIZONTAL);controls.setGravity(Gravity.CENTER_VERTICAL);
        Button create=primaryButton("＋  CREATE TOURNAMENT");
        Button join=actionButton("JOIN BY CODE");
        LinearLayout.LayoutParams half=new LinearLayout.LayoutParams(0,dp(46),1);half.rightMargin=dp(5);
        controls.addView(create,half);LinearLayout.LayoutParams half2=new LinearLayout.LayoutParams(0,dp(46),1);half2.leftMargin=dp(5);controls.addView(join,half2);
        body.addView(controls,new LinearLayout.LayoutParams(-1,-2));
        Button refresh=actionButton("↻  Refresh tournament list");
        LinearLayout.LayoutParams refreshLp=new LinearLayout.LayoutParams(-1,dp(42));refreshLp.topMargin=dp(8);body.addView(refresh,refreshLp);
        LinearLayout host=new LinearLayout(activity);host.setOrientation(VERTICAL);LinearLayout.LayoutParams hostLp=new LinearLayout.LayoutParams(-1,-2);hostLp.topMargin=dp(12);body.addView(host,hostLp);
        create.setOnClickListener(v->showNativeTournamentCreateDialog());
        join.setOnClickListener(v->showNativeTournamentJoinDialog());
        refresh.setOnClickListener(v->loadNativeTournamentCenter(host));
        loadNativeTournamentCenter(host);
        Button back=primaryButton("←  Return to Game Zone");back.setOnClickListener(v->render("game"));LinearLayout.LayoutParams backLp=new LinearLayout.LayoutParams(-1,dp(48));backLp.topMargin=dp(13);body.addView(back,backLp);
    }

    private void loadNativeTournamentCenter(LinearLayout host){
        if(host==null||remoteAction==null)return;
        host.removeAllViews();
        TextView loading=new TextView(activity);loading.setText("Loading tournament registration and live brackets…");loading.setTextColor(0xFF718592);loading.setTextSize(10);loading.setGravity(Gravity.CENTER);loading.setPadding(dp(10),dp(18),dp(10),dp(18));host.addView(loading);
        remoteAction.request("/api/game-zone-hub","GET",null,(data,error)->activity.runOnUiThread(()->{
            if(!"game_tournaments".equals(section))return;
            host.removeAllViews();
            if(error!=null&&!error.trim().isEmpty()||data==null){
                TextView fail=new TextView(activity);fail.setText(error==null?"Tournament service returned no data.":error);fail.setTextColor(0xFFB04E43);fail.setTextSize(10);host.addView(fail);
                Button retry=actionButton("Retry");retry.setOnClickListener(v->loadNativeTournamentCenter(host));host.addView(retry);return;
            }
            JSONArray tournaments=data.optJSONArray("tournaments");if(tournaments==null)tournaments=new JSONArray();
            JSONObject player=data.optJSONObject("player");if(player==null)player=new JSONObject();
            addNativeTournamentSummary(host,tournaments);
            if(tournaments.length()==0){
                TextView none=new TextView(activity);none.setText("No tournaments have been created in this Game Zone yet. Create the first event and share its invite code.");none.setTextColor(0xFF6F8290);none.setTextSize(10);none.setGravity(Gravity.CENTER);none.setPadding(dp(12),dp(20),dp(12),dp(20));host.addView(none);
            }else{
                for(int i=0;i<tournaments.length();i++){JSONObject event=tournaments.optJSONObject(i);if(event!=null)addNativeTournamentCard(host,event,player);}
            }
        }));
    }

    private void addNativeTournamentSummary(LinearLayout host,JSONArray events){
        int open=0,check=0,live=0,done=0;
        for(int i=0;i<events.length();i++){JSONObject t=events.optJSONObject(i);if(t==null)continue;switch(t.optString("status","")){case "open":open++;break;case "check_in":check++;break;case "live":live++;break;case "completed":done++;break;}}
        TextView summary=new TextView(activity);summary.setText("REGISTRATION  "+open+"     CHECK-IN  "+check+"     LIVE  "+live+"     COMPLETED  "+done);summary.setTextColor(0xFF9B743C);summary.setTextSize(8);summary.setTypeface(Typeface.DEFAULT,Typeface.BOLD);summary.setGravity(Gravity.CENTER);summary.setPadding(dp(8),dp(11),dp(8),dp(11));summary.setBackground(outlined(0xFFFFFAEF,12,0xFFE2D2B3));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(10);host.addView(summary,lp);
    }

    private void addNativeTournamentCard(LinearLayout host,JSONObject tournament,JSONObject player){
        String id=tournament.optString("id",""),code=tournament.optString("code",""),title=tournament.optString("title","PRIME TRADE Tournament"),status=tournament.optString("status","open"),game=tournament.optString("game_code","chess"),myId=player.optString("user_id",currentStaffProfile().optString("user_id",""));
        JSONArray participants=tournament.optJSONArray("participants");if(participants==null)participants=new JSONArray();
        boolean joined=false,checkedIn=false,organizer=tournament.optString("organizer_user_id","").equals(myId),manager=organizer||isOwner();
        int checked=0;for(int i=0;i<participants.length();i++){JSONObject p=participants.optJSONObject(i);if(p==null)continue;if(p.optBoolean("checked_in",false))checked++;if(p.optString("user_id","").equals(myId)){joined=true;checkedIn=p.optBoolean("checked_in",false);}}
        LinearLayout card=new LinearLayout(activity);card.setOrientation(VERTICAL);card.setPadding(dp(13),dp(12),dp(13),dp(12));card.setBackground(gradient(0xFF13384F,0xFF08283A,15,0x66D7B875));card.setElevation(dp(3));
        TextView name=new TextView(activity);name.setText(title);name.setTextColor(Color.WHITE);name.setTextSize(13);name.setTypeface(Typeface.DEFAULT,Typeface.BOLD);card.addView(name);
        String gameName=gameStoreGameName(game);
        String scheduled=tournament.optString("scheduled_at","");
        String time=scheduled.isEmpty()?"Start when ready":"Scheduled · "+scheduled;
        TextView detail=new TextView(activity);detail.setText(gameName+"  ·  "+status.replace("_"," ").toUpperCase(Locale.ROOT)+"\nInvite code: "+code+"\n"+participants.length()+"/"+tournament.optInt("max_players",8)+" registered  ·  "+checked+" checked in\n"+time);detail.setTextColor(0xFFD6E4EA);detail.setTextSize(9);detail.setLineSpacing(dp(2),1f);LinearLayout.LayoutParams dlp=new LinearLayout.LayoutParams(-1,-2);dlp.topMargin=dp(6);card.addView(detail,dlp);
        TextView roster=new TextView(activity);StringBuilder rosterText=new StringBuilder("PLAYER ROSTER\n");
        for(int i=0;i<participants.length();i++){JSONObject p=participants.optJSONObject(i);if(p==null)continue;rosterText.append("• ").append(p.optString("display_name","Player")).append("  ·  ").append(p.optBoolean("checked_in",false)?"CHECKED IN":p.optString("status","REGISTERED").replace("_"," ").toUpperCase(Locale.ROOT)).append("\n");}
        roster.setText(rosterText.toString());roster.setTextColor(0xFFBBD0D9);roster.setTextSize(8.5f);LinearLayout.LayoutParams rlp=new LinearLayout.LayoutParams(-1,-2);rlp.topMargin=dp(8);card.addView(roster,rlp);
        if(manager&&(status.equals("open")||status.equals("check_in"))){
            for(int i=0;i<participants.length();i++){
                JSONObject p=participants.optJSONObject(i);if(p==null||p.optString("user_id","").equals(tournament.optString("organizer_user_id","")))continue;
                String target=p.optString("user_id","");
                Button remove=actionButton("Remove "+p.optString("display_name","player"));
                remove.setOnClickListener(v->{JSONObject req=new JSONObject();try{req.put("action","tournament_remove_player");req.put("id",id);req.put("user_id",target);}catch(JSONException ignored){}submitNativeTournamentAction(req,"Player removed from the roster.");});
                LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,dp(37));rp.topMargin=dp(4);card.addView(remove,rp);
            }
        }
        if(status.equals("open")&&!joined){
            Button join=primaryButton("JOIN EVENT");join.setOnClickListener(v->{JSONObject req=new JSONObject();try{req.put("action","tournament_join");req.put("code",code);}catch(JSONException ignored){}submitNativeTournamentAction(req,"You joined the tournament.");});addNativeTournamentButton(card,join);
        }
        if(status.equals("check_in")&&joined&&!checkedIn){
            Button check=primaryButton("✓  CHECK IN");check.setOnClickListener(v->{JSONObject req=new JSONObject();try{req.put("action","tournament_checkin");req.put("id",id);}catch(JSONException ignored){}submitNativeTournamentAction(req,"Your tournament check-in is confirmed.");});addNativeTournamentButton(card,check);
        }else if(status.equals("check_in")&&joined){
            TextView ready=new TextView(activity);ready.setText("✓  YOU ARE CHECKED IN");ready.setTextColor(0xFF86E0B9);ready.setTextSize(8);ready.setTypeface(Typeface.DEFAULT,Typeface.BOLD);ready.setGravity(Gravity.CENTER);ready.setPadding(dp(8),dp(9),dp(8),dp(9));card.addView(ready);
        }
        if(manager&&status.equals("open")&&participants.length()>=2){
            Button lock=primaryButton("LOCK REGISTRATION · OPEN CHECK-IN");lock.setOnClickListener(v->{JSONObject req=new JSONObject();try{req.put("action","tournament_lock_registration");req.put("id",id);}catch(JSONException ignored){}submitNativeTournamentAction(req,"Registration locked. Players can check in.");});addNativeTournamentButton(card,lock);
        }
        if(manager&&status.equals("check_in")&&checked>=2){
            Button start=primaryButton("🏁  START SEEDED TOURNAMENT");start.setOnClickListener(v->{JSONObject req=new JSONObject();try{req.put("action","tournament_start");req.put("id",id);}catch(JSONException ignored){}submitNativeTournamentAction(req,"Tournament started. The seeded bracket is live.");});addNativeTournamentButton(card,start);
        }
        if(manager&&(status.equals("open")||status.equals("check_in"))){
            Button cancel=actionButton("CANCEL TOURNAMENT");cancel.setOnClickListener(v->new AlertDialog.Builder(activity).setTitle("Cancel tournament?").setMessage("Registration and check-in will close. No entry fee or prize money is involved.").setNegativeButton("Keep event",null).setPositiveButton("Cancel event",(dialog,which)->{JSONObject req=new JSONObject();try{req.put("action","tournament_cancel");req.put("id",id);req.put("reason","Cancelled by organizer from Android");}catch(JSONException ignored){}submitNativeTournamentAction(req,"Tournament cancelled.");}).show());addNativeTournamentButton(card,cancel);
        }
        if(status.equals("live"))renderNativeTournamentBracket(card,tournament,manager);
        if(status.equals("completed")){TextView champion=new TextView(activity);champion.setText("🏆  CHAMPION  ·  "+tournament.optString("winner_name","Winner"));champion.setTextColor(0xFFFFD58C);champion.setTextSize(10);champion.setTypeface(Typeface.DEFAULT,Typeface.BOLD);champion.setPadding(0,dp(9),0,0);card.addView(champion);}
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(10);host.addView(card,lp);
    }

    private void renderNativeTournamentBracket(LinearLayout card,JSONObject tournament,boolean manager){
        JSONArray rounds=tournament.optJSONArray("bracket");if(rounds==null)return;
        TextView title=new TextView(activity);title.setText("LIVE SEEDED BRACKET");title.setTextColor(0xFFFFD88E);title.setTextSize(9);title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);LinearLayout.LayoutParams tlp=new LinearLayout.LayoutParams(-1,-2);tlp.topMargin=dp(12);card.addView(title,tlp);
        for(int r=0;r<rounds.length();r++){
            JSONObject round=rounds.optJSONObject(r);if(round==null)continue;JSONArray pairs=round.optJSONArray("pairs");if(pairs==null)continue;
            TextView heading=new TextView(activity);heading.setText(round.optString("title","Round "+(r+1)));heading.setTextColor(Color.WHITE);heading.setTextSize(9);heading.setTypeface(Typeface.DEFAULT,Typeface.BOLD);LinearLayout.LayoutParams hlp=new LinearLayout.LayoutParams(-1,-2);hlp.topMargin=dp(8);card.addView(heading,hlp);
            for(int p=0;p<pairs.length();p++){
                JSONObject pair=pairs.optJSONObject(p);if(pair==null)continue;JSONObject a=pair.optJSONObject("player_a"),b=pair.optJSONObject("player_b");
                String aName=a==null?"TBD":a.optString("display_name","Player"),bName=b==null?"BYE":b.optString("display_name","Player");
                TextView line=new TextView(activity);line.setText(aName+"   VS   "+bName+"   ·   "+pair.optString("status","pending").toUpperCase(Locale.ROOT));line.setTextColor(0xFFD9E6EB);line.setTextSize(8.5f);line.setPadding(0,dp(4),0,dp(4));card.addView(line);
                if(manager&&"pending".equals(pair.optString("status",""))&&a!=null&&b!=null){
                    String pairId=pair.optString("pair_id",""),roundNo=String.valueOf(round.optInt("round",r+1));
                    Button confirm=actionButton("CONFIRM MATCH WINNER · "+aName+" / "+bName);
                    confirm.setOnClickListener(v->showNativeTournamentWinnerDialog(tournament.optString("id",""),pairId,Integer.parseInt(roundNo),a,b));
                    addNativeTournamentButton(card,confirm);
                }
            }
        }
    }

    private void showNativeTournamentWinnerDialog(String tournamentId,String pairId,int round,JSONObject a,JSONObject b){
        String[] names={a.optString("display_name","Player 1"),b.optString("display_name","Player 2")};
        new AlertDialog.Builder(activity).setTitle("Confirm verified match winner").setItems(names,(dialog,which)->{
            JSONObject req=new JSONObject();try{req.put("action","tournament_pair_result");req.put("id",tournamentId);req.put("pair_id",pairId);req.put("round",round);req.put("winner_user_id",which==0?a.optString("user_id",""):b.optString("user_id",""));}catch(JSONException ignored){}
            submitNativeTournamentAction(req,"Match result confirmed. Tournament bracket refreshed.");
        }).setNegativeButton("Cancel",null).show();
    }

    private void addNativeTournamentButton(LinearLayout host,Button button){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(42));lp.topMargin=dp(7);host.addView(button,lp);
    }

    private void submitNativeTournamentAction(JSONObject request,String successMessage){
        if(remoteAction==null||!androidOnline()){Toast.makeText(activity,"Connect to PRIME TRADE Official to update this tournament.",Toast.LENGTH_LONG).show();return;}
        remoteAction.request("/api/game-zone-hub","POST",request,(data,error)->activity.runOnUiThread(()->{
            if(error!=null&&!error.trim().isEmpty()||data==null){Toast.makeText(activity,error==null?"Tournament request failed.":error,Toast.LENGTH_LONG).show();return;}
            Toast.makeText(activity,data.optString("message",successMessage),Toast.LENGTH_LONG).show();render("game_tournaments");
        }));
    }

    private void showNativeTournamentCreateDialog(){
        LinearLayout form=new LinearLayout(activity);form.setOrientation(VERTICAL);form.setPadding(dp(8),dp(6),dp(8),dp(2));
        EditText title=new EditText(activity);title.setSingleLine(true);title.setHint("Tournament title");title.setTextSize(12);form.addView(title);
        Spinner game=new Spinner(activity);String[] gameNames={"Chess Pro","Checkers Pro","Connect Four","Tic-Tac-Toe Arena"};
        ArrayAdapter<String> gameAdapter=new ArrayAdapter<>(activity,android.R.layout.simple_spinner_item,gameNames);gameAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);game.setAdapter(gameAdapter);LinearLayout.LayoutParams glp=new LinearLayout.LayoutParams(-1,dp(45));glp.topMargin=dp(8);form.addView(game,glp);
        Spinner size=new Spinner(activity);String[] caps={"4 players","8 players","16 players","32 players"};ArrayAdapter<String> sizeAdapter=new ArrayAdapter<>(activity,android.R.layout.simple_spinner_item,caps);sizeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);size.setAdapter(sizeAdapter);size.setSelection(1);LinearLayout.LayoutParams slp=new LinearLayout.LayoutParams(-1,dp(45));slp.topMargin=dp(6);form.addView(size,slp);
        new AlertDialog.Builder(activity).setTitle("CREATE PRIME TRADE TOURNAMENT").setView(form).setNegativeButton("Cancel",null).setPositiveButton("Create registration",(dialog,which)->{
            if(title.getText().toString().trim().length()<3){Toast.makeText(activity,"Tournament title needs at least 3 characters.",Toast.LENGTH_LONG).show();return;}
            String[] codes={"chess","checkers","connect","tictactoe"};int[] players={4,8,16,32};JSONObject req=new JSONObject();
            try{req.put("action","tournament_create");req.put("title",title.getText().toString().trim());req.put("game_code",codes[Math.max(0,game.getSelectedItemPosition())]);req.put("max_players",players[Math.max(0,Math.min(players.length-1,size.getSelectedItemPosition()))]);}
            catch(JSONException ignored){}
            submitNativeTournamentAction(req,"Tournament created.");
        }).show();
    }

    private void showNativeTournamentJoinDialog(){
        EditText code=new EditText(activity);code.setSingleLine(true);code.setHint("Enter invite code · TXXXXX");code.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        new AlertDialog.Builder(activity).setTitle("JOIN TOURNAMENT").setView(code).setNegativeButton("Cancel",null).setPositiveButton("Join",(dialog,which)->{
            JSONObject req=new JSONObject();try{req.put("action","tournament_join");req.put("code",code.getText().toString().trim().toUpperCase(Locale.ROOT));}catch(JSONException ignored){}
            submitNativeTournamentAction(req,"You joined the tournament.");
        }).show();
    }

    private View createGameMemoryCoreIcon() {
        View icon = new View(activity) {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                float scale = Math.min(getWidth(), getHeight()) / 96f;
                canvas.save();
                canvas.translate((getWidth() - 96f * scale) / 2f, (getHeight() - 96f * scale) / 2f);
                canvas.scale(scale, scale);

                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0xFF123F53);
                canvas.drawCircle(48, 48, 43, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1.8f);
                paint.setColor(0xFF70DACA);
                canvas.drawCircle(48, 48, 39, paint);

                Path shield = new Path();
                shield.moveTo(48, 9); shield.lineTo(79, 26); shield.lineTo(79, 67);
                shield.lineTo(48, 86); shield.lineTo(17, 67); shield.lineTo(17, 26); shield.close();
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0xFF0C2B42);
                canvas.drawPath(shield, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2.2f);
                paint.setColor(0xFFB9EADD);
                canvas.drawPath(shield, paint);

                paint.setColor(0xFFFFD99B);
                paint.setStrokeWidth(2.4f);
                paint.setStrokeCap(Paint.Cap.ROUND);
                canvas.drawLine(48, 4, 48, 10, paint);
                canvas.drawLine(48, 86, 48, 92, paint);
                canvas.drawCircle(48, 4, 2.5f, paint);
                canvas.drawCircle(48, 92, 2.5f, paint);

                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(4f);
                paint.setColor(0xFF71E5D3);
                canvas.drawOval(31, 30, 65, 42, paint);
                canvas.drawLine(31, 36, 31, 60, paint);
                canvas.drawLine(65, 36, 65, 60, paint);
                canvas.drawArc(31, 49, 65, 70, 0, 180, false, paint);
                canvas.drawArc(31, 41, 65, 60, 0, 180, false, paint);
                canvas.restore();
            }
        };
        icon.setContentDescription("Shared PRIME TRADE Game Memory shield and secure database icon");
        return icon;
    }

    private void addGameMemoryNode(LinearLayout parent, String symbol, String title, String subtitle) {
        LinearLayout node = new LinearLayout(activity);
        node.setOrientation(VERTICAL);
        node.setGravity(Gravity.CENTER);
        TextView glyph = new TextView(activity);
        glyph.setText(symbol);
        glyph.setTextColor(0xFFBCEFE3);
        glyph.setTextSize(18);
        glyph.setGravity(Gravity.CENTER);
        glyph.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        glyph.setBackground(gradient(0xFF1C5060, 0xFF103247, 10, 0x667FDCCE));
        node.addView(glyph, new LinearLayout.LayoutParams(dp(35), dp(35)));
        TextView label = new TextView(activity);
        label.setText(title);
        label.setTextColor(0xFFF3FBFF);
        label.setTextSize(7.2f);
        label.setGravity(Gravity.CENTER);
        label.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(-1, -2);
        labelLp.topMargin = dp(5);
        node.addView(label, labelLp);
        TextView detail = new TextView(activity);
        detail.setText(subtitle);
        detail.setTextColor(0xFF9CBAC5);
        detail.setTextSize(7);
        detail.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams detailLp = new LinearLayout.LayoutParams(-1, -2);
        detailLp.topMargin = dp(2);
        node.addView(detail, detailLp);
        parent.addView(node, new LinearLayout.LayoutParams(0, -2, 1f));
    }

    private void addGameMemoryUnitCard() {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(VERTICAL);
        card.setPadding(dp(14), dp(13), dp(14), dp(13));
        card.setBackground(gradient(0xFF153C4A, 0xFF0A2736, 17, 0x66D6AE72));
        card.setElevation(dp(3));

        LinearLayout hero = new LinearLayout(activity);
        hero.setGravity(Gravity.CENTER_VERTICAL);
        View icon = createGameMemoryCoreIcon();
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(82), dp(82));
        iconLp.rightMargin = dp(13);
        hero.addView(icon, iconLp);

        LinearLayout heading = new LinearLayout(activity);
        heading.setOrientation(VERTICAL);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        TextView kicker = new TextView(activity);
        kicker.setText("PRIME TRADE · SHARED GAME INFRASTRUCTURE");
        kicker.setTextColor(0xFF8BE4D1);
        kicker.setTextSize(8);
        kicker.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        kicker.setLetterSpacing(0.08f);
        heading.addView(kicker);

        TextView title = new TextView(activity);
        title.setText("Game Memory Unit");
        title.setTextColor(Color.WHITE);
        title.setTextSize(19);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(-1, -2);
        titleLp.topMargin = dp(4);
        heading.addView(title, titleLp);

        TextView detail = new TextView(activity);
        detail.setText("One player memory across Web, Android and the private Owner archive.");
        detail.setTextColor(0xFFBBD0D8);
        detail.setTextSize(9);
        detail.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams detailLp = new LinearLayout.LayoutParams(-1, -2);
        detailLp.topMargin = dp(4);
        heading.addView(detail, detailLp);
        hero.addView(heading, new LinearLayout.LayoutParams(0, -2, 1f));
        card.addView(hero);

        LinearLayout network = new LinearLayout(activity);
        network.setGravity(Gravity.CENTER_VERTICAL);
        network.setPadding(dp(8), dp(10), dp(8), dp(10));
        network.setBackground(gradient(0xFF0C263B, 0xFF10364A, 12, 0x337BD9CF));
        addGameMemoryNode(network, "▣", "OFFICIAL", "Source of truth");
        TextView arrowOne = new TextView(activity); arrowOne.setText("›"); arrowOne.setTextColor(0xFFFFD99B); arrowOne.setTextSize(22); arrowOne.setGravity(Gravity.CENTER);
        network.addView(arrowOne, new LinearLayout.LayoutParams(dp(12), dp(42)));
        addGameMemoryNode(network, "◈", "MEMORY CORE", "Versioned saves");
        TextView arrowTwo = new TextView(activity); arrowTwo.setText("›"); arrowTwo.setTextColor(0xFFFFD99B); arrowTwo.setTextSize(22); arrowTwo.setGravity(Gravity.CENTER);
        network.addView(arrowTwo, new LinearLayout.LayoutParams(dp(12), dp(42)));
        addGameMemoryNode(network, "▯", "ANDROID", "Encrypted queue");
        TextView arrowThree = new TextView(activity); arrowThree.setText("›"); arrowThree.setTextColor(0xFFFFD99B); arrowThree.setTextSize(22); arrowThree.setGravity(Gravity.CENTER);
        network.addView(arrowThree, new LinearLayout.LayoutParams(dp(12), dp(42)));
        addGameMemoryNode(network, "⬡", "OWNER", "Private archive");
        LinearLayout.LayoutParams networkLp = new LinearLayout.LayoutParams(-1, -2);
        networkLp.topMargin = dp(12);
        card.addView(network, networkLp);

        int pendingCount = PrimeGameMemoryStore.pending(activity).length();
        TextView status = new TextView(activity);
        status.setText(pendingCount > 0
                ? pendingCount + " ENCRYPTED CHECKPOINT(S) WAITING TO SYNC"
                : "CLOUD MEMORY READY · AUTOMATIC CHECKPOINTS WHEN ONLINE");
        status.setTextColor(pendingCount > 0 ? 0xFFFFD99B : 0xFF8BE4D1);
        status.setTextSize(8);
        status.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        status.setGravity(Gravity.CENTER);
        status.setPadding(dp(5), dp(8), dp(5), dp(2));
        card.addView(status);

        TextView privacy = new TextView(activity);
        privacy.setText("AES-GCM DEVICE VAULT  ·  SHA-256 CHECKPOINTS  ·  NO GPS REQUIRED");
        privacy.setTextColor(0xFFFFDFA1);
        privacy.setTextSize(7.2f);
        privacy.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        privacy.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams privacyLp = new LinearLayout.LayoutParams(-1, -2);
        privacyLp.topMargin = dp(5);
        card.addView(privacy, privacyLp);

        Button sync = primaryButton("↻  SYNC GAME MEMORY");
        LinearLayout.LayoutParams syncLp = new LinearLayout.LayoutParams(-1, dp(44));
        syncLp.topMargin = dp(10);
        card.addView(sync, syncLp);
        sync.setOnClickListener(v -> {
            PrimeGameMemorySync.enqueue(activity);
            android.widget.Toast.makeText(activity, "Encrypted game memory has been queued for secure sync.", android.widget.Toast.LENGTH_SHORT).show();
        });

        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(-1, -2);
        cardLp.topMargin = dp(10);
        cardLp.bottomMargin = dp(4);
        body.addView(card, cardLp);
    }


    private void addGamePlayerIdentityCard() {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(13), dp(12), dp(13), dp(12));
        card.setBackground(gradient(0xFF0B263C, 0xFF15455A, 18, 0xFFD7B477));
        card.setElevation(dp(5));

        TextView avatar = PrimeGameUi.text(activity, "♞", 38, 0xFF16334A, true);
        avatar.setGravity(Gravity.CENTER);
        avatar.setBackground(gradient(0xFFF3D99E, 0xFF9B7042, 16, 0xFFFFE8B9));
        LinearLayout.LayoutParams avatarLp = new LinearLayout.LayoutParams(dp(67), dp(67));
        avatarLp.rightMargin = dp(12);
        card.addView(avatar, avatarLp);

        LinearLayout copy = new LinearLayout(activity);
        copy.setOrientation(VERTICAL);
        copy.setGravity(Gravity.CENTER_VERTICAL);
        TextView kicker = PrimeGameUi.text(activity, "PRIME TRADE  ·  PLAYER IDENTITY", 7, 0xFF8EE3E1, true);
        kicker.setLetterSpacing(.12f);
        TextView playerName = PrimeGameUi.text(activity, "Loading player profile…", 16, Color.WHITE, true);
        LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(-1, -2);
        nameLp.topMargin = dp(3);
        TextView playerTag = PrimeGameUi.text(activity, "PLAYER ID  ·  CONNECTING", 8, 0xFFFFDA9A, true);
        playerTag.setLetterSpacing(.08f);
        LinearLayout.LayoutParams tagLp = new LinearLayout.LayoutParams(-1, -2);
        tagLp.topMargin = dp(3);
        TextView rankLine = PrimeGameUi.text(activity, "RANK  ·  --     LEVEL  ·  --     SKILL  ·  --", 8, 0xFFD2E7EE, true);
        LinearLayout.LayoutParams rankLp = new LinearLayout.LayoutParams(-1, -2);
        rankLp.topMargin = dp(6);
        ProgressBar xp = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        xp.setMax(100);
        xp.setProgress(0);
        xp.setProgressTintList(android.content.res.ColorStateList.valueOf(0xFFE7C47E));
        xp.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0x667DA8BB));
        LinearLayout.LayoutParams xpLp = new LinearLayout.LayoutParams(-1, dp(7));
        xpLp.topMargin = dp(5);
        TextView totals = PrimeGameUi.text(activity, "GAMES  --     WINS  --     XP  --", 7, 0xFFAED5E2, true);
        LinearLayout.LayoutParams totalsLp = new LinearLayout.LayoutParams(-1, -2);
        totalsLp.topMargin = dp(5);
        copy.addView(kicker);
        copy.addView(playerName, nameLp);
        copy.addView(playerTag, tagLp);
        copy.addView(rankLine, rankLp);
        copy.addView(xp, xpLp);
        copy.addView(totals, totalsLp);
        card.addView(copy, new LinearLayout.LayoutParams(0, -2, 1f));

        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(-1, -2);
        cardLp.topMargin = dp(10);
        cardLp.bottomMargin = dp(9);
        body.addView(card, cardLp);
        PrimeGameUi.attachArcadeMotion(card);
        PrimeGameUi.applyArcadeDepth(card);

        if (remoteAction == null) {
            playerName.setText("PRIME TRADE PLAYER");
            playerTag.setText("PLAYER ID  ·  OFFLINE");
            return;
        }
        remoteAction.request("/api/game-zone-hub", "GET", null, (data, error) -> activity.runOnUiThread(() -> {
            if (!"game".equals(section) || !card.isAttachedToWindow()) return;
            JSONObject player = data == null ? null : data.optJSONObject("player");
            if (error != null || player == null) {
                playerName.setText("PLAYER PROFILE OFFLINE");
                playerTag.setText("Connect to PRIME TRADE to refresh your player identity.");
                return;
            }
            avatar.setText(player.optString("avatar_symbol", "♞"));
            playerName.setText(player.optString("display_name", "PRIME TRADE Player"));
            playerTag.setText("PLAYER ID  ·  " + player.optString("player_tag", "PT-00000000"));
            rankLine.setText("RANK  ·  " + player.optString("rank", "BRONZE")
                    + "     LEVEL  ·  " + player.optInt("level", 1)
                    + "     SKILL  ·  " + player.optInt("skill_rating", 1000));
            xp.setProgress(Math.max(0, Math.min(100, player.optInt("level_progress", 0))));
            totals.setText("GAMES  " + player.optInt("games_started", 0)
                    + "     WINS  " + player.optInt("games_won", 0)
                    + "     XP  " + player.optInt("xp_total", 0));
        }));
    }

    private void renderGameZone() {
        heading("PRIME ARCADE · NATIVE ANDROID GAME ZONE", "A standalone Android arcade with its own native game engines, graphics, controls and on-device progress. Solo games remain playable offline; internet is only for live multiplayer and optional social features.");
        PrimeArcadeHubHero arcadeHero = new PrimeArcadeHubHero(activity);
        LinearLayout.LayoutParams arcadeLp = new LinearLayout.LayoutParams(-1, dp(172));
        arcadeLp.topMargin = dp(6);
        arcadeLp.bottomMargin = dp(10);
        body.addView(arcadeHero, arcadeLp);
        TextView intro = new TextView(activity);
        intro.setText("18 NATIVE ANDROID GAMES   ·   OFFLINE SOLO PLAY   ·   LOCAL AI   ·   ON-DEVICE PROGRESS");
        intro.setTextColor(0xFFEBD6A8);
        intro.setTextSize(8.5f);
        intro.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        intro.setGravity(Gravity.CENTER);
        intro.setPadding(dp(10), dp(9), dp(10), dp(9));
        intro.setBackground(gradient(0xFF123846, 0xFF0A2534, 12, 0x66D8B675));
        body.addView(intro);
        addGameEvolutionDeck();
        addGamePlayerIdentityCard();
        addGameUtilityCard("AI GAME COACH",
                "Get strategy, move explanations, practice routines and Snooker shot guidance from the shared Game Coach.",
                "game_coach", "chart");
        addGameUtilityCard("LIVE MULTIPLAYER ARENA",
                "Resume your saved match or find an opponent in Chess, Checkers, Connect Four or Tic-Tac-Toe.",
                "game_online", "game");
        addGameUtilityCard("GAME FRIENDS, INVITES & GROUPS",
                "Manage the Android Game Zone Player Tag, friend requests and private gaming-friend conversations. This is a separate native Android social area.",
                "game_friends", "users");
        addGameConnectivityBanner();
        addPrimeCoreRuntimeUnit("GAME ZONE");

        cardTitle("PUZZLE & THINKING LABS");
        addGameCard("BLOCK PUZZLE", "20 missions · Crystal blocks · Combo clears", "PUZZLE 01", "game_block", 0xFF4AC7F4);
        addGameCard("SORT PUZZLE", "20 levels · Glass tubes · Hints & 3-star goals", "LOGIC 02", "game_sort", 0xFFB18AFF);
        addGameCard("2048 MERGE", "100 campaign levels · Combine glowing number tiles", "NUMBER LAB 03", "game_merge", 0xFFFFD477);
        addGameCard("WORD CONNECT", "20 levels · Tap or swipe letters · Word challenges", "WORD LAB 04", "game_word", 0xFFFFA76B);
        addGameCard("SUDOKU PRO", "100 logic stages · Verified unique solutions · Fewer hints", "BRAIN ARENA 05", "game_sudoku", 0xFF65C8E8);
        addGameCard("MEMORY MATCH", "100 stages · 6 to 20 matching pairs · Sharpness test", "MEMORY LAB 06", "game_memory", 0xFFC49BFF);
        addGameCard("PRIME SNAKE", "20 levels · Arcade survival · Personal best", "ARCADE 07", "game_snake", 0xFF49D8A7);
        cardTitle("CLASSIC & STRATEGY ARENA");
        addGameCard("CHESS PRO", "35 ranked levels · Fixed 3D perspective board · Offline match", "GRAND ARENA 08", "game_chess", 0xFFFFD477);
        addGameCard("TETRIS PRO", "100 arcade stages · Faster falling speed · Combo clears", "BLOCK ARENA 09", "game_tetris", 0xFF6EA8FF);
        addGameCard("CONNECT FOUR", "100 AI campaign levels · Challenge mode or two players", "STRATEGY 10", "game_connect", 0xFFFF8E9A);
        addGameCard("CHECKERS PRO", "100 strategy levels · Mandatory captures · Kings & multi-jumps", "TACTICS LAB 11", "game_checkers", 0xFF43D4A5);
        addGameCard("LUDO ARENA · OFFLINE AI / LIVE ROOMS", "Native Android board · Offline 1 vs AI · Live 2, 3 or 4-player rooms", "BOARD ARENA 12", "game_ludo", 0xFFFFC76C);
        cardTitle("REACTION & LOGIC CHALLENGES");
        addGameCard("TAP RUSH REFLEX", "5 rounds · Reaction speed · Personal best · Offline", "REFLEX LAB 12", "game_reflex", 0xFF42D9B7);
        addGameCard("TIC-TAC-TOE ARENA", "20 levels · Smart AI · Local two-player mode", "TACTICAL ARENA 13", "game_tictactoe", 0xFF64D9E8);
        addGameCard("MINESWEEPER PRO", "60 levels · Safe first tap · Flags · Growing minefields", "MINE LAB 14", "game_mines", 0xFFFFA76B);
        addGameCard("LIGHTS OUT", "60 solvable levels · Logic grid · Progressive difficulty", "LIGHT LAB 15", "game_lights", 0xFFFFD477);

        cardTitle("SPORTS & RACING ARENA");
        addGameCard("SNOOKER PRO","10 frames · Cue aim · Strike power · Ball physics","SPORTS 16","game_snooker",0xFF46BD94);
        addGameCard("CAR RACING PRO","20 stages · Neon 2.5D track · Traffic · Boost · Credits","RACING 17","game_racing",0xFF53BFE8);

        cardTitle("PLAYER CENTER");
        addGameUtilityCard("NEXUS TRAINING CIRCUIT","Three focused practice routes for logic, strategy and reflex. Each opens the existing native game.","game_training","game");
        addGameUtilityCard("Game Activity & Updates","Your level achievements and official app update notices.","game_notifications","bell");
        addGameUtilityCard("Game Files & Progress","Device-local game saves and achievement history only.","game_files","file");
        addGameMemoryUnitCard();
        addGameUtilityCard("Game App Settings","Game controls, app lock and app updates only.","game_settings","settings");
        addGameUtilityCard("Game Store & Collection","Game Credits and cosmetic equipment for every game. Membership plans are temporarily paused.","game_store","store");
        addGameUtilityCard("Game Analytics & Records","Live charts for completed rounds, verified wins, reward points and personal bests.","game_analytics","chart");
        addGameUtilityCard("Tournament Center","Create events, invite players, lock registration, check in and run seeded brackets.","game_tournaments","trophy");

        LinearLayout footer = new LinearLayout(activity);
        footer.setOrientation(VERTICAL);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(dp(10), dp(12), dp(10), dp(12));
        footer.setBackground(gradient(0xFF163F4A, 0xFF092938, 14, 0x66E1C184));
        footer.setElevation(dp(4));
        TextView safe = new TextView(activity);
        safe.setText("GAME ZONE ONLY  ·  ADS NEVER APPEAR IN BUSINESS MODULES");
        safe.setTextColor(0xFFFFE7B0);
        safe.setTextSize(8);
        safe.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        safe.setGravity(Gravity.CENTER);
        footer.addView(safe);
        LinearLayout.LayoutParams footerLp = new LinearLayout.LayoutParams(-1, -2);
        footerLp.topMargin = dp(2);
        body.addView(footer, footerLp);
        addGameAdsPrivacyOption();
    }

    private void renderNativeGameAnalytics(){
        heading("GAME ZONE ANALYTICS","Calculated from your saved PRIME TRADE game records. Charts update after verified game activity syncs.");
        if(!androidOnline()||remoteAction==null){
            empty("Connect to PRIME TRADE Official to load your latest verified Game Zone statistics. Offline personal-best records remain on this device.");
            Button back=primaryButton("←  RETURN TO GAME ZONE");back.setOnClickListener(v->render("game"));body.addView(back,new LinearLayout.LayoutParams(-1,dp(48)));return;
        }
        LinearLayout loading=new LinearLayout(activity);loading.setOrientation(VERTICAL);loading.setPadding(dp(12),dp(16),dp(12),dp(16));
        TextView wait=new TextView(activity);wait.setText("Calculating your saved Game Zone statistics…");wait.setTextColor(0xFF607887);wait.setTextSize(10);loading.addView(wait);body.addView(loading,new LinearLayout.LayoutParams(-1,-2));
        remoteAction.request("/api/game-zone-progress","GET",null,(data,error)->activity.runOnUiThread(()->{
            if(!"game_analytics".equals(section))return;
            body.removeView(loading);
            if(error!=null&&!error.trim().isEmpty()||data==null){empty(error==null?"Game analytics are temporarily unavailable.":error);return;}
            JSONObject totals=data.optJSONObject("totals");if(totals==null)totals=new JSONObject();
            metricGrid(new String[][]{
                {"Rounds completed",String.valueOf(totals.optInt("games_completed",0))},
                {"Verified wins",String.valueOf(totals.optInt("games_won",0))},
                {"Games started",String.valueOf(totals.optInt("games_started",0))},
                {"Reward points",String.valueOf(totals.optLong("reward_points",0))},
                {"Personal best",String.valueOf(totals.optLong("best_score",0))}
            });
            JSONArray stats=data.optJSONArray("stats");if(stats==null)stats=new JSONArray();
            ArrayList<JSONObject> rows=new ArrayList<>();
            for(int i=0;i<stats.length();i++){JSONObject item=stats.optJSONObject(i);if(item!=null)rows.add(item);}
            rows.sort((a,b)->Integer.compare(b.optInt("games_completed",0),a.optInt("games_completed",0)));
            cardTitle("VERIFIED COMPLETIONS BY GAME");
            int maxCompleted=1;for(JSONObject item:rows)maxCompleted=Math.max(maxCompleted,item.optInt("games_completed",0));
            int count=0;
            for(JSONObject item:rows){
                int value=Math.max(0,item.optInt("games_completed",0));
                if(value<=0)continue;
                addNativeGameAnalyticsBar(item.optString("game_title",gameStoreGameName(item.optString("game_code",""))),value,maxCompleted,0xFF2B9B91);
                count++;
            }
            if(count==0)empty("No verified completed game rounds are recorded for this account yet. These bars will appear after the first saved result.");
            cardTitle("PERSONAL BEST BY GAME");
            ArrayList<JSONObject> bestRows=new ArrayList<>(rows);
            bestRows.sort((a,b)->Long.compare(b.optLong("best_score",0),a.optLong("best_score",0)));
            int maxBest=1;for(JSONObject item:bestRows)maxBest=(int)Math.min(Integer.MAX_VALUE,Math.max(maxBest,item.optLong("best_score",0)));
            int bestCount=0;
            for(JSONObject item:bestRows){
                long value=Math.max(0,item.optLong("best_score",0));if(value<=0)continue;
                addNativeGameAnalyticsBar(item.optString("game_title",gameStoreGameName(item.optString("game_code",""))),value,maxBest,0xFFC49A59);bestCount++;
            }
            if(bestCount==0)empty("No personal-best scores are recorded yet.");
            TextView note=new TextView(activity);
            note.setText("REAL DATA ONLY  ·  Lifetime statistics from the signed-in player's saved Game Zone records. Practice paths never add wins, XP, points or scores.");
            note.setTextColor(0xFF748995);note.setTextSize(8);note.setLineSpacing(dp(2),1f);note.setPadding(dp(5),dp(10),dp(5),dp(8));body.addView(note);
            Button back=primaryButton("←  RETURN TO GAME ZONE");back.setOnClickListener(v->render("game"));LinearLayout.LayoutParams backLp=new LinearLayout.LayoutParams(-1,dp(48));backLp.topMargin=dp(7);body.addView(back,backLp);
        }));
    }

    private void addNativeGameAnalyticsBar(String label,long value,long maximum,int accent){
        LinearLayout row=new LinearLayout(activity);row.setOrientation(HORIZONTAL);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(9),dp(7),dp(9),dp(7));
        row.setBackground(outlined(0xFFF9FBFB,12,0xFFDDE7E9));
        TextView title=new TextView(activity);title.setText(label);title.setTextColor(0xFF2D4655);title.setTextSize(9);title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);title.setMaxLines(1);title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(title,new LinearLayout.LayoutParams(dp(112),-2));
        ProgressBar bar=new ProgressBar(activity,null,android.R.attr.progressBarStyleHorizontal);
        bar.setMax((int)Math.min(Integer.MAX_VALUE,Math.max(1,maximum)));
        bar.setProgress((int)Math.min(Integer.MAX_VALUE,Math.max(0,value)));
        if(android.os.Build.VERSION.SDK_INT>=21){
            bar.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));
            bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFFE5ECEB));
        }
        LinearLayout.LayoutParams barLp=new LinearLayout.LayoutParams(0,dp(12),1f);barLp.leftMargin=dp(7);barLp.rightMargin=dp(8);row.addView(bar,barLp);
        TextView number=new TextView(activity);number.setText(String.format(Locale.ROOT,"%,d",value));number.setTextColor(NAVY);number.setTextSize(9);number.setTypeface(Typeface.DEFAULT,Typeface.BOLD);number.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
        row.addView(number,new LinearLayout.LayoutParams(dp(55),-2));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(6);body.addView(row,lp);
    }

    private void renderNexusTrainingCircuit() {
        heading("NEXUS TRAINING CIRCUIT","Three structured practice paths. Choose a skill area and launch one of the existing PRIME TRADE games.");
        LinearLayout intro = new LinearLayout(activity);
        intro.setOrientation(VERTICAL);
        intro.setPadding(dp(16),dp(15),dp(16),dp(15));
        intro.setBackground(gradient(0xFF102E47,0xFF0A1F35,18,0x66D8B675));
        TextView kicker = new TextView(activity);
        kicker.setText("PLAYER DEVELOPMENT  ·  PRACTICE HUB");
        kicker.setTextColor(0xFFFFDFA1);
        kicker.setTextSize(8);
        kicker.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        kicker.setLetterSpacing(.12f);
        TextView title = new TextView(activity);
        title.setText("Train with purpose.");
        title.setTextColor(Color.WHITE);
        title.setTextSize(23);
        title.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
        TextView note = new TextView(activity);
        note.setText("Each path is a curated shortcut into the actual game engine. Scores, achievements and competitive results continue to use their normal game-specific verification rules.");
        note.setTextColor(0xFFD5E4EB);
        note.setTextSize(10);
        note.setLineSpacing(dp(3),1f);
        intro.addView(kicker);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(-1,-2);
        titleLp.topMargin=dp(6);
        intro.addView(title,titleLp);
        LinearLayout.LayoutParams noteLp = new LinearLayout.LayoutParams(-1,-2);
        noteLp.topMargin=dp(7);
        intro.addView(note,noteLp);
        LinearLayout.LayoutParams introLp = new LinearLayout.LayoutParams(-1,-2);
        introLp.bottomMargin=dp(11);
        body.addView(intro,introLp);

        cardTitle("PATH 01  ·  LOGIC MASTERY");
        addGameCard("SUDOKU PRO","Logic grids · Progressive difficulty · Focused reasoning.","LOGIC PATH 01","game_sudoku",0xFF79D8E7);
        addGameCard("BLOCK PUZZLE","Spatial reasoning · Crystal blocks · Combo clears.","LOGIC PATH 02","game_block",0xFF67BFF0);
        addGameCard("LIGHTS OUT","Switch-pattern logic · Solvable stages · Efficient moves.","LOGIC PATH 03","game_lights",0xFF90A6F0);
        cardTitle("PATH 02  ·  STRATEGY MINDSET");
        addGameCard("CHESS PRO","Plan ahead · Tactical play · Classic strategy.","STRATEGY PATH 01","game_chess",0xFFE9C77F);
        addGameCard("CHECKERS PRO","Mandatory captures · Multi-jumps · King promotion.","STRATEGY PATH 02","game_checkers",0xFF70D6B1);
        addGameCard("CONNECT FOUR","Pattern planning · Two-player tactics · Smart choices.","STRATEGY PATH 03","game_connect",0xFFFF9EA8);
        cardTitle("PATH 03  ·  REFLEX & ARCADE");
        addGameCard("TAP RUSH REFLEX","Reaction timing · Five rounds · Personal best.","REFLEX PATH 01","game_reflex",0xFF8DE0B9);
        addGameCard("PRIME SNAKE","Twenty stages · Precision movement · Survival.","REFLEX PATH 02","game_snake",0xFF62D4A5);
        addGameCard("TETRIS PRO","Stacking rhythm · Faster stages · Combo clears.","REFLEX PATH 03","game_tetris",0xFF76AFFF);

        cardTitle("FAIR-PLAY TRAINING RULES");
        addListRow("Real game engines","Every path opens a game already included in PRIME TRADE.","NO NEW GAME ENGINE REQUIRED");
        addListRow("Verified achievements","No practice shortcut creates fake wins, XP, Game Credits or tournament results.","NORMAL GAME RULES APPLY");
        addListRow("Membership fairness","Memberships do not increase game strength or change multiplayer rules.","COSMETIC BENEFITS ONLY");
        Button back=primaryButton("←  RETURN TO GAME ZONE");
        back.setOnClickListener(v->render("game"));
        LinearLayout.LayoutParams backLp=new LinearLayout.LayoutParams(-1,dp(48));
        backLp.topMargin=dp(8);
        body.addView(back,backLp);
    }

    private void addGameUtilityCard(String title,String description,String destination,String icon){
        LinearLayout card=new LinearLayout(activity);card.setOrientation(HORIZONTAL);card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(14),dp(11),dp(13),dp(11));card.setMinimumHeight(dp(74));
        GradientDrawable utilityFace=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF194554,0xFF0A2939,0xFF071D2D});
        utilityFace.setCornerRadius(dp(15));utilityFace.setStroke(dp(1),0x66D8B675);
        card.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x44FFFFFF),utilityFace,null));
        card.setElevation(dp(4));card.setClipToOutline(true);
        TextView emblem=new TextView(activity);emblem.setText("bell".equals(icon)?"🔔":"file".equals(icon)?"▣":"game".equals(icon)?"♟":"chart".equals(icon)?"▥":"globe".equals(icon)?"◎":"users".equals(icon)?"♧":"⚙");
        emblem.setTextSize(21);emblem.setTextColor(0xFF3B2B1B);emblem.setGravity(Gravity.CENTER);
        emblem.setBackground(gradient(0xFFFFF0C9,0xFFC89452,11,0xFFFFEBC1));
        emblem.setElevation(dp(3));card.addView(emblem,new LinearLayout.LayoutParams(dp(44),dp(44)));
        LinearLayout copy=new LinearLayout(activity);copy.setOrientation(VERTICAL);copy.setPadding(dp(10),0,dp(4),0);
        TextView name=new TextView(activity);name.setText(title);name.setTextColor(Color.WHITE);name.setTextSize(12);name.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        TextView note=new TextView(activity);note.setText(description);note.setTextColor(0xFFD5E5EB);note.setTextSize(9);note.setMaxLines(2);
        copy.addView(name);LinearLayout.LayoutParams noteLp=new LinearLayout.LayoutParams(-1,-2);noteLp.topMargin=dp(3);copy.addView(note,noteLp);
        card.addView(copy,new LinearLayout.LayoutParams(0,-2,1));
        TextView arrow=new TextView(activity);arrow.setText("›");arrow.setTextColor(0xFFFFD987);arrow.setTextSize(25);
        card.addView(arrow,new LinearLayout.LayoutParams(dp(22),-2));card.setContentDescription(title+". "+description+". Open.");
        card.setOnClickListener(v->render(destination));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(8);body.addView(card,lp);
    }
    private void addGameConnectivityBanner() {
        boolean online = androidOnline();
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(12), dp(9), dp(12), dp(9));
        card.setBackground(gradient(online ? 0xFF123B3F : 0xFF3F3020,
                online ? 0xFF082A34 : 0xFF211E1C, 12,
                online ? 0x8875D9B2 : 0x88E2BE7A));
        TextView dot = new TextView(activity);
        dot.setText("●");
        dot.setTextColor(online ? 0xFF77E8BA : 0xFFFFD27A);
        dot.setTextSize(16);
        dot.setGravity(Gravity.CENTER);
        card.addView(dot, new LinearLayout.LayoutParams(dp(22), dp(28)));
        LinearLayout copy = new LinearLayout(activity);
        copy.setOrientation(VERTICAL);
        copy.setPadding(dp(7), 0, 0, 0);
        TextView title = new TextView(activity);
        title.setText(online ? "ONLINE · OFFLINE PLAY ALSO READY" : "OFFLINE ARCADE READY");
        title.setTextColor(online ? 0xFFB8F4DB : 0xFFFFE2AC);
        title.setTextSize(9);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setLetterSpacing(.065f);
        TextView detail = new TextView(activity);
        detail.setText(online
                ? "All 18 native solo games run on this phone. Live multiplayer, friend chat and cloud sync use internet only."
                : "All 18 native solo games remain playable offline. Live multiplayer and social features reconnect when internet returns.");
        detail.setTextColor(0xFFE0E8E4);
        detail.setTextSize(8.5f);
        detail.setLineSpacing(dp(1), 1f);
        copy.addView(title);
        LinearLayout.LayoutParams detailLp = new LinearLayout.LayoutParams(-1, -2);
        detailLp.topMargin = dp(3);
        copy.addView(detail, detailLp);
        card.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(-1, -2);
        cardLp.bottomMargin = dp(9);
        body.addView(card, cardLp);
    }

    private void renderGameOnline(){
        if (!androidOnline()) {
            heading("ONLINE FRIENDLY ARENA · INTERNET REQUIRED",
                    "Live opponents and room synchronisation need internet. Native solo games remain available offline.");
            cardTitle("MULTIPLAYER GAME LIST");
            addListRow("LUDO PRO · 2–4 PLAYERS",
                    "The native Ludo board is available offline against PRIME TRADE AI. Connect to the internet to create or join private 2, 3 or 4-player rooms.",
                    "2 / 3 / 4 SEATS");
            Button openOfflineLudo=primaryButton("OPEN LUDO PRO · OFFLINE / LIVE ARENA");
            openOfflineLudo.setOnClickListener(v->render("game_ludo"));
            body.addView(openOfflineLudo);
            addListRow("HEAD-TO-HEAD GAMES",
                    "Chess, Checkers, Connect Four and Tic-Tac-Toe support their local modes. Online head-to-head rooms reconnect when validated internet returns.",
                    "LOCAL PLAY READY");
            Button back = actionButton("←  Return to Game Zone");
            back.setOnClickListener(v -> render("game"));
            body.addView(back);
            return;
        }
        heading("ONLINE FRIENDLY ARENA · MULTIPLAYER GAME LIST","Choose Ludo for 2, 3 or 4-player tables, or open the head-to-head arena for Chess, Checkers, Connect Four and Tic-Tac-Toe.");
        cardTitle("MULTIPLAYER GAME LIST");
        addListRow("LUDO PRO · 2–4 PLAYER ARENA",
                "Create a private two-player duel or a 3 / 4-seat table. Share a six-character invite code, wait for all seats, then start the live server-verified Ludo board.",
                "2 / 3 / 4 SEATS");
        Button openLudo=primaryButton("OPEN LUDO PRO ARENA · 2 / 3 / 4 PLAYERS");
        openLudo.setOnClickListener(v->render("game_ludo"));
        body.addView(openLudo);
        cardTitle("HEAD-TO-HEAD ARENA");
        try {
            PrimeFriendlyArenaView arena = new PrimeFriendlyArenaView(activity, remoteAction, () -> render("game"));
            body.addView(arena, new LinearLayout.LayoutParams(-1, -2));
        } catch (RuntimeException error) {
            android.util.Log.e("PRIME TRADE", "Online Friendly Arena could not be opened.", error);
            showGameOpenError("Online Friendly Arena");
        }
    }

    private void renderGameNotifications(){
        heading("Game Activity & Updates","Game achievements and app-version notices only. No business alerts are shown here.");
        cardTitle("Official app updates");
        if(appUpdateAvailable){
            addListRow("A new PRIME TRADE app version is available","Version "+(latestAppVersion.isEmpty()?"newer":latestAppVersion)+" is ready. Open Game App Settings to install the signed update.","UPDATE AVAILABLE");
            Button update=primaryButton("Open Game App Settings");update.setOnClickListener(v->render("game_settings"));body.addView(update);
        }else{
            addListRow("App update service",appUpdateStatus,appVersionLabel());
            Button check=actionButton("Check for app updates");check.setOnClickListener(v->{if(checkAppUpdateAction!=null)checkAppUpdateAction.run();});body.addView(check);
        }
        cardTitle("Your game achievements");JSONArray events=PrimeGameActivityLog.read(activity);
        if(events.length()==0){empty("Your game achievements will appear here when you complete a level, finish a challenge or set a personal record.");return;}
        java.text.SimpleDateFormat df=new java.text.SimpleDateFormat("dd MMM yyyy · hh:mm a",Locale.US);
        for(int i=0;i<events.length();i++){JSONObject e=events.optJSONObject(i);if(e==null)continue;long at=e.optLong("created_at",0);
            addListRow(e.optString("game","PRIME GAME")+" · "+e.optString("title","Game achievement"),e.optString("detail",""),at>0?df.format(new java.util.Date(at)):"");}
    }
    private void renderGameFiles(){
        heading("Game Files & Progress","A read-only view of local game progress. Business files are unavailable to Gaming Only accounts.");
        JSONArray events=PrimeGameActivityLog.read(activity);
        addListRow("Saved game achievements",events.length()+" game event(s) stored locally on this phone.","GAME DATA ONLY");
        addListRow("Business documents","Invoices, payment proofs, supplier bills and customer files are not available in this account.","NO ACCESS");
        addListRow("Storage boundary","Only game score and achievement history is listed here. Shared and Android-wide files are not browsed.","PRIVATE STORAGE");
        cardTitle("Saved game activity");
        if(events.length()==0)empty("No game activity has been saved yet. Play a game to create your first local progress entry.");
        else{java.text.SimpleDateFormat df=new java.text.SimpleDateFormat("dd MMM yyyy · hh:mm a",Locale.US);
            for(int i=0;i<events.length();i++){JSONObject e=events.optJSONObject(i);if(e==null)continue;long at=e.optLong("created_at",0);
                addListRow(e.optString("game","PRIME GAME")+" · "+e.optString("title","Achievement"),e.optString("detail",""),at>0?df.format(new java.util.Date(at)):"");}}
        Button feed=primaryButton("Open Game Activity & Updates");feed.setOnClickListener(v->render("game_notifications"));body.addView(feed);
    }
    private void renderMandatoryUpdate(){
        heading("Update required to continue",
                "A new, official PRIME TRADE Android version is marked mandatory for every account. Update the app before you can continue using business features or Game Zone.");
        cardTitle("REQUIRED OFFICIAL UPDATE");
        addListRow("Installed version",appVersionLabel(),"UPDATE REQUIRED");
        addListRow("Required version",latestAppVersion.isEmpty()?"Latest signed release":latestAppVersion,"MANDATORY");
        if(!appUpdateNotes.isEmpty())addListRow("Release notes",appUpdateNotes,"OFFICIAL RELEASE");
        addListRow("Why this screen is locked",
                "This version is below the minimum supported version published with the verified PRIME TRADE release. Your account and saved records remain on the server / encrypted phone storage; this update does not delete them.",
                "SECURITY POLICY");
        Button install=primaryButton("Download required update · "+(latestAppVersion.isEmpty()?"Open release":latestAppVersion));
        install.setOnClickListener(v->{if(installAppUpdateAction!=null)installAppUpdateAction.run();});
        body.addView(install,new LinearLayout.LayoutParams(-1,dp(50)));
        Button check=actionButton("Check update status again");
        check.setOnClickListener(v->{if(checkAppUpdateAction!=null)checkAppUpdateAction.run();});
        LinearLayout.LayoutParams checkLp=new LinearLayout.LayoutParams(-1,dp(48));
        checkLp.topMargin=dp(9);
        body.addView(check,checkLp);
        addListRow("Installation",BuildConfig.PT_PLAY_STORE_DISTRIBUTION
                ?"Complete the update in Google Play, then reopen PRIME TRADE."
                :"Open the official GitHub release, install the signed APK using Android's installer, then reopen PRIME TRADE.",
                "ANDROID CONFIRMATION");
    }

    private void renderGameSettings(){
        heading("Game App Settings","Only personal gameplay preferences, app lock and signed app updates are available here.");
        cardTitle("Gameplay");
        addPremiumToggle("Haptic touch feedback","Vibration feedback during supported game actions.","haptics_enabled",true);
        addPremiumToggle("Reduced motion","Use calmer transitions and reduce decorative movement where supported.","reduced_motion",false);
        addListRow("Active graphics profile",
                PrimeGamePerformanceProfile.selectedLabel(activity),
                "DEVICE OPTIMIZED");
        Button graphics = actionButton("Change graphics preset · " + PrimeGamePerformanceProfile.selectedLabel(activity));
        graphics.setOnClickListener(v -> {
            PrimeGamePerformanceProfile.cycleSelectedTier(activity);
            Toast.makeText(activity, "Graphics profile: " + PrimeGamePerformanceProfile.selectedLabel(activity),
                    Toast.LENGTH_SHORT).show();
            render("game_settings");
        });
        body.addView(graphics, new LinearLayout.LayoutParams(-1, -2));
        addListRow("Performance behavior",
                "Decorative effects adapt to the selected profile; direct game input keeps its full responsive update loop.",
                "INPUT PRIORITY");
        cardTitle("App protection");addListRow("App lock","The Android app lock remains available. Device PIN or biometrics are handled by Android.","DEVICE SECURITY");
        Button lock=actionButton("Lock PRIME TRADE app now");lock.setOnClickListener(v->{if(appLockAction!=null)appLockAction.run();});body.addView(lock);
        cardTitle("Signed app updates");addListRow("Installed version",appVersionLabel(),"THIS PHONE");
        addListRow("Update service",appUpdateStatus,appUpdateMandatory?"MANDATORY UPDATE":(appUpdateAvailable?"UPDATE AVAILABLE":"RELEASE CHECK"));
        if(!latestAppVersion.isEmpty())addListRow("Latest published version",latestAppVersion,"SIGNED RELEASE");
        if(appUpdateMandatory)addListRow("Access policy","You must install the required version before using PRIME TRADE again.","ACCESS LOCKED");
        Button check=actionButton("Check & download latest app update");check.setOnClickListener(v->{if(checkAppUpdateAction!=null)checkAppUpdateAction.run();});body.addView(check);
        if(appUpdateAvailable){Button install=primaryButton("Install update "+latestAppVersion);install.setOnClickListener(v->{if(installAppUpdateAction!=null)installAppUpdateAction.run();});body.addView(install);}
        addListRow("Business options","Tax, currency, customers, payments, invoices, supplier management and workspace sync are hidden from this account.","OWNER CONTROLLED");
    }
    private void addGameAdsPrivacyOption() {
        if (!BuildConfig.PT_ADS_ENABLED) return;
        Button privacy = actionButton("Manage Game Zone ad privacy choices");
        privacy.setOnClickListener(v -> PrimeTradeAds.showPrivacyOptions(activity));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(7);
        body.addView(privacy, lp);
    }

    private void renderPrimeSnake() {
        heading("Prime Snake · 20 Levels", "A growing arcade challenge with saved local records. Fully offline and separate from business data.");
        try {
            PrimeSnakeGameView gameView = new PrimeSnakeGameView(activity);
            body.addView(gameView, new LinearLayout.LayoutParams(-1, -2));
            if (BuildConfig.PT_ADS_ENABLED) {
                TextView adPolicy = new TextView(activity);
                adPolicy.setText("GAME ZONE ADS ONLY · General-audience (G) content filter · No ads in business modules");
                adPolicy.setTextColor(MUTED);
                adPolicy.setTextSize(10);
                adPolicy.setPadding(dp(6), dp(10), dp(6), dp(5));
                body.addView(adPolicy);
                addGameAdsPrivacyOption();
            }
        } catch (RuntimeException error) {
            android.util.Log.e("PRIME TRADE", "Quick Break game could not be opened.", error);
            showGameOpenError("Prime Snake");
        }
    }

    private void renderBlockPuzzle() {
        heading("Block Puzzle · 20 Levels", "Complete staged line-clear missions, build combos and unlock all 20 crystal challenges.");
        try {
            body.addView(new PrimeBlockPuzzleGameView(activity), new LinearLayout.LayoutParams(-1, -2));
            addGameAdsPrivacyOption();
        } catch (RuntimeException error) {
            android.util.Log.e("PRIME TRADE", "Block Puzzle could not be opened.", error);
            showGameOpenError("Block Puzzle");
        }
    }

    private void renderSortPuzzle() {
        heading("Sort Puzzle · 20 Levels", "Pour matching colours into full glass tubes, earn stars and unlock harder stages.");
        try {
            body.addView(new PrimeSortPuzzleGameView(activity), new LinearLayout.LayoutParams(-1, -2));
            addGameAdsPrivacyOption();
        } catch (RuntimeException error) {
            android.util.Log.e("PRIME TRADE", "Sort Puzzle could not be opened.", error);
            showGameOpenError("Sort Puzzle");
        }
    }

    private void renderWordConnect() {
        heading("Word Connect", "Swipe letters to uncover every word. Your progress and scores are saved on this device.");
        try {
            body.addView(new PrimeWordConnectGameView(activity), new LinearLayout.LayoutParams(-1, -2));
            addGameAdsPrivacyOption();
        } catch (RuntimeException error) {
            android.util.Log.e("PRIME TRADE", "Word Connect could not be opened.", error);
            showGameOpenError("Word Connect");
        }
    }

    private void renderExpandedGame(String code) {
        String title;
        String detail;
        switch(code) {
            case "merge":
                title = "2048 Merge · 100 Levels";
                detail = "Combine matching number tiles through seven progressive campaign ranks.";
                break;
            case "memory":
                title = "Memory Match · 100 Levels";
                detail = "Find the matching pairs as the card grid and challenge grow.";
                break;
            case "sudoku":
                title = "Sudoku Pro · 100 Levels";
                detail = "A generated 9×9 number challenge with verified unique solutions and fewer hints at higher ranks.";
                break;
            case "tetris":
                title = "Tetris Pro · 100 Levels";
                detail = "Rotate crystal blocks, clear line targets and survive increasing speed.";
                break;
            case "connect":
                title = "Connect Four · 100 Levels";
                detail = "Challenge the PRIME TRADE opponent or play local two-player matches.";
                break;
            default:
                title = "Checkers Pro · 100 Levels";
                detail = "Mandatory captures, multi-jumps, king promotion and rising opponent difficulty.";
                break;
        }
        heading(title, detail + " Progress is saved on this device and stays separate from business records.");
        try {
            body.addView(new PrimeExpandedGamesView(activity, code),
                    new LinearLayout.LayoutParams(-1, -2));
            addGameAdsPrivacyOption();
        } catch (RuntimeException error) {
            android.util.Log.e("PRIME TRADE", "Expanded Game Zone title could not be opened: " + code, error);
            showGameOpenError(title);
        }
    }

    private void renderSportsGame(String code) {
        boolean snooker="snooker".equals(code);
        String title=snooker?"Snooker Pro · 10 Frames":"Car Racing Pro · 20 Stages";
        String detail=snooker
                ?"A native sports table with cue aiming, strike power, ball collisions, pockets and progressive frames."
                :"A native 2.5D racing track with three lanes, traffic, collectible credits, boost and stage progression.";
        heading(title,detail+" Your offline progress is encrypted and synced through the shared Game Memory Unit.");
        try {
            MainActivity host=activity instanceof MainActivity?(MainActivity)activity:null;
            PrimeSportsGamesView.ResultListener listener=host==null?null:(gameCode,gameTitle,score,levelReached,unlockedTo,won)->
                    host.recordNativeGameResult(gameCode,gameTitle,score,levelReached,unlockedTo,won);
            body.addView(new PrimeSportsGamesView(activity,code,listener,remoteAction),new LinearLayout.LayoutParams(-1,-2));
            addGameAdsPrivacyOption();
        } catch(RuntimeException error) {
            android.util.Log.e("PRIME TRADE","Sports Game Zone title could not be opened: "+code,error);
            showGameOpenError(title);
        }
    }

    private void renderNativeNewGame(String code) {
        String title = "tictactoe".equals(code) ? "Tic-Tac-Toe Arena · 20 Levels"
                : "mines".equals(code) ? "Minesweeper Pro · 60 Levels" : "Lights Out · 60 Levels";
        String detail = "tictactoe".equals(code) ? "A playable three-in-a-row strategy game with a progressive PRIME TRADE AI and local two-player mode."
                : "mines".equals(code) ? "A playable minefield puzzle with a guaranteed safe first reveal, flags and progressive difficulty."
                : "A playable 5×5 light puzzle. Every generated level is solvable and campaign progress is saved locally.";
        heading(title, detail + " Progress is saved on this device and stays separate from business records.");
        try {
            body.addView(new PrimeNewGamesView(activity, code), new LinearLayout.LayoutParams(-1, -2));
            addGameAdsPrivacyOption();
        } catch (RuntimeException error) {
            android.util.Log.e("PRIME TRADE", "Native mini-game could not be opened: " + code, error);
            showGameOpenError(title);
        }
    }

    private void renderChess() {
        heading("Chess Pro · Two Players", "A straight 90-degree top-down chess table with raised, sculpted 3D pieces, legal moves and full chess rules.");
        try {
            body.addView(new PrimeChessGameView(activity), new LinearLayout.LayoutParams(-1, -2));
            addGameAdsPrivacyOption();
        } catch (RuntimeException error) {
            android.util.Log.e("PRIME TRADE", "Chess Pro could not be opened.", error);
            showGameOpenError("Chess Pro");
        }
    }

    private void showGameOpenError(String game) {
        TextView message = new TextView(activity);
        message.setText(game + " could not start on this device. Your business records are safe. Please return to Game Zone and try again.");
        message.setTextColor(NAVY);
        message.setTextSize(13);
        message.setPadding(dp(14), dp(14), dp(14), dp(14));
        message.setBackground(round(0xFFFFF3E4, 14));
        body.addView(message, new LinearLayout.LayoutParams(-1, -2));
        Button retry = new Button(activity);
        retry.setText("TRY AGAIN");
        retry.setOnClickListener(v -> render(section));
        body.addView(retry, new LinearLayout.LayoutParams(-1, -2));
    }

    private void renderSyncCenter(){
        heading("Sync Center","Owner-only view of encrypted offline records, connection state and local data health.");
        int total=store.pendingCount();
        int failed=store.failedCount();
        int pending=(total>=0&&failed>=0)?Math.max(0,total-failed):-1;
        addListRow("Connection",
                androidOnline()?"Internet connection is validated. Each queued record still requires Official server confirmation."
                        :"Offline mode is active. Saved records remain on this device until a secure connection is available.",
                androidOnline()?"ONLINE":"OFFLINE");
        if(total<0||failed<0){
            addListRow("Local queue","The queue status could not be verified. Do not clear app storage or uninstall the app.","PROTECT LOCAL DATA");
        }else{
            addListRow("Pending sync",pending+" encrypted record(s) waiting for server confirmation.",
                    pending>0?"WAITING":"CLEAR");
            addListRow("Failed / quarantined",failed+" record(s) need review. Corrupt records remain quarantined and are not automatically retried.",
                    failed>0?"REVIEW REQUIRED":"CLEAR");
            addListRow("Total local queue",String.valueOf(total),"DEVICE ONLY");
        }
        addListRow("Last successful refresh",store.latestSyncLabel(),"");
        String error=store.lastError();
        if(error!=null&&!error.isEmpty())addListRow("Latest sync issue",error,"SYNC ERROR");
        String integrity=store.integrityWarning();
        if(integrity!=null&&!integrity.isEmpty())addListRow("Local data integrity",integrity,
                "DO NOT CLEAR APP DATA");
        else addListRow("Local data integrity","No local integrity warning is currently recorded.",
                store.verifyDatabaseIntegrity()?"CHECK PASSED":"CHECK NEEDS REVIEW");

        Button sync=primaryButton("↻  Sync now");
        sync.setOnClickListener(v->{sync.setEnabled(false);syncAction.run();});
        body.addView(sync);
        Button retry=actionButton("Retry retryable failures");
        retry.setOnClickListener(v->{retry.setEnabled(false);retryAction.run();});
        body.addView(retry);
        Button home=actionButton("Back to Dashboard");
        home.setOnClickListener(v->render("dashboard"));
        body.addView(home);
        TextView note=new TextView(activity);
        note.setText("Security rule: pending entries stay encrypted on this phone until Official accepts them. Quarantined records are retained for recovery; this screen never deletes or repairs financial data automatically.");
        note.setTextColor(MUTED);
        note.setTextSize(10);
        note.setPadding(dp(4),dp(8),dp(4),dp(4));
        body.addView(note);
    }

    private void renderChat(){
        heading("PRIME TRADE Messages",
                "Private one-to-one employee conversations and team groups. Only current conversation members can read messages.");
        if(remoteAction==null||!androidOnline()){
            empty("Connect to PRIME TRADE to load private messages. Chats are not copied into the offline business-record queue.");
            return;
        }
        PrimeNativeChatView chat=new PrimeNativeChatView(activity,remoteAction);
        LinearLayout.LayoutParams chatLp=new LinearLayout.LayoutParams(-1,-2);
        chatLp.topMargin=dp(5);
        body.addView(chat,chatLp);
    }

    private void renderGameFriendsChat() {
        heading("GAME ZONE · ANDROID PLAYER FRIENDS",
                "This is the separate Android Game Zone social area. Friend lookup and private player messages need internet; native solo games remain offline.");
        if(remoteAction==null||!androidOnline()){
            empty("Game Friends is an online social feature. Your native Android games remain available offline.");
        }else{
            PrimeNativeGameFriendsChatView friends=new PrimeNativeGameFriendsChatView(activity,remoteAction);
            LinearLayout.LayoutParams friendsLp=new LinearLayout.LayoutParams(-1,-2);
            friendsLp.topMargin=dp(5);
            body.addView(friends,friendsLp);
        }
        Button back=actionButton("←  RETURN TO ANDROID GAME ZONE");
        back.setOnClickListener(v->render("game"));
        LinearLayout.LayoutParams backLp=new LinearLayout.LayoutParams(-1,dp(46));
        backLp.topMargin=dp(7);
        body.addView(back,backLp);
    }

    private void renderLudoArena() {
        heading("LUDO PRO · NATIVE OFFLINE + LIVE ARENA",
                "Play offline against PRIME TRADE AI, or create and join server-verified 2, 3 or 4-player private rooms. Invite friends by code and start once every seat is filled.");
        try {
            PrimeLudoArenaView ludo=new PrimeLudoArenaView(activity,remoteAction);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
            lp.topMargin=dp(5);
            body.addView(ludo,lp);
        } catch (OutOfMemoryError allocationError) {
            // Do not let a renderer allocation failure terminate the whole business workspace.
            android.util.Log.e("PRIME TRADE","Ludo renderer ran out of memory while opening.",allocationError);
            body.removeAllViews();
            heading("LUDO · LOW-MEMORY SAFE MODE",
                    "The app kept your workspace open. Close other screens and retry the lightweight arena.");
            System.gc();
            empty("Ludo could not reserve enough graphics memory on this device. Your saved PRIME TRADE records remain untouched.");
            Button retry=actionButton("RETRY LUDO ARENA");
            retry.setOnClickListener(v->render("game_ludo"));
            body.addView(retry);
            return;
        }
        Button back=actionButton("←  BACK TO ONLINE ARENA");
        LinearLayout.LayoutParams backLp=new LinearLayout.LayoutParams(-1,dp(45));
        backLp.topMargin=dp(8);
        body.addView(back,backLp);
        back.setOnClickListener(v->render("game_online"));
    }

    private void renderNotifications(){
        heading("Notifications & activity","Business alerts are limited to modules approved by the Owner.");
        if(isOwner()){
            int pending=store.pendingCount(),failed=store.failedCount();
            if(pending<0||failed<0)addListRow("Local queue status could not be verified","Saved records remain protected on this phone.","PROTECT LOCAL DATA");
            else if(failed>0)addListRow("Sync needs attention",store.lastError()==null?"One or more queued records need attention.":store.lastError(),failed+" failed / quarantined record(s)");
            else if(pending>0)addListRow("Records waiting to sync",pending+" encrypted record(s) are waiting for Official confirmation.","PENDING SYNC");
            else addListRow("All caught up","There are no pending offline records on this device.","SYNC QUEUE CLEAR");
            addListRow(androidOnline()?"Internet available":"Offline mode",androidOnline()?"Server confirmation is required for each queued record.":"Supported offline features remain available.","");
            Button sync=primaryButton("↻  Sync now");sync.setOnClickListener(v->syncAction.run());body.addView(sync);
            Button retry=actionButton("Retry failed records");retry.setOnClickListener(v->retryAction.run());body.addView(retry);
        }
        boolean shown=false;
        if(allowed("cash_memos")){cardTitle("Recent invoices");addRecentRows(latestRows(sortedNewestFirst(store.rows("invoices"),"invoices"),5),"invoices","invoice_no","customer_name","total");shown=true;}
        if(allowed("payments")){cardTitle("Recent payments");addRecentRows(latestRows(sortedNewestFirst(store.rows("payments"),"payments"),5),"payments","customer_name","method","amount");shown=true;}
        if(allowed("expenses")){cardTitle("Recent expenses");addRecentRows(latestRows(sortedNewestFirst(store.rows("expenses"),"expenses"),5),"expenses","title","category","amount");shown=true;}
        if(!shown&&!isOwner())empty("No business notification module has been granted to your account.");
    }

    private LinearLayout navItem(String glyph,String label,String page) {
        LinearLayout item=new LinearLayout(activity);
        item.setOrientation(VERTICAL);
        item.setGravity(Gravity.CENTER);
        item.setPadding(dp(3),dp(4),dp(3),dp(3));
        item.setTag(page);
        String iconName="dashboard".equals(page)?"home":"notifications".equals(page)?"bell":"settings".equals(page)?"settings":"message-circle";
        SmartIconView icon=new SmartIconView(activity,iconName,0xFFC2D2DC,0x18FFFFFF);
        TextView title=new TextView(activity);
        title.setText(label);title.setTextSize(8.5f);
        title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);title.setGravity(Gravity.CENTER);
        FrameLayout iconFrame=new FrameLayout(activity);
        iconFrame.addView(icon,new FrameLayout.LayoutParams(dp(25),dp(25),Gravity.CENTER));
        if("chat".equals(page)){
            TextView badge=new TextView(activity);
            badge.setTextColor(Color.WHITE);
            badge.setTextSize(8);
            badge.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
            badge.setGravity(Gravity.CENTER);
            badge.setMinWidth(dp(17));
            badge.setMinHeight(dp(17));
            badge.setPadding(dp(3),0,dp(3),0);
            badge.setBackground(round(0xFFE34F63,10));
            badge.setElevation(dp(4));
            badge.setVisibility(View.GONE);
            FrameLayout.LayoutParams badgeLp=new FrameLayout.LayoutParams(-2,dp(17),Gravity.TOP|Gravity.RIGHT);
            badgeLp.topMargin=-dp(2);
            badgeLp.rightMargin=-dp(3);
            iconFrame.addView(badge,badgeLp);
            messengerUnreadBadge=badge;
        }
        item.addView(iconFrame,new LinearLayout.LayoutParams(dp(25),dp(25)));
        item.addView(title,new LinearLayout.LayoutParams(-1,dp(17)));
        item.setOnClickListener(v->render(page));
        item.setHapticFeedbackEnabled(hapticsEnabled());
        return item;
    }

    private void updateNavigation() {
        if(bottomNav==null)return;
        if(isGameSection(section)||"update_required".equals(section)){bottomNav.setVisibility(View.GONE);return;}
        int visible=0;
        for(int i=0;i<bottomNav.getChildCount();i++){
            View child=bottomNav.getChildAt(i);
            String page=String.valueOf(child.getTag());
            boolean permitted=canOpenSection(page);child.setVisibility(permitted?View.VISIBLE:View.GONE);
            if(permitted)visible++;
            boolean selected=page.equals(section)
                    ||("dashboard".equals(page)&&!"notifications".equals(section)&&!"settings".equals(section)&&!"chat".equals(section));
            int color=selected?0xFFFFDFA1:0xFFC5D5DE;
            child.setBackground(selected?gradient(0xFF245362,0xFF176861,13,0x66E4BF79):round(0x12FFFFFF,13));
            if(child instanceof LinearLayout){
                LinearLayout item=(LinearLayout)child;
                for(int j=0;j<item.getChildCount();j++){
                    View part=item.getChildAt(j);
                    if(part instanceof TextView&&part!=messengerUnreadBadge)((TextView)part).setTextColor(color);
                    if(part instanceof SmartIconView)((SmartIconView)part).setTint(color);
                    if(part instanceof FrameLayout){
                        FrameLayout iconFrame=(FrameLayout)part;
                        for(int k=0;k<iconFrame.getChildCount();k++){
                            View nested=iconFrame.getChildAt(k);
                            if(nested instanceof SmartIconView)((SmartIconView)nested).setTint(color);
                            else if(nested instanceof TextView&&nested!=messengerUnreadBadge)((TextView)nested).setTextColor(color);
                        }
                    }
                }
            }
        }
        bottomNav.setVisibility(visible>0?View.VISIBLE:View.GONE);
    }

    private void renderRankRequests(){
        JSONObject profile=currentStaffProfile();
        String role=profile.optString("role","");
        heading("Rank Requests & Recommendations",
                "Promotion requests, Main Admin recommendations and Owner appointment requests.");
        LinearLayout intro=new LinearLayout(activity);
        intro.setOrientation(VERTICAL);
        intro.setPadding(dp(14),dp(12),dp(14),dp(12));
        intro.setBackground(outlined(0xFFFFFFFF,15,0xFFE2E8E9));
        TextView current=new TextView(activity);
        current.setText("Current position  ·  "+PrimeAccessPolicy.rankCodeForRole(role)+"  ·  "+PrimeAccessPolicy.rankLabelForRole(role)
                +"  ·  "+PrimeAccessPolicy.rankScoreForRole(role)+" / 100");
        current.setTextColor(NAVY);current.setTextSize(12);current.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        intro.addView(current);
        TextView note=new TextView(activity);
        note.setText("Submitting a request never changes your rank or permissions. The protected Owner makes the final decision, chooses the branch and modules, and records the approval.");
        note.setTextColor(MUTED);note.setTextSize(10);
        LinearLayout.LayoutParams noteLp=new LinearLayout.LayoutParams(-1,-2);noteLp.topMargin=dp(7);
        intro.addView(note,noteLp);body.addView(intro);
        if(!androidOnline()||remoteAction==null){
            empty("Connect to PRIME TRADE Official to load rank requests. No offline rank change is allowed.");return;
        }
        remoteAction.request("/api/rank-recommendations","GET",null,(data,error)->activity.runOnUiThread(()->{
            if(!"rank-requests".equals(section))return;
            if(error!=null||data==null){empty(error==null?"Rank requests could not be loaded.":error);return;}
            JSONArray requestRows=data.optJSONArray("requests");
            JSONArray eligibleData=data.optJSONArray("eligible_employees");
            final JSONArray eligiblePeople=eligibleData==null?new JSONArray():eligibleData;
            JSONArray permissionEligibleData=data.optJSONArray("permission_eligible_employees");
            final JSONArray permissionEligiblePeople=permissionEligibleData==null?new JSONArray():permissionEligibleData;
            if("owner_assistant".equals(role)){
                cardTitle("Owner Assistant · appointment request");
                TextView readOnly=new TextView(activity);
                readOnly.setText("You may request a Deputy Admin or Senior Operations Executive appointment and review requests. You cannot approve, reject or change anyone's access.");
                readOnly.setTextColor(MUTED);readOnly.setTextSize(10);body.addView(readOnly);
                if(eligiblePeople.length()>0)addRankRequestActionButton("Request Deputy / Senior appointment",()->showNativeRankRequestDialog("nominate",eligiblePeople));
                else empty("No eligible lower-level employee is currently available for an appointment request.");
            }else if("admin".equals(role)&&hasModuleForRankRequest("reports")){
                cardTitle("Main Branch Admin · branch recommendation");
                TextView recommendationNote=new TextView(activity);
                recommendationNote.setText("Recommend a lower-level employee in your own branch for an eligible rank. The Owner has final approval.");
                recommendationNote.setTextColor(MUTED);recommendationNote.setTextSize(10);body.addView(recommendationNote);
                if(eligiblePeople.length()>0)addRankRequestActionButton("Recommend a branch employee",()->showNativeRankRequestDialog("recommend",eligiblePeople));
                else empty("No eligible employee in this branch is available for a rank recommendation.");
            }else{
                String[] next=nextRankRequestOptions(role);
                if(next.length>0){cardTitle("Request your next promotion");addRankRequestActionButton("Submit promotion request",()->showNativeRankRequestDialog("request",new JSONArray()));}
            }
            if(canRequestEmployeePermissionChanges(role)&&permissionEligiblePeople.length()>0){
                cardTitle("Request employee permissions");
                TextView permissionNote=new TextView(activity);
                permissionNote.setText("Request selected modules for a subordinate employee. Rank and branch remain unchanged; the Owner makes the final decision.");
                permissionNote.setTextColor(MUTED);permissionNote.setTextSize(10);body.addView(permissionNote);
                addRankRequestActionButton("Request limited employee permissions",()->showNativePermissionRequestDialog(permissionEligiblePeople));
            }
            cardTitle("Promotion, recommendation & permission history");
            if(requestRows==null||requestRows.length()==0){empty("No rank requests or recommendations have been submitted for your account scope.");return;}
            for(int i=0;i<requestRows.length()&&i<100;i++){
                JSONObject item=requestRows.optJSONObject(i);if(item==null)continue;
                String target=item.optString("target_name",item.optString("target_email","Employee"));
                String currentRole=PrimeAccessPolicy.rankLabelForRole(item.optString("target_current_role",""));
                boolean permissionOnly="permission_change_request".equals(item.optString("request_type",""));
                String proposedRole=permissionOnly?"PERMISSIONS ONLY":PrimeAccessPolicy.rankCodeForRole(item.optString("proposed_role",""))+" · "+PrimeAccessPolicy.rankLabelForRole(item.optString("proposed_role",""));
                String stateText=item.optString("status","pending").toUpperCase(Locale.ROOT);
                String detail=target+"\n"+currentRole+"  →  "+proposedRole+"\n"
                        +item.optString("request_type","").replace('_',' ')+" · "+item.optString("reason","");
                addRankRequestHistoryCard(detail,stateText,item.optString("review_note",""));
            }
            if("owner".equals(role)){
                TextView ownerNote=new TextView(activity);
                ownerNote.setText("Final approval and rejection are performed in the private Owner Control System.");
                ownerNote.setTextColor(MUTED);ownerNote.setTextSize(10);body.addView(ownerNote);
            }
        }));
    }

    private boolean hasModuleForRankRequest(String module){
        JSONObject profile=currentStaffProfile();
        return PrimeAccessPolicy.hasModule(profile.optString("role",""),
                profile.optBoolean("permissions_owner_confirmed",false),currentPermissionSet(),module,
                profile.optString("department",""));
    }

    private String[] nextRankRequestOptions(String role){
        switch(role){
            case "deputy_admin":return new String[]{"admin"};
            case "senior_operations_executive":return new String[]{"admin","deputy_admin"};
            case "department_supervisor":return new String[]{"admin","deputy_admin","senior_operations_executive"};
            case "staff":return new String[]{"admin","deputy_admin","senior_operations_executive","department_supervisor"};
            case "warehouse":return new String[]{"admin","deputy_admin","senior_operations_executive","department_supervisor","staff"};
            default:return new String[0];
        }
    }

    private void addRankRequestActionButton(String label,Runnable action){
        Button button=new Button(activity);button.setText(label);
        button.setOnClickListener(v->action.run());
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(8);
        body.addView(button,lp);
    }

    private void addRankRequestHistoryCard(String detail,String status,String reviewNote){
        LinearLayout card=new LinearLayout(activity);card.setOrientation(VERTICAL);
        card.setPadding(dp(13),dp(11),dp(13),dp(11));card.setBackground(outlined(Color.WHITE,13,0xFFE1E7EB));
        TextView label=new TextView(activity);label.setText(detail);label.setTextColor(NAVY);label.setTextSize(10);card.addView(label);
        TextView stateText=new TextView(activity);
        stateText.setText("STATUS · "+status+(reviewNote.isEmpty()?"":"\nOWNER NOTE · "+reviewNote));
        stateText.setTextColor("APPROVED".equals(status)?0xFF14734E:"REJECTED".equals(status)?0xFFB3423D:0xFF9A7230);
        stateText.setTextSize(9);stateText.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        LinearLayout.LayoutParams statusLp=new LinearLayout.LayoutParams(-1,-2);statusLp.topMargin=dp(7);card.addView(stateText,statusLp);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(8);body.addView(card,lp);
    }

    private boolean canRequestEmployeePermissionChanges(String role){
        if(!"owner_assistant".equals(role)&&!"admin".equals(role)&&!"deputy_admin".equals(role))return false;
        return hasModuleForRankRequest("reports");
    }

    private boolean targetCanReceiveModule(JSONObject target,String module){
        if(target==null)return false;
        java.util.Set<String> oneModule=new java.util.HashSet<>();
        oneModule.add(module);
        return PrimeAccessPolicy.hasModule(
                target.optString("role",""),
                true,
                oneModule,
                module,
                target.optString("department","")
        );
    }

    private void showNativePermissionRequestDialog(JSONArray eligible){
        if(remoteAction==null||!androidOnline()){
            Toast.makeText(activity,"Connect to PRIME TRADE Official before requesting employee permissions.",Toast.LENGTH_LONG).show();return;
        }
        if(eligible==null||eligible.length()==0){
            Toast.makeText(activity,"No eligible employee is available for a permission request.",Toast.LENGTH_LONG).show();return;
        }
        final List<String> employeeIds=new ArrayList<>();
        final List<String> employeeLabels=new ArrayList<>();
        for(int i=0;i<eligible.length();i++){
            JSONObject person=eligible.optJSONObject(i);if(person==null)continue;
            employeeIds.add(person.optString("user_id",""));
            employeeLabels.add(person.optString("display_name",person.optString("email","Employee"))
                    +" · "+PrimeAccessPolicy.rankLabelForRole(person.optString("role","")));
        }
        if(employeeIds.isEmpty()){
            Toast.makeText(activity,"No eligible employee is available for a permission request.",Toast.LENGTH_LONG).show();return;
        }

        LinearLayout form=new LinearLayout(activity);
        form.setOrientation(VERTICAL);
        form.setPadding(dp(14),dp(9),dp(14),dp(8));
        TextView employeeTitle=new TextView(activity);
        employeeTitle.setText("Employee in your permitted scope");
        employeeTitle.setTextColor(NAVY);employeeTitle.setTextSize(10);
        form.addView(employeeTitle);

        Spinner employeeSpinner=new Spinner(activity);
        employeeSpinner.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,employeeLabels));
        form.addView(employeeSpinner);

        TextView profileSummary=new TextView(activity);
        profileSummary.setTextColor(MUTED);profileSummary.setTextSize(9);
        LinearLayout.LayoutParams summaryLp=new LinearLayout.LayoutParams(-1,-2);
        summaryLp.topMargin=dp(7);form.addView(profileSummary,summaryLp);

        TextView moduleTitle=new TextView(activity);
        moduleTitle.setText("Requested modules · limited by the employee's current rank");
        moduleTitle.setTextColor(NAVY);moduleTitle.setTextSize(10);
        LinearLayout.LayoutParams moduleTitleLp=new LinearLayout.LayoutParams(-1,-2);
        moduleTitleLp.topMargin=dp(12);form.addView(moduleTitle,moduleTitleLp);

        String[] modules={"dashboard","customers","cash_memos","products","warehouse","payments","expenses","reports"};
        String[] moduleLabels={"Dashboard","Customers","Bills / Cash Memos","Menu Editor","Warehouse & Stock","Payments","Expenses","Reports"};
        List<CheckBox> checks=new ArrayList<>();
        for(int i=0;i<modules.length;i++){
            CheckBox box=new CheckBox(activity);
            box.setText(moduleLabels[i]);
            box.setTextColor(NAVY);
            box.setTextSize(10);
            checks.add(box);
            form.addView(box);
        }

        EditText reason=new EditText(activity);
        reason.setHint("Explain why this employee needs the selected modules");
        reason.setMinLines(3);
        reason.setGravity(Gravity.TOP|Gravity.START);
        LinearLayout.LayoutParams reasonLp=new LinearLayout.LayoutParams(-1,-2);
        reasonLp.topMargin=dp(10);form.addView(reason,reasonLp);

        Runnable updateEmployee=()->{
            int index=employeeSpinner.getSelectedItemPosition();
            JSONObject target=index>=0&&index<eligible.length()?eligible.optJSONObject(index):null;
            if(target==null){
                profileSummary.setText("Choose an employee to load their saved rank and permissions.");
                for(CheckBox box:checks){box.setChecked(false);box.setEnabled(false);}
                return;
            }
            String targetRole=target.optString("role","");
            String department=target.optString("department","");
            profileSummary.setText("Current rank · "+PrimeAccessPolicy.rankCodeForRole(targetRole)+" · "
                    +PrimeAccessPolicy.rankLabelForRole(targetRole)
                    +"\nDepartment · "+(department.isEmpty()?"General / not assigned":department)
                    +"\nBranch · "+target.optString("branch_name","Assigned branch")
                    +"\nOnly modules allowed by this existing rank/department can be requested.");
            java.util.Set<String> existing=new java.util.HashSet<>();
            JSONArray current=target.optJSONArray("permissions");
            if(current!=null)for(int i=0;i<current.length();i++){
                String value=current.optString(i,"");if(!value.isEmpty())existing.add(value);
            }
            for(int i=0;i<modules.length;i++){
                boolean permitted=targetCanReceiveModule(target,modules[i]);
                checks.get(i).setEnabled(permitted);
                checks.get(i).setChecked(permitted&&existing.contains(modules[i]));
            }
        };
        employeeSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(android.widget.AdapterView<?> parent,View view,int position,long id){updateEmployee.run();}
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent){}
        });
        updateEmployee.run();

        AlertDialog dialog=new AlertDialog.Builder(activity)
                .setTitle("Request limited employee permissions")
                .setView(form)
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Send to Owner",null)
                .create();
        dialog.setOnShowListener(v->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button->{
            int index=employeeSpinner.getSelectedItemPosition();
            JSONObject target=index>=0&&index<eligible.length()?eligible.optJSONObject(index):null;
            if(target==null){Toast.makeText(activity,"Choose an eligible employee.",Toast.LENGTH_LONG).show();return;}
            JSONArray selected=new JSONArray();
            for(int i=0;i<modules.length;i++)if(checks.get(i).isChecked())selected.put(modules[i]);
            if(selected.length()==0){Toast.makeText(activity,"Select at least one module within the employee's rank ceiling.",Toast.LENGTH_LONG).show();return;}
            String why=reason.getText()==null?"":reason.getText().toString().trim();
            if(why.length()<8){reason.setError("Add at least 8 characters explaining the requested access.");return;}
            try{
                JSONObject payload=new JSONObject();
                payload.put("action","permission_request");
                payload.put("target_user_id",target.optString("user_id",""));
                payload.put("proposed_role",target.optString("role",""));
                payload.put("proposed_department",target.optString("department",""));
                payload.put("permissions",selected);
                JSONObject existingLimits=target.optJSONObject("limits");
                payload.put("limits",existingLimits==null?new JSONObject():existingLimits);
                payload.put("access_duration","permanent");
                payload.put("reason",why);
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
                remoteAction.request("/api/rank-recommendations","POST",payload,(result,error)->activity.runOnUiThread(()->{
                    if(error!=null){
                        Toast.makeText(activity,error,Toast.LENGTH_LONG).show();
                        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                        return;
                    }
                    Toast.makeText(activity,"Permission request sent to Owner. No access changes until approval.",Toast.LENGTH_LONG).show();
                    dialog.dismiss();
                    render("rank-requests");
                }));
            }catch(Exception exception){
                Toast.makeText(activity,"Could not prepare the permission request.",Toast.LENGTH_LONG).show();
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
            }
        }));
        dialog.show();
    }

    private void showNativeRankRequestDialog(String action,JSONArray eligible){
        if(remoteAction==null||!androidOnline()){
            Toast.makeText(activity,"Connect to PRIME TRADE Official before submitting a rank request.",Toast.LENGTH_LONG).show();return;
        }
        String role=currentStaffProfile().optString("role","");
        String[] roles=action.equals("request")?nextRankRequestOptions(role)
                :action.equals("recommend")
                ?new String[]{"deputy_admin","senior_operations_executive"}
                :new String[]{"deputy_admin","senior_operations_executive"};
        if(roles.length==0){Toast.makeText(activity,"No next-rank request is configured for this position.",Toast.LENGTH_LONG).show();return;}
        String[] roleLabels=new String[roles.length];
        for(int i=0;i<roles.length;i++)roleLabels[i]=PrimeAccessPolicy.rankCodeForRole(roles[i])+" · "+PrimeAccessPolicy.rankLabelForRole(roles[i]);
        LinearLayout form=new LinearLayout(activity);form.setOrientation(VERTICAL);form.setPadding(dp(14),dp(9),dp(14),dp(6));
        Spinner employeeSpinner=null;List<String> employeeIds=new ArrayList<>();
        if(!action.equals("request")){
            List<String> names=new ArrayList<>();
            for(int i=0;i<eligible.length();i++){
                JSONObject person=eligible.optJSONObject(i);if(person==null)continue;
                employeeIds.add(person.optString("user_id",""));
                names.add(person.optString("display_name",person.optString("email","Employee"))+" · "+PrimeAccessPolicy.rankLabelForRole(person.optString("role","")));
            }
            employeeSpinner=new Spinner(activity);
            employeeSpinner.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,names));
            TextView employeeTitle=new TextView(activity);employeeTitle.setText("Employee to nominate");employeeTitle.setTextColor(NAVY);employeeTitle.setTextSize(10);
            form.addView(employeeTitle);form.addView(employeeSpinner);
        }
        Spinner roleSpinner=new Spinner(activity);
        roleSpinner.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,roleLabels));
        TextView roleTitle=new TextView(activity);roleTitle.setText("Requested / recommended rank");roleTitle.setTextColor(NAVY);roleTitle.setTextSize(10);
        LinearLayout.LayoutParams roleTitleLp=new LinearLayout.LayoutParams(-1,-2);roleTitleLp.topMargin=dp(9);
        form.addView(roleTitle,roleTitleLp);form.addView(roleSpinner);
        String[] departments={"Sales","Warehouse","Finance","Accounts","Operations","Purchasing","Customer Service"};
        String[] departmentKeys={"sales","warehouse","finance","accounts","operations","purchasing","customer_service"};
        Spinner departmentSpinner=new Spinner(activity);
        departmentSpinner.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,departments));
        TextView departmentTitle=new TextView(activity);departmentTitle.setText("Department (only for Department Supervisor)");departmentTitle.setTextColor(MUTED);departmentTitle.setTextSize(9);
        LinearLayout.LayoutParams departmentLp=new LinearLayout.LayoutParams(-1,-2);departmentLp.topMargin=dp(9);
        form.addView(departmentTitle,departmentLp);form.addView(departmentSpinner);
        EditText reason=new EditText(activity);reason.setHint("Explain why this promotion / appointment should be considered");
        reason.setMinLines(3);reason.setGravity(Gravity.TOP|Gravity.START);
        LinearLayout.LayoutParams reasonLp=new LinearLayout.LayoutParams(-1,-2);reasonLp.topMargin=dp(10);form.addView(reason,reasonLp);
        AlertDialog dialog=new AlertDialog.Builder(activity)
                .setTitle(action.equals("request")?"Request your next rank":action.equals("nominate")?"Request Owner appointment":"Recommend a branch employee")
                .setView(form).setNegativeButton("Cancel",null).setPositiveButton("Submit to Owner",null).create();
        Spinner finalEmployee=employeeSpinner;
        dialog.setOnShowListener(v->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button->{
            String selectedRole=roles[roleSpinner.getSelectedItemPosition()];
            String why=reason.getText()==null?"":reason.getText().toString().trim();
            if(why.length()<8){reason.setError("Add at least 8 characters explaining the request.");return;}
            String targetId="";
            if(finalEmployee!=null){
                int index=finalEmployee.getSelectedItemPosition();
                if(index<0||index>=employeeIds.size()){Toast.makeText(activity,"Choose an eligible employee.",Toast.LENGTH_LONG).show();return;}
                targetId=employeeIds.get(index);
            }
            String department=selectedRole.equals("department_supervisor")?departmentKeys[departmentSpinner.getSelectedItemPosition()]:"";
            if(selectedRole.equals("department_supervisor")&&"warehouse".equals(role))department="warehouse";
            try{
                JSONObject payload=new JSONObject();
                payload.put("action",action);payload.put("proposed_role",selectedRole);payload.put("proposed_department",department);
                if(!targetId.isEmpty())payload.put("target_user_id",targetId);
                payload.put("permissions",new JSONArray());payload.put("limits",new JSONObject());
                payload.put("access_duration","permanent");payload.put("reason",why);
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
                remoteAction.request("/api/rank-recommendations","POST",payload,(result,error)->activity.runOnUiThread(()->{
                    if(error!=null){Toast.makeText(activity,error,Toast.LENGTH_LONG).show();dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);return;}
                    Toast.makeText(activity,"Request sent to Owner. No access changes until final approval.",Toast.LENGTH_LONG).show();
                    dialog.dismiss();render("rank-requests");
                }));
            }catch(Exception exception){
                Toast.makeText(activity,"Could not prepare the rank request.",Toast.LENGTH_LONG).show();
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
            }
        }));
        dialog.show();
    }

    private void showModuleMenu() {
        if(isGamingOnly()){render("game");return;}
        // Grouped navigation keeps the same modules and permission gates, but presents them in a clear order.
        String[][] modules={
                {"Dashboard","dashboard","","home","Your business overview","OVERVIEW"},
                {"Customers","customers","customers","customer","Customer accounts & ledgers","SALES"},
                {"Invoices / Cash Memos","invoices","cash_memos","memo","Create and review sales bills","SALES"},
                {"Payments","payments","payments","payment","Receipts and balances","PAYMENTS"},
                {"Expenses","expenses","expenses","expense","Record business expenses","EXPENSES"},
                {"Reports","reports","reports","report","Sales, cash and stock reports","REPORTS"},
                {"Rank Requests & Recommendations","rank-requests","","shield","Promotion requests and branch nominations","YOUR WORKSPACE"},
                {"Menu Editor","products","products","product","Catalogue, SKUs & barcodes","MENU EDITOR"},
                {"Warehouse","warehouse","warehouse","warehouse","Stock in, out & movements","WAREHOUSE"},
                {"Supplier Management","suppliers","warehouse","supplier","Purchases & supplier accounts","WAREHOUSE"},
                {"My Profile","profile","","profile","Personal details & profile photo","YOUR WORKSPACE"},
                {"App Settings","settings","","settings","Security and app preferences","YOUR WORKSPACE"},
                {"Notifications & Sync","notifications","","bell","Recent alerts and activity","YOUR WORKSPACE"},
                {"Sync Center","sync_center","","sync","Encrypted offline queue and data health","YOUR WORKSPACE"},
                {"Prime Snake","game","","game","A quick offline mobile game","YOUR WORKSPACE"}
        };
        List<String[]> visible=new ArrayList<>();
        for(String[] module:modules){if(canOpenSection(module[1]))visible.add(module);}

        LinearLayout shell=new LinearLayout(activity);
        shell.setOrientation(VERTICAL);
        shell.setBackground(outlined(Color.WHITE,20,0xFFE2E8E9));
        shell.setPadding(dp(12),dp(12),dp(12),dp(10));

        LinearLayout hero=new LinearLayout(activity);
        hero.setOrientation(VERTICAL);
        hero.setPadding(dp(15),dp(14),dp(15),dp(13));
        hero.setBackground(gradient(0xFF173744,0xFF28515A,17,0x55CBA568));
        TextView kicker=new TextView(activity);
        kicker.setText("PRIME TRADE  ·  YOUR WORKSPACE");
        kicker.setTextColor(0xFFFFE4AC);
        kicker.setTextSize(8);
        kicker.setLetterSpacing(.14f);
        kicker.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        TextView title=new TextView(activity);
        title.setText("Choose a module");
        title.setTextColor(Color.WHITE);
        title.setTextSize(19);
        title.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
        LinearLayout.LayoutParams titleLp=new LinearLayout.LayoutParams(-1,-2);
        titleLp.topMargin=dp(5);
        TextView subtitle=new TextView(activity);
        subtitle.setText(visible.size()+" sections available for your account · grouped for easier navigation");
        subtitle.setTextColor(0xFFD9E7E5);
        subtitle.setTextSize(9);
        LinearLayout.LayoutParams subLp=new LinearLayout.LayoutParams(-1,-2);
        subLp.topMargin=dp(3);
        hero.addView(kicker);
        hero.addView(title,titleLp);
        hero.addView(subtitle,subLp);
        shell.addView(hero);

        AlertDialog dialog=new AlertDialog.Builder(activity).create();
        LinearLayout grid=new LinearLayout(activity);
        grid.setOrientation(VERTICAL);
        LinearLayout.LayoutParams gridLp=new LinearLayout.LayoutParams(-1,-2);
        gridLp.topMargin=dp(6);

        int groupStart=0;
        while(groupStart<visible.size()){
            String groupName=visible.get(groupStart)[5];
            int groupEnd=groupStart;
            while(groupEnd<visible.size()&&groupName.equals(visible.get(groupEnd)[5]))groupEnd++;

            TextView groupHeading=new TextView(activity);
            groupHeading.setText(groupName);
            groupHeading.setTextColor(0xFF8B7048);
            groupHeading.setTextSize(8);
            groupHeading.setLetterSpacing(.14f);
            groupHeading.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
            LinearLayout.LayoutParams headingLp=new LinearLayout.LayoutParams(-1,-2);
            headingLp.topMargin=dp(groupStart==0?8:15);
            headingLp.bottomMargin=dp(7);
            headingLp.leftMargin=dp(2);
            grid.addView(groupHeading,headingLp);

            for(int i=groupStart;i<groupEnd;i+=2){
                LinearLayout row=new LinearLayout(activity);
                row.setOrientation(HORIZONTAL);
                String[] first=visible.get(i);
                row.addView(moduleTile(first,dialog),new LinearLayout.LayoutParams(0,dp(108),1));
                if(i+1<groupEnd){
                    View gap=new View(activity);
                    row.addView(gap,new LinearLayout.LayoutParams(dp(9),1));
                    row.addView(moduleTile(visible.get(i+1),dialog),new LinearLayout.LayoutParams(0,dp(108),1));
                }else{
                    View spacer=new View(activity);
                    row.addView(spacer,new LinearLayout.LayoutParams(0,dp(108),1));
                }
                LinearLayout.LayoutParams rowLp=new LinearLayout.LayoutParams(-1,-2);
                rowLp.bottomMargin=dp(7);
                grid.addView(row,rowLp);
            }
            groupStart=groupEnd;
        }

        ScrollView scroll=new ScrollView(activity);
        scroll.setFillViewport(false);
        scroll.setClipToPadding(false);
        scroll.addView(grid);
        shell.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));

        dialog.setView(shell);
        dialog.setOnShowListener(v->{
            Window window=dialog.getWindow();
            if(window!=null){
                window.setBackgroundDrawable(round(Color.TRANSPARENT,20));
                int width=Math.min(activity.getResources().getDisplayMetrics().widthPixels-dp(28),dp(520));
                window.setLayout(width,-1);
            }
        });
        dialog.show();
        Window window=dialog.getWindow();
        if(window!=null){
            int width=Math.min(activity.getResources().getDisplayMetrics().widthPixels-dp(28),dp(520));
            window.setBackgroundDrawable(round(Color.TRANSPARENT,20));
            window.setLayout(width,Math.min(activity.getResources().getDisplayMetrics().heightPixels-dp(80),dp(720)));
        }
    }

    private View moduleTile(String[] module,AlertDialog dialog) {
        LinearLayout tile=new LinearLayout(activity);
        tile.setOrientation(VERTICAL);
        tile.setGravity(Gravity.CENTER_VERTICAL);
        tile.setPadding(dp(11),dp(9),dp(9),dp(8));
        tile.setBackground(outlined(0xFFFBFCFE,14,0xFFE0E7EF));
        tile.setElevation(dp(1));
        LinearLayout top=new LinearLayout(activity);
        top.setGravity(Gravity.CENTER_VERTICAL);
        SmartIconView icon=new SmartIconView(activity,module[3],0xFF174C82,0xFFEAF1FA);
        top.addView(icon,new LinearLayout.LayoutParams(dp(39),dp(39)));
        TextView tag=new TextView(activity);
        tag.setText("OPEN  ›");
        tag.setTextColor(0xFF9B793E);
        tag.setTextSize(7);
        tag.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        tag.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams tagLp=new LinearLayout.LayoutParams(0,-1,1);
        top.addView(tag,tagLp);
        tile.addView(top);
        TextView label=new TextView(activity);
        label.setText(module[0]);
        label.setTextColor(NAVY);
        label.setTextSize(11);
        label.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        label.setMaxLines(1);
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams labelLp=new LinearLayout.LayoutParams(-1,-2);
        labelLp.topMargin=dp(7);
        tile.addView(label,labelLp);
        TextView description=new TextView(activity);
        description.setText(module[4]);
        description.setTextColor(MUTED);
        description.setTextSize(8);
        description.setMaxLines(1);
        description.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams descriptionLp=new LinearLayout.LayoutParams(-1,-2);
        descriptionLp.topMargin=dp(2);
        tile.addView(description,descriptionLp);
        tile.setContentDescription(module[0]+". "+module[4]+". Open module.");
        tile.setOnClickListener(v->{
            if(!module[2].isEmpty()&&!allowed(module[2])){
                Toast.makeText(activity,"Your PRIME TRADE Owner has not enabled this module.",Toast.LENGTH_LONG).show();
                return;
            }
            dialog.dismiss();
            render(module[1]);
        });
        return tile;
    }

    private JSONArray latestRows(JSONArray source,int limit) {
        JSONArray result=new JSONArray();
        int end=Math.min(source.length(),Math.max(0,limit));
        for(int i=0;i<end;i++){
            JSONObject row=source.optJSONObject(i);
            if(row!=null)result.put(row);
        }
        return result;
    }

    private JSONArray latestRowsByDate(JSONArray source,String type,int limit) {
        int maximum=Math.max(0,limit);
        ArrayList<JSONObject> newest=new ArrayList<>(maximum);
        for(int i=0;i<source.length();i++){
            JSONObject row=source.optJSONObject(i);
            if(row==null)continue;
            String candidateDate=rowDate(row,type);
            int position=0;
            while(position<newest.size()
                    &&rowDate(newest.get(position),type).compareTo(candidateDate)>=0)position++;
            if(position>=maximum)continue;
            newest.add(position,row);
            if(newest.size()>maximum)newest.remove(newest.size()-1);
        }
        JSONArray result=new JSONArray();
        for(JSONObject row:newest)result.put(row);
        return result;
    }

    private String rowDate(JSONObject row,String type) {
        String field;
        switch(type){
            case "invoices": field="invoice_date"; break;
            case "payments": field="payment_date"; break;
            case "expenses": field="expense_date"; break;
            case "stock": field="movement_date"; break;
            default: field="created_at"; break;
        }
        String value=row.optString(field,"");
        if(value.isEmpty())value=row.optString("created_at","");
        if(value.isEmpty())value=row.optString("id","");
        return value;
    }

    private JSONArray sortedNewestFirst(JSONArray source,String type) {
        List<JSONObject> rows=new ArrayList<>();
        for(int i=0;i<source.length();i++){
            JSONObject row=source.optJSONObject(i);
            if(row!=null)rows.add(row);
        }
        Collections.sort(rows,(a,b)->rowDate(b,type).compareTo(rowDate(a,type)));
        JSONArray result=new JSONArray();
        for(JSONObject row:rows)result.put(row);
        return result;
    }

    private void aClick(LinearLayout root,int row,int col,Runnable click) {
        if(row>=root.getChildCount())return;
        LinearLayout r=(LinearLayout)root.getChildAt(row);
        r.getChildAt(col).setOnClickListener(v->click.run());
    }

    /** Permission-scoped, live-only Customer Retention Radar. No messages or records are changed. */
    private void addCustomerRetentionRadar() {
        if (!allowed("customers") || !allowed("cash_memos") || remoteAction == null) return;
        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(VERTICAL);
        panel.setPadding(dp(13), dp(13), dp(13), dp(12));
        panel.setBackground(gradient(0xFF102F45, 0xFF145C59, 16, 0x88D6B477));
        panel.setElevation(dp(4));

        TextView kicker = new TextView(activity);
        kicker.setText("PRIME TRADE  ·  RELATIONSHIP INTELLIGENCE");
        kicker.setTextColor(0xFFFFD99A);
        kicker.setTextSize(8);
        kicker.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        kicker.setLetterSpacing(.10f);
        panel.addView(kicker);

        TextView title = new TextView(activity);
        title.setText("CUSTOMER RETENTION RADAR");
        title.setTextColor(Color.WHITE);
        title.setTextSize(16);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(-1, -2);
        titleLp.topMargin = dp(4);
        panel.addView(title, titleLp);

        TextView subtitle = new TextView(activity);
        subtitle.setText("Repeat buyers, customer recency and a value-ranked follow-up queue. Live, read-only and Owner-permission checked.");
        subtitle.setTextColor(0xFFD6E8E4);
        subtitle.setTextSize(9);
        subtitle.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams subtitleLp = new LinearLayout.LayoutParams(-1, -2);
        subtitleLp.topMargin = dp(4);
        panel.addView(subtitle, subtitleLp);

        TextView status = new TextView(activity);
        status.setTextColor(0xFFFFE5B5);
        status.setTextSize(8);
        status.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        status.setPadding(dp(8), dp(7), dp(8), dp(7));
        status.setBackground(PrimeGameUi.solid(activity, 0x22202F2D, 0x557FE0C7, 9));
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(-1, -2);
        statusLp.topMargin = dp(9);
        panel.addView(status, statusLp);

        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(VERTICAL);
        LinearLayout.LayoutParams contentLp = new LinearLayout.LayoutParams(-1, -2);
        contentLp.topMargin = dp(8);
        panel.addView(content, contentLp);

        Button refresh = smallButton("↻  REFRESH RETENTION RADAR");
        LinearLayout.LayoutParams refreshLp = new LinearLayout.LayoutParams(-1, dp(40));
        refreshLp.topMargin = dp(8);
        panel.addView(refresh, refreshLp);
        refresh.setOnClickListener(v -> loadCustomerRetentionRadar(panel, status, content, refresh));

        LinearLayout.LayoutParams panelLp = new LinearLayout.LayoutParams(-1, -2);
        panelLp.bottomMargin = dp(12);
        body.addView(panel, Math.min(1, body.getChildCount()), panelLp);
        loadCustomerRetentionRadar(panel, status, content, refresh);
    }

    private void loadCustomerRetentionRadar(LinearLayout panel, TextView status,
                                             LinearLayout content, Button refresh) {
        if (!"customers".equals(section) || panel.getParent() == null) return;
        if (!androidOnline()) {
            status.setText("OFFLINE · Connect to load current customer segments. No sensitive customer snapshot is shown from cache.");
            return;
        }
        if (remoteAction == null) {
            status.setText("LIVE CUSTOMER INTELLIGENCE IS NOT AVAILABLE ON THIS CONNECTION.");
            return;
        }
        refresh.setEnabled(false);
        refresh.setText("ANALYZING APPROVED CUSTOMER DATA…");
        status.setText("SECURE REQUEST · Server is checking Customers and Sales/Bills permissions.");
        remoteAction.request("/api/customer-retention-intelligence", "GET", null,
                (data, error) -> activity.runOnUiThread(() -> {
                    if (!"customers".equals(section) || panel.getParent() == null) return;
                    refresh.setEnabled(true);
                    refresh.setText("↻  REFRESH RETENTION RADAR");
                    content.removeAllViews();
                    if (error != null && !error.trim().isEmpty()
                            || data == null || !data.optBoolean("ok", false)) {
                        String message = error == null || error.trim().isEmpty()
                                ? data == null ? "Official returned no response."
                                : data.optString("error", "Retention signals are unavailable.")
                                : error;
                        status.setText("ACCESS / LIVE DATA · " + message);
                        addRadarLine(content, "No customer analytics loaded",
                                "The server has not returned permission-approved retention data.", "PROTECTED");
                        return;
                    }
                    JSONObject summary = data.optJSONObject("summary");
                    if (summary == null) summary = new JSONObject();
                    status.setText("LIVE · " + data.optString("scope", "approved branch")
                            + " · " + data.optString("generated_at", ""));

                    String repeatRate = summary.isNull("repeat_rate_90d_percent")
                            ? "—" : number(summary.optDouble("repeat_rate_90d_percent")) + "%";
                    int followCount = summary.optInt("at_risk_61_90d", 0)
                            + summary.optInt("lapsed_over_90d", 0);
                    addRadarMetricGrid(content, new String[][]{
                            {"CUSTOMERS", String.valueOf(summary.optInt("customers", 0))},
                            {"REPEAT BUYERS · 90D", String.valueOf(summary.optInt("repeat_buyers_90d", 0))},
                            {"REPEAT RATE · 90D", repeatRate},
                            {"FOLLOW-UP · 61D+", String.valueOf(followCount)},
                            {"SALES · 90D", money(summary.optDouble("sales_90d", 0))},
                            {"SALES · 365D", money(summary.optDouble("sales_365d", 0))}
                    });

                    cardTitleForRadar(content, "CUSTOMER RECENCY SEGMENTS");
                    addRadarMetricGrid(content, new String[][]{
                            {"ACTIVE · 0–30D", String.valueOf(summary.optInt("active_30d", 0))},
                            {"COOLING · 31–60D", String.valueOf(summary.optInt("cooling_31_60d", 0))},
                            {"AT RISK · 61–90D", String.valueOf(summary.optInt("at_risk_61_90d", 0))},
                            {"LAPSED · 90D+", String.valueOf(summary.optInt("lapsed_over_90d", 0))},
                            {"NEVER PURCHASED", String.valueOf(summary.optInt("never_purchased", 0))}
                    });

                    cardTitleForRadar(content, "VALUE-RANKED FOLLOW-UP QUEUE");
                    JSONArray follow = data.optJSONArray("follow_up");
                    int shown = 0;
                    if (follow != null) for (int i = 0; i < follow.length() && shown < 8; i++) {
                        JSONObject row = follow.optJSONObject(i);
                        if (row == null) continue;
                        int age = row.optInt("days_since_last_purchase", -1);
                        String ageLabel = age < 0 ? "No purchase date"
                                : age + " days since last purchase";
                        String detail = ageLabel + "  ·  365-day sales "
                                + money(row.optDouble("sales_365d", 0))
                                + "  ·  " + row.optInt("invoices_365d", 0) + " invoice(s)";
                        addRadarLine(content, row.optString("name", "Customer"), detail,
                                row.optString("segment", "review").replace('_', ' ').toUpperCase(Locale.ROOT));
                        shown++;
                    }
                    if (shown == 0) addRadarLine(content, "No overdue follow-up segment",
                            "No customers currently meet the 61-day or older follow-up rule.", "CLEAR");

                    cardTitleForRadar(content, "REPEAT-BUYER LEADERS");
                    JSONArray leaders = data.optJSONArray("repeat_leaders");
                    int leaderCount = 0;
                    if (leaders != null) for (int i = 0; i < leaders.length() && leaderCount < 5; i++) {
                        JSONObject row = leaders.optJSONObject(i);
                        if (row == null) continue;
                        addRadarLine(content, row.optString("name", "Customer"),
                                row.optInt("invoices_365d", 0) + " invoices · "
                                        + money(row.optDouble("sales_365d", 0)) + " recorded sales",
                                "REPEAT BUYER");
                        leaderCount++;
                    }
                    if (leaderCount == 0) addRadarLine(content, "Repeat purchase history is still growing",
                            "Repeat-buyer leaders appear after a customer has more than one recorded invoice.", "BUILDING");

                    TextView foot = new TextView(activity);
                    foot.setText("READ ONLY · Last non-cancelled invoice date. No WhatsApp/email messages, discounts, bills, balances or customer records are changed. Segments are descriptive rules, not AI churn predictions.");
                    foot.setTextColor(0xFFD4E3DF);
                    foot.setTextSize(8);
                    foot.setLineSpacing(dp(2), 1f);
                    LinearLayout.LayoutParams footLp = new LinearLayout.LayoutParams(-1, -2);
                    footLp.topMargin = dp(8);
                    content.addView(foot, footLp);
                }));
    }

    /** Warehouse-only live Stock Aging Radar; no cached product data is exposed when access is revoked. */
    private void addStockAgingRadar() {
        if (!allowed("warehouse") || remoteAction == null) return;
        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(VERTICAL);
        panel.setPadding(dp(13), dp(13), dp(13), dp(12));
        panel.setBackground(gradient(0xFF122D45, 0xFF174F55, 16, 0x88D6B477));
        panel.setElevation(dp(4));

        TextView kicker = new TextView(activity);
        kicker.setText("PRIME TRADE  ·  INVENTORY CAPITAL INTELLIGENCE");
        kicker.setTextColor(0xFFFFD99A);
        kicker.setTextSize(8);
        kicker.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        kicker.setLetterSpacing(.10f);
        panel.addView(kicker);

        TextView title = new TextView(activity);
        title.setText("STOCK AGING & DEAD-STOCK RADAR");
        title.setTextColor(Color.WHITE);
        title.setTextSize(15);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(-1, -2);
        titleLp.topMargin = dp(4);
        panel.addView(title, titleLp);

        TextView subtitle = new TextView(activity);
        subtitle.setText("Inventory value at recorded purchase cost, last-sale ageing and slow-moving items. Live, read-only and Warehouse-permission checked.");
        subtitle.setTextColor(0xFFD6E8E4);
        subtitle.setTextSize(9);
        subtitle.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams subtitleLp = new LinearLayout.LayoutParams(-1, -2);
        subtitleLp.topMargin = dp(4);
        panel.addView(subtitle, subtitleLp);

        TextView status = new TextView(activity);
        status.setTextColor(0xFFFFE5B5);
        status.setTextSize(8);
        status.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        status.setPadding(dp(8), dp(7), dp(8), dp(7));
        status.setBackground(PrimeGameUi.solid(activity, 0x22202F2D, 0x557FE0C7, 9));
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(-1, -2);
        statusLp.topMargin = dp(9);
        panel.addView(status, statusLp);

        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(VERTICAL);
        LinearLayout.LayoutParams contentLp = new LinearLayout.LayoutParams(-1, -2);
        contentLp.topMargin = dp(8);
        panel.addView(content, contentLp);

        Button refresh = smallButton("↻  REFRESH STOCK AGING");
        LinearLayout.LayoutParams refreshLp = new LinearLayout.LayoutParams(-1, dp(40));
        refreshLp.topMargin = dp(8);
        panel.addView(refresh, refreshLp);
        refresh.setOnClickListener(v -> loadStockAgingRadar(panel, status, content, refresh));

        LinearLayout.LayoutParams panelLp = new LinearLayout.LayoutParams(-1, -2);
        panelLp.bottomMargin = dp(12);
        body.addView(panel, Math.min(1, body.getChildCount()), panelLp);
        loadStockAgingRadar(panel, status, content, refresh);
    }

    private void loadStockAgingRadar(LinearLayout panel, TextView status,
                                     LinearLayout content, Button refresh) {
        if (!"products".equals(section) || panel.getParent() == null) return;
        if (!androidOnline()) {
            status.setText("OFFLINE · Connect to load live stock ageing. No stale stock or financial snapshot is shown.");
            return;
        }
        if (remoteAction == null) {
            status.setText("LIVE STOCK INTELLIGENCE IS NOT AVAILABLE ON THIS CONNECTION.");
            return;
        }
        refresh.setEnabled(false);
        refresh.setText("ANALYZING POSITIVE STOCK…");
        status.setText("SECURE REQUEST · Server is checking Warehouse permission.");
        remoteAction.request("/api/stock-aging-intelligence", "GET", null,
                (data, error) -> activity.runOnUiThread(() -> {
                    if (!"products".equals(section) || panel.getParent() == null) return;
                    refresh.setEnabled(true);
                    refresh.setText("↻  REFRESH STOCK AGING");
                    content.removeAllViews();
                    if (error != null && !error.trim().isEmpty()
                            || data == null || !data.optBoolean("ok", false)) {
                        String message = error == null || error.trim().isEmpty()
                                ? data == null ? "Official returned no response."
                                : data.optString("error", "Stock-age signals are unavailable.")
                                : error;
                        status.setText("ACCESS / LIVE DATA · " + message);
                        addRadarLine(content, "No stock analytics loaded",
                                "The server has not returned permission-approved stock data.", "PROTECTED");
                        return;
                    }
                    JSONObject summary = data.optJSONObject("summary");
                    if (summary == null) summary = new JSONObject();
                    status.setText("LIVE · " + data.optString("scope", "approved branch")
                            + " · " + data.optString("generated_at", ""));

                    addRadarMetricGrid(content, new String[][]{
                            {"POSITIVE-STOCK ITEMS", String.valueOf(summary.optInt("active_stock_items", 0))},
                            {"STOCK AT PURCHASE COST", money(summary.optDouble("inventory_value", 0))},
                            {"NEVER SOLD", summary.optInt("never_sold_items", 0)
                                    + " · " + money(summary.optDouble("never_sold_value", 0))},
                            {"DEAD STOCK · 90D+", summary.optInt("dead_stock_90plus_items", 0)
                                    + " · " + money(summary.optDouble("dead_stock_90plus_value", 0))}
                    });

                    cardTitleForRadar(content, "STOCK INACTIVITY BANDS");
                    addRadarMetricGrid(content, new String[][]{
                            {"SLOW · 31–60D", summary.optInt("slow_31_60_items", 0)
                                    + " · " + money(summary.optDouble("slow_31_60_value", 0))},
                            {"AT RISK · 61–90D", summary.optInt("at_risk_61_90_items", 0)
                                    + " · " + money(summary.optDouble("at_risk_61_90_value", 0))},
                            {"DEAD STOCK · 90D+", summary.optInt("dead_stock_90plus_items", 0)
                                    + " · " + money(summary.optDouble("dead_stock_90plus_value", 0))}
                    });

                    JSONArray rows = data.optJSONArray("items");
                    int shown = 0;
                    if (rows != null) for (int i = 0; i < rows.length() && shown < 15; i++) {
                        JSONObject item = rows.optJSONObject(i);
                        if (item == null) continue;
                        String lastSale = item.isNull("last_sale_date")
                                ? "Never sold" : item.optString("last_sale_date", "Date unavailable");
                        String age = item.isNull("days_since_last_sale")
                                ? "Age unknown" : item.optInt("days_since_last_sale", 0) + " days since sale";
                        String detail = "On hand " + number(item.optDouble("stock_quantity"))
                                + " " + item.optString("unit", "")
                                + "  ·  " + age + "  ·  " + money(item.optDouble("inventory_value")) + " at cost";
                        addRadarLine(content, item.optString("name", "Product"),
                                "Last sale: " + lastSale + "  ·  " + detail,
                                item.optString("segment", "review").replace('_', ' ').toUpperCase(Locale.ROOT));
                        shown++;
                    }
                    if (shown == 0) addRadarLine(content, "No positive-stock products",
                            "Add a product catalogue and record real supplier bills / stock-in movements to activate stock-age reporting.",
                            "NO STOCK DATA");

                    int missingHistory = summary.optInt("missing_stock_history_items", 0);
                    TextView foot = new TextView(activity);
                    foot.setText((missingHistory > 0
                            ? missingHistory + " item(s) have no stock-movement history; their stock age cannot be inferred. "
                            : "Stock movement history is available for the listed items. ")
                            + "READ ONLY · Values use recorded purchase cost, not selling price or net profit. No reorder, repricing, write-off or stock change is performed.");
                    foot.setTextColor(0xFFD4E3DF);
                    foot.setTextSize(8);
                    foot.setLineSpacing(dp(2), 1f);
                    LinearLayout.LayoutParams footLp = new LinearLayout.LayoutParams(-1, -2);
                    footLp.topMargin = dp(8);
                    content.addView(foot, footLp);
                }));
    }

    private void addRadarMetricGrid(LinearLayout parent, String[][] entries) {
        for (int i = 0; i < entries.length; i += 2) {
            LinearLayout row = new LinearLayout(activity);
            row.setGravity(Gravity.CENTER_VERTICAL);
            for (int j = i; j < Math.min(i + 2, entries.length); j++) {
                LinearLayout card = new LinearLayout(activity);
                card.setOrientation(VERTICAL);
                card.setPadding(dp(10), dp(9), dp(9), dp(10));
                card.setBackground(outlined(Color.WHITE, 11, 0xFFD4E5DF));
                card.setElevation(dp(2));
                TextView label = new TextView(activity);
                label.setText(entries[j][0]);
                label.setTextColor(0xFF6C817B);
                label.setTextSize(7.5f);
                label.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
                label.setMaxLines(2);
                card.addView(label);
                TextView value = new TextView(activity);
                value.setText(entries[j][1]);
                value.setTextColor(NAVY);
                value.setTextSize(16);
                value.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
                value.setMaxLines(2);
                LinearLayout.LayoutParams valueLp = new LinearLayout.LayoutParams(-1, -2);
                valueLp.topMargin = dp(4);
                card.addView(value, valueLp);
                LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(0, -2, 1f);
                cardLp.setMargins(dp(2), dp(3), dp(2), dp(3));
                row.addView(card, cardLp);
            }
            if (entries.length % 2 == 1 && i + 1 >= entries.length) {
                View spacer = new View(activity);
                row.addView(spacer, new LinearLayout.LayoutParams(0, dp(4), 1f));
            }
            parent.addView(row, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    private void cardTitleForRadar(LinearLayout parent, String label) {
        TextView title = new TextView(activity);
        title.setText(label);
        title.setTextColor(0xFFFFD99A);
        title.setTextSize(8);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setLetterSpacing(.08f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        lp.bottomMargin = dp(4);
        parent.addView(title, lp);
    }

    private void addRadarLine(LinearLayout parent, String title, String detail, String tag) {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(VERTICAL);
        card.setPadding(dp(9), dp(8), dp(9), dp(8));
        card.setBackground(outlined(0xFFF9FCFA, 9, 0xFFD6E4DE));
        TextView name = new TextView(activity);
        name.setText(title == null ? "Record" : title);
        name.setTextColor(NAVY);
        name.setTextSize(10);
        name.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        card.addView(name);
        TextView detailText = new TextView(activity);
        detailText.setText((detail == null ? "" : detail) + "  ·  " + (tag == null ? "REVIEW" : tag));
        detailText.setTextColor(MUTED);
        detailText.setTextSize(8);
        detailText.setLineSpacing(dp(1), 1f);
        LinearLayout.LayoutParams detailLp = new LinearLayout.LayoutParams(-1, -2);
        detailLp.topMargin = dp(3);
        card.addView(detailText, detailLp);
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(-1, -2);
        cardLp.bottomMargin = dp(5);
        parent.addView(card, cardLp);
    }

    private void renderCustomers() {
        heading("Customer book","Search customer contacts, open a customer profile and view the full account ledger when your role permits it.");
        addCustomerRetentionRadar();
        if(allowed("customers")&&!isBusinessRecordReadOnly()){
            Button add=primaryButton("＋  Add customer");
            add.setOnClickListener(v->addCustomer());
            body.addView(add);
        }
        if(!canViewBusinessRecords("customers")){
            cardTitle("Customer history · Restricted");
            empty("Customer record history is limited to the Owner, Main Branch Admin and Deputy Admin. You may still create a customer when your Owner has enabled that action.");
            return;
        }
        cardTitle("Customer accounts");
        JSONArray rows=sortedNewestFirst(store.rows("customers"),"customers");
        addRecordDownloadButton("customers",rows);
        LinearLayout results=searchableResults("Search customer name, phone, email or address");
        int visibleCount=0;
        for(int i=0;i<rows.length();i++){
            JSONObject customer=rows.optJSONObject(i);if(customer==null)continue;
            visibleCount++;
            LinearLayout card=new LinearLayout(activity);card.setOrientation(VERTICAL);
            card.setTag(searchIndex(customer.optString("name",""),customer.optString("phone",""),customer.optString("email",""),customer.optString("address","")));
            card.setPadding(dp(12),dp(11),dp(12),dp(10));
            card.setBackground(outlined(Color.WHITE,15,0xFFDDE5EB));card.setElevation(dp(2));
            TextView name=new TextView(activity);name.setText(customer.optString("name","Customer"));name.setTextColor(NAVY);name.setTextSize(13);name.setTypeface(Typeface.DEFAULT,Typeface.BOLD);card.addView(name);
            String contact=customer.optString("phone","No phone");
            if(!customer.optString("email","").isEmpty())contact+=" · "+customer.optString("email");
            if(allowed("payments"))contact+="\nOpening balance: "+money(customer.optDouble("opening_balance"));
            TextView detail=new TextView(activity);detail.setText(contact);detail.setTextColor(MUTED);detail.setTextSize(10);
            LinearLayout.LayoutParams detailLp=new LinearLayout.LayoutParams(-1,-2);detailLp.topMargin=dp(4);card.addView(detail,detailLp);
            if(allowed("payments")){
                long customerId=customer.optLong("id");
                if(customerId>0){
                    Button ledger=smallButton("View complete customer ledger");
                    ledger.setOnClickListener(v->{if(!androidOnline())Toast.makeText(activity,"Connect to the internet to load the full customer ledger.",Toast.LENGTH_LONG).show();else ledgerAction.open(customerId);});
                    LinearLayout.LayoutParams buttonLp=new LinearLayout.LayoutParams(-1,dp(40));buttonLp.topMargin=dp(8);card.addView(ledger,buttonLp);
                }else{
                    TextView pendingLedger=new TextView(activity);pendingLedger.setText("Full ledger is available after this offline customer syncs.");pendingLedger.setTextColor(MUTED);pendingLedger.setTextSize(9);
                    LinearLayout.LayoutParams pendingLp=new LinearLayout.LayoutParams(-1,-2);pendingLp.topMargin=dp(7);card.addView(pendingLedger,pendingLp);
                }
            }else{
                TextView restricted=new TextView(activity);restricted.setText("Financial balance hidden · Payments permission required.");restricted.setTextColor(MUTED);restricted.setTextSize(9);
                LinearLayout.LayoutParams restrictedLp=new LinearLayout.LayoutParams(-1,-2);restrictedLp.topMargin=dp(7);card.addView(restricted,restrictedLp);
            }
            card.setContentDescription("Open customer profile for "+customer.optString("name","Customer"));
            card.setOnClickListener(v->showCustomerDetail(customer));
            LinearLayout.LayoutParams cardLp=new LinearLayout.LayoutParams(-1,-2);cardLp.bottomMargin=dp(8);results.addView(card,cardLp);
        }
        if(visibleCount==0)addListRowTo(results,"No customer records yet","Connect once to load the customer book or add a customer while offline.","","no-customer-records");
    }
    private void showCustomerDetail(JSONObject customer) {
        if(customer==null)return;
        if(!canViewBusinessRecords("customers")){
            Toast.makeText(activity,"Customer history is not available for this rank.",Toast.LENGTH_LONG).show();
            return;
        }
        LinearLayout content=new LinearLayout(activity);content.setOrientation(VERTICAL);
        content.setPadding(dp(14),dp(8),dp(14),dp(12));
        String[] labels={"Phone","Email","Address"};
        String[] keys={"phone","email","address"};
        for(int i=0;i<labels.length;i++){
            String value=customer.optString(keys[i],"");
            if(value.isEmpty())value="Not provided";
            addInvoiceSummaryRow(content,labels[i],value);
        }
        if(allowed("payments"))addInvoiceSummaryRow(content,"Opening balance",money(customer.optDouble("opening_balance")));
        if(customer.optBoolean("local_pending")||customer.optLong("id")<0){
            addInvoiceSummaryRow(content,"Record status","Saved on this phone · waiting for Official confirmation");
        }else addInvoiceSummaryRow(content,"Record status","Cached workspace customer record");
        String phone=customer.optString("phone","").trim();
        if(!phone.isEmpty()){
            Button call=actionButton("Call customer");
            call.setOnClickListener(v->{try{activity.startActivity(new Intent(Intent.ACTION_DIAL,Uri.fromParts("tel",phone,null)));}catch(Exception error){Toast.makeText(activity,"Phone dialler is not available on this device.",Toast.LENGTH_LONG).show();}});
            content.addView(call,new LinearLayout.LayoutParams(-1,dp(42)));
        }
        String email=customer.optString("email","").trim();
        if(!email.isEmpty()){
            Button mail=actionButton("Email customer");
            mail.setOnClickListener(v->{try{activity.startActivity(new Intent(Intent.ACTION_SENDTO,Uri.fromParts("mailto",email,null)));}catch(Exception error){Toast.makeText(activity,"No email app is available on this device.",Toast.LENGTH_LONG).show();}});
            LinearLayout.LayoutParams mailLp=new LinearLayout.LayoutParams(-1,dp(42));mailLp.topMargin=dp(6);content.addView(mail,mailLp);
        }
        long id=customer.optLong("id");
        if(allowed("payments")&&id>0){
            Button ledger=primaryButton("View complete customer ledger");
            ledger.setOnClickListener(v->{if(!androidOnline())Toast.makeText(activity,"Connect to the internet to load the customer ledger.",Toast.LENGTH_LONG).show();else ledgerAction.open(id);});
            LinearLayout.LayoutParams ledgerLp=new LinearLayout.LayoutParams(-1,dp(44));ledgerLp.topMargin=dp(8);content.addView(ledger,ledgerLp);
        }
        ScrollView scroll=new ScrollView(activity);scroll.addView(content);
        new AlertDialog.Builder(activity).setTitle(customer.optString("name","Customer details")).setView(scroll).setPositiveButton("Close",null).show();
    }
    private void renderInvoices() {
        heading("Sales & cash memos","Cash memo history is limited by rank. Read-only users may review permitted history but cannot change business records.");
        if(allowed("cash_memos")&&!isBusinessRecordReadOnly()){
            Button add=primaryButton("＋  Create new cash memo");add.setOnClickListener(v->addInvoice());
            body.addView(add);
        }
        if(!canViewBusinessRecords("invoices")){
            cardTitle("Cash memo history · Restricted");
            empty("Your rank may create cash memos when the Owner enables that permission, but shared invoice history is not available to this account.");
            return;
        }
        LinearLayout filterBox=formBox();
        Spinner state=new Spinner(activity);
        String[] states={"All statuses","Unpaid","Partially paid","Paid","Pending sync"};
        state.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,states));
        for(int i=0;i<states.length;i++)if(states[i].equals(invoiceFilterState))state.setSelection(i);
        filterBox.addView(state,new LinearLayout.LayoutParams(-1,dp(44)));
        EditText from=field(filterBox,"From date (YYYY-MM-DD)",InputType.TYPE_CLASS_DATETIME);from.setText(invoiceFilterFrom);
        EditText to=field(filterBox,"To date (YYYY-MM-DD)",InputType.TYPE_CLASS_DATETIME);to.setText(invoiceFilterTo);
        Button apply=primaryButton("Apply cash memo filters");
        filterBox.addView(apply);
        body.addView(filterBox);
        apply.setOnClickListener(v->{
            String start=text(from),end=text(to);
            if(!validOptionalDateRange(start,end))return;
            invoiceFilterFrom=start;invoiceFilterTo=end;invoiceFilterState=String.valueOf(state.getSelectedItem());
            render("invoices");
        });
        JSONArray source=sortedNewestFirst(store.rows("invoices"),"invoices");
        JSONArray filtered=new JSONArray();
        for(int i=0;i<source.length();i++){
            JSONObject invoice=source.optJSONObject(i);if(invoice==null)continue;
            if(!withinDateRange(invoice,"invoices",invoiceFilterFrom,invoiceFilterTo))continue;
            double total=invoice.optDouble("total"),paid=invoice.optDouble("paid_amount");
            double balance=Math.max(0,total-paid);
            boolean pending=invoice.optBoolean("local_pending")||invoice.optLong("id")<0;
            String status=pending?"Pending sync":balance<=0.009?"Paid":paid>0?"Partially paid":"Unpaid";
            if(!"All statuses".equals(invoiceFilterState)&&!invoiceFilterState.equals(status))continue;
            filtered.put(invoice);
        }
        cardTitle("Shared cash memos · "+filtered.length());
        addRecordDownloadButton("invoices",filtered);
        LinearLayout results=searchableResults("Search invoice number, customer, creator or date");
        renderInvoiceRows(results,filtered);
    }
    private void renderProducts() {
        heading("Menu Editor","Manage the approved item catalogue, SKUs and barcodes.");
        addStockAgingRadar();
        if(!isBusinessRecordReadOnly()){
            Button add=primaryButton("＋  Add product");add.setOnClickListener(v->addProduct());body.addView(add);
        }
        cardTitle("Menu Editor catalogue");
        LinearLayout results=searchableResults("Search product, SKU or barcode");
        EditText productFilter=(EditText)body.findViewWithTag("pt_search_input:Search product, SKU or barcode");
        if(productFilter!=null){
            Button scanSearch=actionButton("Scan barcode / QR to find product");
            scanSearch.setOnClickListener(v->scanBarcode(productFilter,
                    ()->Toast.makeText(activity,"Catalogue filtered by scanned barcode / SKU.",Toast.LENGTH_SHORT).show()));
            body.addView(scanSearch,Math.max(0,body.indexOfChild(results)));
        }
        JSONArray rows=store.rows("products");
        addRecordDownloadButton("products",rows);
        for(int i=rows.length()-1;i>=0;i--){
            JSONObject row=rows.optJSONObject(i);if(row==null)continue;
            String title=row.optString("name","Product");
            String subtitle="Available "+number(availableStock(row))+" "+row.optString("unit","piece")
                    +" · Sale "+money(row.optDouble("sale_price"));
            addListRowTo(results,title,subtitle,pendingLabel(row),
                    searchIndex(title,row.optString("sku",""),row.optString("barcode",""),row.optString("category",""),row.optString("unit","")));
        }
        if(rows.length()==0)empty("No products cached yet. Connect once to load your PRIME TRADE catalogue.");
    }

    private void renderSmartInventory() {
        heading("Smart Inventory Intelligence",
                "Live sales velocity, days of stock cover and historical supplier price trends. All suggestions are read-only.");
        JSONArray cached=store.rows("products");
        int low=0,zero=0;double value=0d;
        for(int i=0;i<cached.length();i++){JSONObject p=cached.optJSONObject(i);if(p==null)continue;
            double stock=availableStock(p);if(stock<=p.optDouble("reorder_level"))low++;
            if(stock<=0d)zero++;value+=stock*p.optDouble("purchase_price");
        }
        if(!androidOnline()||remoteAction==null){
            cardTitle("Offline · encrypted local snapshot");
            metricGrid(new String[][]{{"Products",String.valueOf(cached.length())},{"Low stock",String.valueOf(low)},
                    {"Out of stock",String.valueOf(zero)},{"Cached stock value",money(value)}});
            addListRow("Live demand analysis unavailable",
                    "Sales velocity, days of cover and supplier bill comparisons need a secure connection. Cached quantities remain available.",
                    "LOCAL SNAPSHOT ONLY");
            Button retry=primaryButton("↻  Retry live Smart Inventory");retry.setOnClickListener(v->render("smart_inventory"));body.addView(retry);return;
        }
        LinearLayout loading=new LinearLayout(activity);loading.setOrientation(VERTICAL);
        loading.setPadding(dp(12),dp(18),dp(12),dp(18));
        TextView wait=new TextView(activity);wait.setText("Analyzing 30-day sales, 90-day supplier trends and 180-day bill history…");
        wait.setTextColor(MUTED);wait.setTextSize(10);loading.addView(wait);body.addView(loading,new LinearLayout.LayoutParams(-1,-2));
        remoteAction.request("/api/smart-inventory","GET",null,(data,error)->activity.runOnUiThread(()->{
            if(!"smart_inventory".equals(section))return;
            body.removeView(loading);
            if(error!=null&&!error.trim().isEmpty()||data==null||!data.optBoolean("ok",false)){
                empty(error==null||error.trim().isEmpty()?"Smart Inventory could not load. Retry when connected.":error);
                Button retry=primaryButton("↻  Retry Smart Inventory");retry.setOnClickListener(v->render("smart_inventory"));body.addView(retry);return;
            }
            JSONObject summary=data.optJSONObject("summary");if(summary==null)summary=new JSONObject();
            JSONObject coverage=data.optJSONObject("data_coverage");if(coverage==null)coverage=new JSONObject();
            metricGrid(new String[][]{
                {"Products analyzed",String.valueOf(summary.optInt("product_count",0))},
                {"Reorder watch",String.valueOf(summary.optInt("watch_count",0))},
                {"Out of stock",String.valueOf(summary.optInt("stockout_count",0))},
                {"Suggested units",number(summary.optDouble("suggested_units",0))},
                {"Estimated restock",money(summary.optDouble("estimated_reorder_value",0))},
                {"Products with sales",String.valueOf(summary.optInt("products_with_sales_data",0))}
            });
            cardTitle("Demand & supplier signals");JSONArray products=data.optJSONArray("products");int shown=0;
            if(products!=null)for(int i=0;i<products.length()&&shown<10;i++){
                JSONObject p=products.optJSONObject(i);if(p==null)continue;
                String status=p.optString("status","stable");
                if(!"out_of_stock".equals(status)&&!"urgent".equals(status)&&!"reorder".equals(status))continue;
                boolean demand=coverage.optBoolean("sales_velocity_included",false)&&!p.isNull("average_daily_demand");
                String pace=demand?number(p.optDouble("average_daily_demand"))+" units/day · "+number(p.optDouble("sold_30d"))+" sold in 30d":"Sales movement not included for this rank";
                String cover=p.isNull("days_of_cover")?"Not calculated":number(p.optDouble("days_of_cover"))+" days cover";
                StringBuilder price=new StringBuilder();
                JSONArray supplierRows=p.optJSONArray("supplier_prices");
                if(supplierRows!=null&&coverage.optBoolean("supplier_price_comparison_included",false)){
                    int supplierShown=0;
                    for(int j=0;j<supplierRows.length()&&supplierShown<3;j++){
                        JSONObject supplierRow=supplierRows.optJSONObject(j);if(supplierRow==null)continue;
                        double recent=supplierRow.isNull("recent_90d_average")
                                ?supplierRow.optDouble("average_unit_cost",0)
                                :supplierRow.optDouble("recent_90d_average",0);
                        price.append(supplierShown==0?" · Supplier prices: ":" | ");
                        price.append(supplierRow.optString("supplier_name","Supplier"))
                                .append(" ").append(money(recent));
                        if(!supplierRow.isNull("latest_unit_cost"))
                            price.append(" (latest ").append(money(supplierRow.optDouble("latest_unit_cost"))).append(")");
                        if(!supplierRow.isNull("price_change_percent")){
                            double change=supplierRow.optDouble("price_change_percent");
                            price.append(" · 90d ").append(change>0?"+":"").append(number(change)).append("%");
                        }
                        supplierShown++;
                    }
                }
                String badge="out_of_stock".equals(status)?"OUT OF STOCK":"urgent".equals(status)?"URGENT · LOW COVER":"REORDER REVIEW";
                addListRow(p.optString("name","Product"),
                    "On hand "+number(p.optDouble("stock_quantity"))+" · Reorder level "+number(p.optDouble("reorder_level"))+
                    " · "+pace+" · "+cover+" · Suggested add +"+number(p.optDouble("suggested_reorder_quantity"))+price,
                    badge+" · EST. "+money(p.optDouble("estimated_reorder_value")));
                shown++;
            }
            if(shown==0)empty("No immediate reorder action is indicated. Products without demand history remain threshold-based.");
            TextView note=new TextView(activity);
            note.setText("Read-only planning · Sales window "+coverage.optInt("sales_window_days",0)+
                " days · Supplier bill history "+coverage.optInt("supplier_price_window_days",0)+
                " days. Price movement compares the latest 90 days with the prior 90 days; these are recorded bills, not live market quotes. No purchase order, stock, price or payment is changed.");
            note.setTextColor(MUTED);note.setTextSize(9);note.setLineSpacing(dp(2),1f);note.setPadding(dp(4),dp(9),dp(4),dp(9));body.addView(note);
            if(allowed("warehouse")){Button suppliers=actionButton("Open Supplier & Purchase Desk");suppliers.setOnClickListener(v->render("suppliers"));body.addView(suppliers);}
            Button refresh=primaryButton("↻  Refresh live inventory analysis");refresh.setOnClickListener(v->render("smart_inventory"));body.addView(refresh);
        }));
    }

    private void renderWarehouse() {
        heading("Warehouse management","Stock operations are available only within your Owner-approved role permissions.");
        if(!isBusinessRecordReadOnly()){
            Button add=primaryButton("＋  Record stock movement");add.setOnClickListener(v->addStock());body.addView(add);
        }
        cardTitle("Current products");
        LinearLayout productResults=searchableResults("Search warehouse product or SKU");
        EditText warehouseFilter=(EditText)body.findViewWithTag("pt_search_input:Search warehouse product or SKU");
        if(warehouseFilter!=null){
            Button scanStock=actionButton("Scan barcode / QR to locate stock item");
            scanStock.setOnClickListener(v->scanBarcode(warehouseFilter,
                    ()->Toast.makeText(activity,"Warehouse filtered by scanned barcode / SKU.",Toast.LENGTH_SHORT).show()));
            body.addView(scanStock,Math.max(0,body.indexOfChild(productResults)));
        }
        JSONArray rows=store.rows("products");
        for(int i=rows.length()-1;i>=0;i--){
            JSONObject row=rows.optJSONObject(i);if(row==null)continue;
            addListRowTo(productResults,row.optString("name","Product"),
                    "Available: "+number(availableStock(row))+" "+row.optString("unit","piece"),
                    pendingLabel(row),searchIndex(row.optString("name",""),row.optString("sku",""),row.optString("barcode","")));
        }
        addInventoryLotRadar();
        if(canViewBusinessRecords("stock")){
            JSONArray stockRows=sortedNewestFirst(store.rows("stock"),"stock");
            cardTitle("Recent movements");
            addRecordDownloadButton("stock",stockRows);
            addRecentRows(stockRows,"stock","product_name","movement_type","quantity");
        }else{
            cardTitle("Stock movement history · Restricted");
            empty("Previous stock movement records are restricted by your rank. Current product quantities remain available for assigned warehouse operations.");
        }
    }
    private void addInventoryLotRadar(){
        cardTitle("Batch & expiry intelligence");
        LinearLayout panel=new LinearLayout(activity);panel.setOrientation(VERTICAL);
        panel.setPadding(dp(12),dp(12),dp(12),dp(12));
        panel.setBackground(gradient(0xFFFFFFFF,0xFFF1F7F4,14,0xFFDCE9E3));
        LinearLayout.LayoutParams panelLp=new LinearLayout.LayoutParams(-1,-2);
        panelLp.topMargin=dp(6);panelLp.bottomMargin=dp(12);body.addView(panel,panelLp);
        TextView intro=new TextView(activity);
        intro.setText("Supplier batches, live available quantity and expiry risk · sales allocate by FEFO · expired batches are blocked for new cash memos.");
        intro.setTextColor(MUTED);intro.setTextSize(10);intro.setPadding(0,0,0,dp(8));panel.addView(intro);
        ProgressBar loading=new ProgressBar(activity);panel.addView(loading,new LinearLayout.LayoutParams(dp(28),dp(28)));
        if(remoteAction==null||!androidOnline()){
            TextView offline=new TextView(activity);
            offline.setText("Connect to PRIME TRADE to view the live batch ledger. The current stock snapshot remains available above.");
            offline.setTextColor(MUTED);offline.setTextSize(10);panel.addView(offline);loading.setVisibility(GONE);return;
        }
        remoteAction.request("/api/inventory-lots","GET",null,(data,error)->activity.runOnUiThread(()->{
            if(!panel.isAttachedToWindow()||!"warehouse".equals(section))return;
            panel.removeAllViews();
            if(error!=null&&!error.isEmpty()||data==null||!data.optBoolean("ok",false)){
                TextView failed=new TextView(activity);
                failed.setText(error==null||error.isEmpty()?"Live batch data could not be loaded. Refresh the Warehouse screen and retry.":error);
                failed.setTextColor(0xFF9A4C36);failed.setTextSize(10);panel.addView(failed);
                Button retry=actionButton("↻ Retry batch & expiry data");
                retry.setOnClickListener(v->render("warehouse"));panel.addView(retry,new LinearLayout.LayoutParams(-1,dp(40)));
                return;
            }
            JSONObject summary=data.optJSONObject("summary");if(summary==null)summary=new JSONObject();
            JSONArray lots=data.optJSONArray("lots");if(lots==null)lots=new JSONArray();
            String todayDate=today(),weekEnd=dateAfterDays(7),monthEnd=dateAfterDays(30);
            double expiredQty=summary.optDouble("expired_quantity",0d);
            String[] metricNames={"Expired qty","Due in 7 days","Due in 30 days","No expiry"};
            String[] metricValues={number(expiredQty),String.valueOf(summary.optInt("expiring_7d_lots",0)),String.valueOf(summary.optInt("expiring_30d_lots",0)),String.valueOf(summary.optInt("no_expiry_lots",0))};
            LinearLayout metrics=new LinearLayout(activity);metrics.setOrientation(HORIZONTAL);
            for(int i=0;i<metricNames.length;i++){
                LinearLayout tile=new LinearLayout(activity);tile.setOrientation(VERTICAL);
                tile.setPadding(dp(8),dp(8),dp(8),dp(8));tile.setBackground(gradient(0xFFF4F8F6,0xFFFFFFFF,10,0xFFE0EAE5));
                TextView value=new TextView(activity);value.setText(metricValues[i]);value.setTextColor(i==0&&expiredQty>0?0xFFB3483D:NAVY);value.setTypeface(Typeface.DEFAULT,Typeface.BOLD);value.setTextSize(17);tile.addView(value);
                TextView label=new TextView(activity);label.setText(metricNames[i]);label.setTextColor(MUTED);label.setTextSize(8);tile.addView(label);
                LinearLayout.LayoutParams tileLp=new LinearLayout.LayoutParams(0,-2,1f);tileLp.setMargins(dp(2),0,dp(2),dp(4));metrics.addView(tile,tileLp);
            }
            panel.addView(metrics);
            TextView subhead=new TextView(activity);subhead.setText("ACTIVE INVENTORY LOTS · EARLIEST EXPIRY FIRST");subhead.setTextColor(0xFF317361);subhead.setTypeface(Typeface.DEFAULT,Typeface.BOLD);subhead.setTextSize(9);subhead.setPadding(0,dp(8),0,dp(5));panel.addView(subhead);
            int shown=0;
            for(int i=0;i<lots.length()&&shown<30;i++){
                JSONObject lot=lots.optJSONObject(i);if(lot==null)continue;
                String expiry=lot.optString("expiry_date","");if(expiry.length()>10)expiry=expiry.substring(0,10);
                String statusLabel="NO EXPIRY RECORDED";
                if(!expiry.isEmpty()){
                    if(expiry.compareTo(todayDate)<0)statusLabel="EXPIRED · blocked for new sales";
                    else if(expiry.compareTo(weekEnd)<=0)statusLabel="EXPIRING IN 7 DAYS";
                    else if(expiry.compareTo(monthEnd)<=0)statusLabel="EXPIRING IN 30 DAYS";
                    else statusLabel="IN DATE";
                }
                String line="Lot "+lot.optString("lot_code",String.valueOf(lot.optLong("id")))+
                    " · Available "+number(lot.optDouble("available_quantity"))+" "+lot.optString("unit","")+
                    " · Expiry "+(expiry.isEmpty()?"not recorded":expiry)+
                    " · "+lot.optString("supplier_name",lot.optString("source_type",""));
                addListRowTo(panel,lot.optString("product_name","Product"),line,statusLabel,
                    searchIndex(lot.optString("product_name",""),lot.optString("sku",""),lot.optString("lot_code",""),expiry));
                shown++;
            }
            if(shown==0){
                TextView emptyLots=new TextView(activity);emptyLots.setText("No active lot records are currently available for this branch.");emptyLots.setTextColor(MUTED);emptyLots.setTextSize(10);panel.addView(emptyLots);
            }
            if(data.optBoolean("has_more",false)){
                TextView more=new TextView(activity);more.setText("The live ledger contains more than 30 active lots. The latest expiry-first entries are shown here; the Official Web radar provides the full list.");
                more.setTextColor(MUTED);more.setTextSize(9);more.setPadding(0,dp(8),0,0);panel.addView(more);
            }
        }));
    }

    private void renderList(String type,String title,String first,String second,Runnable add) {
        heading(title,"Search each record, filter by date and sync status, then open a record to review its saved details.");
        if(!isBusinessRecordReadOnly()&&allowed(type)){
            Button button=primaryButton("＋  Add new");button.setOnClickListener(v->add.run());body.addView(button);
        }
        if(!canViewBusinessRecords(type)){
            cardTitle(title+" history · Restricted");
            empty("This account may use only the actions enabled by the Owner. Saved "+title.toLowerCase()+" history is limited to the Owner, Main Branch Admin and Deputy Admin.");
            return;
        }
        LinearLayout filterBox=formBox();
        Spinner state=new Spinner(activity);
        String[] states={"All records","Waiting to sync","Needs attention","Synced / confirmed"};
        state.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,states));
        for(int i=0;i<states.length;i++)if(states[i].equals(recordFilterState))state.setSelection(i);
        filterBox.addView(state,new LinearLayout.LayoutParams(-1,dp(44)));
        EditText from=field(filterBox,"From date (YYYY-MM-DD)",InputType.TYPE_CLASS_DATETIME);from.setText(recordFilterFrom);
        EditText to=field(filterBox,"To date (YYYY-MM-DD)",InputType.TYPE_CLASS_DATETIME);to.setText(recordFilterTo);
        Button apply=primaryButton("Apply record filters");filterBox.addView(apply);body.addView(filterBox);
        apply.setOnClickListener(v->{
            String start=text(from),end=text(to);
            if(!validOptionalDateRange(start,end))return;
            recordFilterFrom=start;recordFilterTo=end;recordFilterState=String.valueOf(state.getSelectedItem());
            render(section);
        });
        cardTitle("Saved "+title.toLowerCase());
        JSONArray rows=sortedNewestFirst(store.rows(type),type);
        addRecordDownloadButton(type,rows);
        LinearLayout results=searchableResults("Search "+title.toLowerCase()+" records");
        int shown=0;
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.optJSONObject(i);if(row==null||!matchesRecordFilters(row,type))continue;
            String value=row.optString(second,"");
            if("amount".equals(second))value=money(row.optDouble(second));
            String label=row.optString(first,"Record");
            String subtitle=value+" · "+dateOf(row,type);
            LinearLayout card=addListRowTo(results,label,subtitle,pendingLabel(row),
                    searchIndex(label,subtitle,row.optString("id",""),row.optString("reference",""),row.optString("category",""),row.optString("invoice_no",""),row.optString("method","")));
            card.setContentDescription("Open "+title.toLowerCase()+" record "+label+" "+subtitle);
            card.setOnClickListener(v->showTransactionDetail(type,row));
            shown++;
        }
        if(shown==0)addListRowTo(results,"No matching "+title.toLowerCase()+" records","Change the date or sync-status filters, or connect once to load more records.","","no-matching-records");
    }

    private boolean validOptionalDateRange(String from,String to) {
        if(!from.isEmpty()&&!isIsoDate(from)){
            Toast.makeText(activity,"Enter the From date as a real date in YYYY-MM-DD format.",Toast.LENGTH_LONG).show();return false;
        }
        if(!to.isEmpty()&&!isIsoDate(to)){
            Toast.makeText(activity,"Enter the To date as a real date in YYYY-MM-DD format.",Toast.LENGTH_LONG).show();return false;
        }
        if(!from.isEmpty()&&!to.isEmpty()&&from.compareTo(to)>0){
            Toast.makeText(activity,"From date cannot be after To date.",Toast.LENGTH_LONG).show();return false;
        }
        return true;
    }

    private boolean withinDateRange(JSONObject row,String type,String from,String to) {
        if((from==null||from.isEmpty())&&(to==null||to.isEmpty()))return true;
        String date=dateOf(row,type);
        if(!isIsoDate(date))return false;
        return (from==null||from.isEmpty()||date.compareTo(from)>=0)
                &&(to==null||to.isEmpty()||date.compareTo(to)<=0);
    }

    private boolean matchesRecordFilters(JSONObject row,String type) {
        if(!withinDateRange(row,type,recordFilterFrom,recordFilterTo))return false;
        String error=row.optString("sync_error",row.optString("last_sync_error","")).trim();
        String syncStatus=row.optString("sync_status",row.optString("local_sync_status","")).toLowerCase(Locale.ROOT);
        boolean pending=row.optBoolean("local_pending")||row.optLong("id")<0||syncStatus.contains("pending");
        boolean attention=!error.isEmpty()||syncStatus.contains("reject")||syncStatus.contains("conflict")||syncStatus.contains("failed");
        switch(recordFilterState){
            case "Waiting to sync":return pending&&!attention;
            case "Needs attention":return attention;
            case "Synced / confirmed":return !pending&&!attention;
            default:return true;
        }
    }

    private void showTransactionDetail(String type,JSONObject row) {
        if(row==null)return;
        if(!canViewBusinessRecords(type)){
            Toast.makeText(activity,"This business record is restricted by your Owner-approved rank.",Toast.LENGTH_LONG).show();
            return;
        }
        LinearLayout content=new LinearLayout(activity);content.setOrientation(VERTICAL);
        content.setPadding(dp(13),dp(7),dp(13),dp(12));
        if("payments".equals(type)){
            addInvoiceSummaryRow(content,"Amount received",money(row.optDouble("amount")));
            addInvoiceSummaryRow(content,"Customer",row.optString("customer_name","Not recorded"));
            addInvoiceSummaryRow(content,"Payment method",row.optString("method",row.optString("payment_method","Not recorded")));
            addInvoiceSummaryRow(content,"Payment date",dateOf(row,"payments"));
            String invoiceNo=row.optString("invoice_no","");
            addInvoiceSummaryRow(content,"Linked cash memo",invoiceNo.isEmpty()?"Account payment · no invoice link":invoiceNo);
            String method=row.optString("method",row.optString("payment_method",""));
            long proof=row.optLong("document_id",row.optLong("payment_document_id",0));
            String proofLabel=method.equalsIgnoreCase("cash")?"Cash payment · proof not required":proof>0?"Original payment proof attached · reference "+proof:"No proof reference in this cached row · verify the Official record for older entries";
            addInvoiceSummaryRow(content,"Payment evidence",proofLabel);
        }else if("expenses".equals(type)){
            addInvoiceSummaryRow(content,"Expense",row.optString("title","Expense"));
            addInvoiceSummaryRow(content,"Category",row.optString("category","Not recorded"));
            addInvoiceSummaryRow(content,"Amount",money(row.optDouble("amount")));
            addInvoiceSummaryRow(content,"Payment method",row.optString("method","Not recorded"));
            addInvoiceSummaryRow(content,"Expense date",dateOf(row,"expenses"));
            addInvoiceSummaryRow(content,"Note",row.optString("note","Not recorded"));
            String method=row.optString("method","");
            long proof=row.optLong("document_id",0);
            String proofLabel=method.equalsIgnoreCase("cash")?"Cash expense · receipt not required":proof>0?"Original expense receipt attached · reference "+proof:"No receipt reference in this cached row · verify the Official record for older entries";
            addInvoiceSummaryRow(content,"Receipt evidence",proofLabel);
        }else{
            addInvoiceSummaryRow(content,"Record type",type);
            addInvoiceSummaryRow(content,"Record date",dateOf(row,type));
            addInvoiceSummaryRow(content,"Reference",row.optString("reference","Not recorded"));
        }
        String sync=pendingLabel(row);
        if(sync.isEmpty())sync="Cached record · confirm the latest sync time before relying on this snapshot";
        addInvoiceSummaryRow(content,"Sync state",sync);
        String error=row.optString("sync_error",row.optString("last_sync_error",""));
        if(!error.isEmpty())addInvoiceSummaryRow(content,"Action required",error);
        ScrollView scroll=new ScrollView(activity);scroll.addView(content);
        String title="payments".equals(type)?"Payment details":"expenses".equals(type)?"Expense details":"Record details";
        new AlertDialog.Builder(activity).setTitle(title).setView(scroll).setPositiveButton("Close",null).show();
    }

    private void renderReports() {
        if(!canDownloadBusinessRecords()){
            heading("Business reports · Restricted","Business record reports are reserved for the Owner, Main Branch Admin and Deputy Admin.");
            empty("This rank does not have permission to view or download the business record history.");
            return;
        }
        if(reportFrom.isEmpty())reportFrom=monthStartDate();
        if(reportTo.isEmpty())reportTo=today();
        heading("Business reports","Filter sales, receipts and expenses by business date. Receivables and stock are current snapshots.");

        LinearLayout range=formBox();
        EditText from=field(range,"From date (YYYY-MM-DD)",InputType.TYPE_CLASS_DATETIME);
        from.setText(reportFrom);
        EditText to=field(range,"To date (YYYY-MM-DD)",InputType.TYPE_CLASS_DATETIME);
        to.setText(reportTo);
        Button apply=primaryButton("Apply report date range");
        range.addView(apply);
        body.addView(range);
        apply.setOnClickListener(v->{
            String start=text(from),end=text(to);
            if(!isIsoDate(start)||!isIsoDate(end)){
                Toast.makeText(activity,"Enter both dates as YYYY-MM-DD.",Toast.LENGTH_LONG).show();
                return;
            }
            if(start.compareTo(end)>0){
                Toast.makeText(activity,"From date cannot be after To date.",Toast.LENGTH_LONG).show();
                return;
            }
            reportFrom=start;reportTo=end;
            render("reports");
        });

        JSONArray invoices=store.rows("invoices");
        JSONArray payments=store.rows("payments");
        JSONArray expenses=store.rows("expenses");
        JSONArray customers=store.rows("customers");
        JSONArray products=store.rows("products");
        double sales=sumInRange(invoices,"total","invoices",reportFrom,reportTo);
        double collected=sumInRange(payments,"amount","payments",reportFrom,reportTo);
        double expenseTotal=sumInRange(expenses,"amount","expenses",reportFrom,reportTo);
        double allTimeReceivable=sum(customers,"opening_balance")+sum(invoices,"total")-sum(payments,"amount");
        double stockValue=0;
        int lowStock=0;
        for(int i=0;i<products.length();i++){
            JSONObject product=products.optJSONObject(i);
            if(product==null)continue;
            double quantity=availableStock(product);
            stockValue+=quantity*product.optDouble("purchase_price");
            double threshold=product.optDouble("reorder_level");
            if(threshold>0&&quantity<=threshold)lowStock++;
        }
        cardTitle("Report period · "+reportFrom+" to "+reportTo);
        metricGrid(new String[][]{
                {"Invoice sales (period)",allowed("cash_memos")?money(sales):"Restricted"},
                {"Customer receipts (period)",allowed("payments")?money(collected):"Restricted"},
                {"Customer receivable (snapshot)",allowed("payments")&&allowed("customers")?money(allTimeReceivable):"Restricted"},
                {"Recorded expenses (period)",allowed("expenses")?money(expenseTotal):"Restricted"},
                {"Stock at current purchase cost",(allowed("products")||allowed("warehouse"))?money(stockValue):"Restricted"},
                {"Low-stock products",(allowed("products")||allowed("warehouse"))?String.valueOf(lowStock):"Restricted"}
        });
        if(canDownloadBusinessRecords()){
            Button export=primaryButton("⇩  Download report summary (CSV)");
            export.setOnClickListener(v->exportReportSummaryCsv());
            body.addView(export);
        }
        TextView note=new TextView(activity);
        note.setText("Period cash movement (receipts less recorded expenses): "+
                (allowed("payments")&&allowed("expenses")?money(collected-expenseTotal):"Restricted")+
                "\nReceivables are an all-time cached estimate. Stock and low-stock are current snapshots. Cash movement is not net profit. Offline entries remain provisional until Official confirms sync.");
        note.setTextColor(MUTED);note.setTextSize(10);note.setLineSpacing(dp(3),1f);
        LinearLayout.LayoutParams noteLp=new LinearLayout.LayoutParams(-1,-2);
        noteLp.topMargin=dp(10);body.addView(note,noteLp);

        if(allowed("reports")){
            Button audit=primaryButton("◈  Run financial & stock integrity audit");
            LinearLayout.LayoutParams auditLp=new LinearLayout.LayoutParams(-1,dp(48));
            auditLp.topMargin=dp(12);
            body.addView(audit,auditLp);
            audit.setOnClickListener(v->{
                if(!androidOnline()){
                    Toast.makeText(activity,"Connect to the internet to run the read-only reconciliation.",Toast.LENGTH_LONG).show();
                    return;
                }
                audit.setEnabled(false);
                audit.setText("Checking Official records…");
                remoteAction.request("/api/reconciliation","GET",new JSONObject(),(result,error)->{
                    audit.setEnabled(true);
                    audit.setText("◈  Run financial & stock integrity audit");
                    if(error!=null&&!error.isEmpty()||result==null){
                        Toast.makeText(activity,error==null||error.isEmpty()?"Official reconciliation returned no result.":error,Toast.LENGTH_LONG).show();
                        return;
                    }
                    JSONObject financial=result.optJSONObject("financial");
                    JSONObject inventory=result.optJSONObject("inventory");
                    JSONObject evidence=result.optJSONObject("evidence");
                    JSONObject coverage=result.optJSONObject("coverage");
                    if(financial==null)financial=new JSONObject();
                    if(inventory==null)inventory=new JSONObject();
                    if(evidence==null)evidence=new JSONObject();
                    if(coverage==null)coverage=new JSONObject();
                    StringBuilder report=new StringBuilder();
                    report.append("READ-ONLY AUDIT · ").append(result.optString("scope","Current branch"));
                    report.append("\n\nInvoice mismatches: ").append(financial.optInt("invoice_mismatches"));
                    report.append("\nSupplier bill mismatches: ").append(financial.optInt("supplier_bill_mismatches"));
                    report.append("\nStock mismatches: ").append(inventory.optInt("products_with_stock_mismatch"));
                    report.append("\nStock movement history coverage: ").append(coverage.optDouble("stock_history_coverage_percent")).append("%");
                    report.append("\n\nNon-cash customer payments missing evidence: ").append(evidence.optInt("noncash_customer_payments_without_proof"));
                    report.append("\nNon-cash supplier payments missing evidence: ").append(evidence.optInt("noncash_supplier_payments_without_proof"));
                    report.append("\nNon-cash expenses missing evidence: ").append(evidence.optInt("noncash_expenses_without_proof"));
                    report.append("\nSupplier bills without an attached document: ").append(evidence.optInt("supplier_bills_without_document"));
                    report.append("\nOld pending uploads: ").append(evidence.optInt("pending_uploads_older_than_48_hours"));
                    report.append("\n\nNothing was changed. Review any flagged legacy records before correcting them.");
                    new AlertDialog.Builder(activity).setTitle("PRIME TRADE · Reconciliation").setMessage(report.toString()).setPositiveButton("Close",null).show();
                });
            });
        }
    }
    private JSONObject supplierSnapshot(){
        JSONObject cached=store.readCache("supplier_management");
        return cached==null?new JSONObject():cached;
    }

    private JSONArray supplierRows(){
        JSONArray rows=supplierSnapshot().optJSONArray("suppliers");
        return rows==null?new JSONArray():rows;
    }

    private JSONArray supplierBills(){
        JSONArray rows=supplierSnapshot().optJSONArray("bills");
        return rows==null?new JSONArray():rows;
    }

    private boolean supplierFinanceAccess(){
        JSONObject data=supplierSnapshot();
        return data.optBoolean("finance_access",false)&&allowed("payments");
    }

    private void renderSuppliers(){
        JSONObject snapshot=supplierSnapshot();
        JSONArray suppliers=sortedSupplierRows(supplierRows());
        JSONArray bills=supplierBills();
        boolean finance=supplierFinanceAccess();
        heading("Supplier management","Supplier history is limited to the Owner, Main Branch Admin and Deputy Admin. Other roles may use only the Owner-approved operational actions.");
        boolean canViewSupplierHistory=canViewBusinessRecords("suppliers");
        boolean canManageSuppliers=allowed("warehouse")&&!isBusinessRecordReadOnly();
        if(canManageSuppliers){
            Button add=primaryButton("＋  Add supplier");
            add.setOnClickListener(v->addSupplier());
            body.addView(add);
            if(canViewSupplierHistory&&suppliers.length()>0){
                Button purchase=actionButton("＋  Purchase bill");
                LinearLayout.LayoutParams purchaseLp=new LinearLayout.LayoutParams(-1,dp(44));
                purchaseLp.topMargin=dp(7);body.addView(purchase,purchaseLp);
                purchase.setOnClickListener(v->addSupplierPurchase());
            }
        }
        if(finance&&!isBusinessRecordReadOnly()){
            Button pay=actionButton("◷  Record supplier payment");
            LinearLayout.LayoutParams payLp=new LinearLayout.LayoutParams(-1,dp(44));payLp.topMargin=dp(8);body.addView(pay,payLp);
            pay.setOnClickListener(v->addSupplierPayment());
        }
        TextView syncNote=new TextView(activity);
        syncNote.setText("Supplier operations require internet and Official server validation. Read-only ranks cannot create or change supplier records.");
        syncNote.setTextColor(MUTED);syncNote.setTextSize(10);syncNote.setLineSpacing(dp(2),1f);
        LinearLayout.LayoutParams noteLp=new LinearLayout.LayoutParams(-1,-2);noteLp.topMargin=dp(10);noteLp.bottomMargin=dp(4);body.addView(syncNote,noteLp);
        if(!canViewSupplierHistory){
            cardTitle("Supplier history · Restricted");
            empty("Supplier account, bill and payable history is limited to the Owner, Main Branch Admin and Deputy Admin.");
            return;
        }
        cardTitle("Supplier accounts · "+suppliers.length());
        addRecordDownloadButton("suppliers",suppliers);
        LinearLayout supplierResults=searchableResults("Search supplier name, phone or email");
        for(int i=0;i<suppliers.length();i++){
            JSONObject supplier=suppliers.optJSONObject(i);if(supplier==null)continue;
            long id=supplier.optLong("id");
            LinearLayout card=new LinearLayout(activity);card.setOrientation(VERTICAL);card.setPadding(dp(12),dp(11),dp(12),dp(11));
            card.setBackground(outlined(Color.WHITE,15,0xFFDDE5EB));card.setElevation(dp(2));
            TextView name=new TextView(activity);name.setText(supplier.optString("name","Supplier"));name.setTextColor(NAVY);name.setTextSize(13);name.setTypeface(Typeface.DEFAULT,Typeface.BOLD);card.addView(name);
            String detail=supplier.optString("phone","No phone")+(supplier.optString("email","").isEmpty()?"":" · "+supplier.optString("email"));
            TextView meta=new TextView(activity);meta.setText(detail);meta.setTextColor(MUTED);meta.setTextSize(10);
            LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(-1,-2);mp.topMargin=dp(4);card.addView(meta,mp);
            if(finance){
                TextView balance=new TextView(activity);balance.setText("Outstanding payable: "+money(supplier.optDouble("outstanding_balance")));balance.setTextColor(0xFF8D6B32);balance.setTextSize(10);balance.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
                LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-1,-2);bp.topMargin=dp(5);card.addView(balance,bp);
                Button ledger=smallButton("View supplier ledger");
                ledger.setOnClickListener(v->openSupplierLedger(id));
                LinearLayout.LayoutParams ledgerLp=new LinearLayout.LayoutParams(-1,dp(39));ledgerLp.topMargin=dp(8);card.addView(ledger,ledgerLp);
            }else{
                TextView access=new TextView(activity);access.setText("Financial figures hidden · Payments permission required");access.setTextColor(MUTED);access.setTextSize(9);card.addView(access);
            }
            card.setTag(searchIndex(supplier.optString("name",""),supplier.optString("phone",""),supplier.optString("email",""),supplier.optString("tax_id","")));
            LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2);cp.bottomMargin=dp(8);supplierResults.addView(card,cp);
        }
        if(suppliers.length()==0)empty("No supplier accounts are saved in this workspace yet.");
        cardTitle("Recent purchase bills · "+bills.length());
        addRecordDownloadButton("supplier_bills",bills);
        LinearLayout billResults=searchableResults("Search supplier bill number or supplier");
        addRecentSupplierBills(bills,billResults);
    }

    private JSONArray sortedSupplierRows(JSONArray source){
        List<JSONObject> rows=new ArrayList<>();
        for(int i=0;i<source.length();i++){JSONObject row=source.optJSONObject(i);if(row!=null)rows.add(row);}
        Collections.sort(rows,(a,b)->String.valueOf(b.optString("name","")).compareToIgnoreCase(a.optString("name","")));
        JSONArray out=new JSONArray();for(JSONObject row:rows)out.put(row);return out;
    }

    private void addRecentSupplierBills(JSONArray bills,LinearLayout target){
        List<JSONObject> rows=new ArrayList<>();
        for(int i=0;i<bills.length();i++){JSONObject b=bills.optJSONObject(i);if(b!=null)rows.add(b);}
        Collections.sort(rows,(a,b)->b.optString("bill_date","").compareTo(a.optString("bill_date","")));
        int shown=Math.min(20,rows.size());
        for(int i=0;i<shown;i++){
            JSONObject bill=rows.get(i);
            String amount=supplierFinanceAccess()?money(bill.optDouble("total")):"Financial details restricted";
            String paid=supplierFinanceAccess()?" · Paid "+money(bill.optDouble("paid_amount")):"";
            String label=bill.optString("bill_no","Purchase bill");
            JSONArray items=bill.optJSONArray("items");StringBuilder itemSummary=new StringBuilder();
            if(items!=null)for(int k=0;k<items.length();k++){JSONObject item=items.optJSONObject(k);if(item==null)continue;if(itemSummary.length()>0)itemSummary.append(" · ");itemSummary.append(item.optString("product_name","Item")).append(" ").append(number(item.optDouble("quantity"))).append(" ").append(item.optString("unit","piece"));if(supplierFinanceAccess())itemSummary.append(" @ ").append(money(item.optDouble("unit_cost")));}
            String detail=bill.optString("supplier_name","Supplier")+" · "+bill.optString("bill_date","")+" · "+amount+paid+(itemSummary.length()>0?" · "+itemSummary:"");
            addListRowTo(target,label,detail,bill.optString("status",""),
                    searchIndex(label,detail,bill.optString("supplier_name",""),bill.optString("bill_date","")));
        }
        if(shown==0)empty("No purchase bills are currently cached.");
    }

    private void addSupplier(){
        if(isBusinessRecordReadOnly()){
            Toast.makeText(activity,"This rank is read-only for business records.",Toast.LENGTH_LONG).show();
            return;
        }
        if(!allowed("warehouse")){Toast.makeText(activity,"Warehouse permission is required.",Toast.LENGTH_LONG).show();return;}
        LinearLayout form=formBox();
        EditText name=field(form,"Supplier / company name *",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        EditText phone=field(form,"Phone number",InputType.TYPE_CLASS_PHONE);
        EditText email=field(form,"Email",InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        EditText address=field(form,"Address",InputType.TYPE_CLASS_TEXT);
        EditText opening=field(form,"Opening payable balance (PKR)",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);opening.setText("0");
        EditText terms=field(form,"Payment terms (days)",InputType.TYPE_CLASS_NUMBER);terms.setText("0");
        EditText tax=field(form,"Tax ID (optional)",InputType.TYPE_CLASS_TEXT);
        EditText notes=field(form,"Notes",InputType.TYPE_CLASS_TEXT);
        showForm("Add supplier",form,"Save supplier",()->{
            if(!androidOnline()){throw new IllegalStateException("Connect to the internet to create a supplier. No incomplete offline supplier record was created.");}
            String label=text(name);if(label.isEmpty())throw new IllegalArgumentException("Supplier name is required.");
            double balance=decimal(opening);int paymentTerms=integer(terms);
            if(balance>0&&!supplierFinanceAccess())throw new IllegalArgumentException("Your Owner must grant Payments permission to set an opening payable balance.");
            if(paymentTerms<0||paymentTerms>365)throw new IllegalArgumentException("Payment terms must be from 0 to 365 days.");
            JSONObject request=new JSONObject();jsonPut(request,"action","supplier");jsonPut(request,"name",label);jsonPut(request,"phone",text(phone));jsonPut(request,"email",text(email));jsonPut(request,"address",text(address));jsonPut(request,"opening_balance",balance);jsonPut(request,"payment_terms_days",paymentTerms);jsonPut(request,"tax_id",text(tax));jsonPut(request,"notes",text(notes));
            requestSupplierOperation("Add supplier","/api/suppliers",request);
        });
    }

    private void addSupplierPurchase(){
        if(isBusinessRecordReadOnly()){
            Toast.makeText(activity,"This rank is read-only for business records.",Toast.LENGTH_LONG).show();
            return;
        }
        if(!allowed("warehouse")){Toast.makeText(activity,"Warehouse permission is required.",Toast.LENGTH_LONG).show();return;}
        if(!androidOnline()){Toast.makeText(activity,"Connect to the internet to record a purchase. No offline purchase was created.",Toast.LENGTH_LONG).show();return;}
        JSONArray currentSuppliers=supplierRows(),cachedProducts=store.rows("products");
        if(currentSuppliers.length()==0){Toast.makeText(activity,"Add a supplier first, then record a purchase bill.",Toast.LENGTH_LONG).show();return;}
        List<JSONObject> suppliers=new ArrayList<>(),products=new ArrayList<>();
        List<String> supplierNames=new ArrayList<>(),productNames=new ArrayList<>();
        for(int i=0;i<currentSuppliers.length();i++){JSONObject row=currentSuppliers.optJSONObject(i);if(row!=null){suppliers.add(row);supplierNames.add(row.optString("name","Supplier"));}}
        productNames.add("Custom / non-stock line");
        for(int i=0;i<cachedProducts.length();i++){JSONObject row=cachedProducts.optJSONObject(i);if(row!=null&&row.optLong("id")>0){products.add(row);productNames.add(row.optString("name","Product"));}}
        LinearLayout form=formBox();
        Spinner supplier=new Spinner(activity);supplier.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,supplierNames));form.addView(supplier,new LinearLayout.LayoutParams(-1,dp(48)));
        EditText billNo=field(form,"Supplier bill / invoice number *",InputType.TYPE_CLASS_TEXT);
        EditText billDate=field(form,"Bill date (YYYY-MM-DD) *",InputType.TYPE_CLASS_DATETIME);billDate.setText(today());
        EditText dueDate=field(form,"Due date (YYYY-MM-DD, optional)",InputType.TYPE_CLASS_DATETIME);
        final long[] billDocumentId={0};
        TextView billProofStatus=new TextView(activity);billProofStatus.setText("Supplier original bill / invoice is required.");billProofStatus.setTextColor(MUTED);billProofStatus.setTextSize(9);form.addView(billProofStatus);
        Button attachBill=actionButton("Attach original supplier bill / invoice");
        form.addView(attachBill,new LinearLayout.LayoutParams(-1,dp(42)));
        attachBill.setOnClickListener(v->{
            if(!androidOnline()){Toast.makeText(activity,"Connect to the internet to upload the supplier bill.",Toast.LENGTH_LONG).show();return;}
            documentUploadAction.upload("supplier_bill",(documentId,error)->{
                if(error!=null&&!error.isEmpty()){Toast.makeText(activity,error,Toast.LENGTH_LONG).show();return;}
                billDocumentId[0]=documentId;billProofStatus.setText("Supplier bill uploaded securely · reference "+documentId);billProofStatus.setTextColor(0xFF18734A);
            });
        });
        cardTitleForForm(form,"PURCHASE ITEMS");
        LinearLayout linesHost=new LinearLayout(activity);linesHost.setOrientation(VERTICAL);form.addView(linesHost);
        List<SupplierLineInput> lines=new ArrayList<>();addSupplierPurchaseLine(linesHost,products,productNames,lines);
        Button more=actionButton("＋  Add another purchase item");form.addView(more,new LinearLayout.LayoutParams(-1,dp(43)));
        more.setOnClickListener(v->addSupplierPurchaseLine(linesHost,products,productNames,lines));
        EditText discount=field(form,"Purchase discount (PKR)",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);discount.setText("0");
        EditText taxName=field(form,"Supplier tax / levy name (e.g. Fuel Tax / GST)",InputType.TYPE_CLASS_TEXT);
        Spinner taxMethod=new Spinner(activity);taxMethod.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,new String[]{"Percentage (%)","Fixed PKR amount"}));form.addView(taxMethod,new LinearLayout.LayoutParams(-1,dp(44)));
        EditText taxValue=field(form,"Tax value (leave 0 when not applicable)",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);taxValue.setText("0");
        CheckBox taxInStockCost=new CheckBox(activity);taxInStockCost.setText("Include tax in inventory cost (non-recoverable tax only)");taxInStockCost.setTextColor(NAVY);taxInStockCost.setTextSize(10);form.addView(taxInStockCost);
        EditText paid=field(form,"Initial payment (PKR)",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);paid.setText("0");
        EditText paymentDate=field(form,"Payment date (YYYY-MM-DD)",InputType.TYPE_CLASS_DATETIME);paymentDate.setText(today());
        TextView methodLabel=new TextView(activity);methodLabel.setText("PAYMENT METHOD");methodLabel.setTextColor(MUTED);methodLabel.setTextSize(9);methodLabel.setTypeface(Typeface.DEFAULT,Typeface.BOLD);form.addView(methodLabel);
        Spinner method=paymentMethodSpinner(form);
        final long[] initialPaymentProofId={0};
        TextView initialPaymentProofStatus=new TextView(activity);initialPaymentProofStatus.setText("Cash initial payment needs no slip. Online initial payment needs a separate bank / wallet receipt.");initialPaymentProofStatus.setTextColor(MUTED);initialPaymentProofStatus.setTextSize(9);form.addView(initialPaymentProofStatus);
        Button attachInitialPaymentProof=actionButton("Attach initial supplier payment slip");
        form.addView(attachInitialPaymentProof,new LinearLayout.LayoutParams(-1,dp(42)));
        attachInitialPaymentProof.setOnClickListener(v->{
            if(!androidOnline()){Toast.makeText(activity,"Connect to the internet to upload the supplier payment slip.",Toast.LENGTH_LONG).show();return;}
            documentUploadAction.upload("supplier_payment_proof",(documentId,error)->{
                if(error!=null&&!error.isEmpty()){Toast.makeText(activity,error,Toast.LENGTH_LONG).show();return;}
                initialPaymentProofId[0]=documentId;initialPaymentProofStatus.setText("Initial supplier payment slip uploaded securely · reference "+documentId);initialPaymentProofStatus.setTextColor(0xFF18734A);
            });
        });
        EditText notes=field(form,"Purchase note",InputType.TYPE_CLASS_TEXT);
        showForm("Record supplier purchase bill",form,"Save purchase",()->{
            if(!androidOnline())throw new IllegalStateException("Internet is required to validate and save this supplier purchase.");
            if(billDocumentId[0]<=0)throw new IllegalArgumentException("Upload the original supplier bill / invoice before saving this purchase.");
            if(lines.isEmpty())throw new IllegalArgumentException("Add at least one purchase item.");
            double initial=decimal(paid);if(initial>0&&!supplierFinanceAccess())throw new IllegalArgumentException("Payments permission is required for an initial supplier payment.");
            String initialMethod=String.valueOf(method.getSelectedItem());
            boolean initialOnline=initial>0&&!initialMethod.equalsIgnoreCase("cash");
            if(initialOnline&&initialPaymentProofId[0]<=0)throw new IllegalArgumentException("Upload the separate bank / wallet slip for the initial online supplier payment.");
            JSONArray itemArray=new JSONArray();
            for(SupplierLineInput line:lines){
                double q=decimal(line.quantity),cost=decimal(line.cost);
                if(q<=0||cost<0)throw new IllegalArgumentException("Each purchase item needs a positive quantity and a valid unit cost.");
                JSONObject item=new JSONObject();int pos=line.product.getSelectedItemPosition();
                if(pos>0&&pos<=products.size()){
                    JSONObject product=products.get(pos-1);jsonPut(item,"product_id",product.optLong("id"));jsonPut(item,"product_name",product.optString("name"));
                }else{
                    String custom=text(line.customName);if(custom.isEmpty())throw new IllegalArgumentException("Enter a custom item name or select a product.");
                    jsonPut(item,"product_name",custom);
                    jsonPut(item,"create_raw_material",line.createRawMaterial.isChecked());
                    if(line.createRawMaterial.isChecked())jsonPut(item,"unit",String.valueOf(line.unit.getSelectedItem()));
                }
                String lot=text(line.lotCode),expiry=text(line.expiryDate);
                if((!lot.isEmpty()||!expiry.isEmpty())&&pos==0&&!line.createRawMaterial.isChecked())
                    throw new IllegalArgumentException("Batch / expiry details require a stock product or the Create Raw Material option.");
                if(!expiry.isEmpty()&&!isIsoDate(expiry))throw new IllegalArgumentException("Enter a real batch expiry date in YYYY-MM-DD format.");
                if(!lot.isEmpty())jsonPut(item,"lot_code",lot);
                if(!expiry.isEmpty())jsonPut(item,"expiry_date",expiry);
                jsonPut(item,"quantity",q);jsonPut(item,"unit_cost",cost);itemArray.put(item);
            }
            String taxLabel=text(taxName);double taxRate=decimal(taxValue);String taxMode=taxMethod.getSelectedItemPosition()==0?"percent":"fixed";
            if(taxRate<0||(taxMode.equals("percent")&&taxRate>100))throw new IllegalArgumentException("Supplier tax must be non-negative and a percentage cannot exceed 100.");
            if(taxRate>0&&taxLabel.isEmpty())throw new IllegalArgumentException("Enter a name for the supplier tax / levy.");
            JSONObject request=new JSONObject();jsonPut(request,"action","purchase");jsonPut(request,"supplier_id",suppliers.get(supplier.getSelectedItemPosition()).optLong("id"));jsonPut(request,"bill_no",text(billNo));jsonPut(request,"bill_date",dateOrToday(text(billDate)));jsonPut(request,"due_date",text(dueDate).isEmpty()?JSONObject.NULL:dateOrToday(text(dueDate)));jsonPut(request,"items",itemArray);jsonPut(request,"discount",decimal(discount));jsonPut(request,"tax_name",taxLabel);jsonPut(request,"tax_method",taxMode);jsonPut(request,"tax_rate",taxRate);jsonPut(request,"tax_in_stock_cost",taxInStockCost.isChecked());jsonPut(request,"paid_amount",initial);jsonPut(request,"payment_date",dateOrToday(text(paymentDate)));jsonPut(request,"method",initialMethod);if(initialOnline)jsonPut(request,"initial_payment_document_id",initialPaymentProofId[0]);jsonPut(request,"notes",text(notes));jsonPut(request,"document_id",billDocumentId[0]);
            requestSupplierOperation("Save supplier purchase","/api/suppliers",request);
        });
    }

    private static final class SupplierLineInput {
        final LinearLayout card;final Spinner product,unit;final CheckBox createRawMaterial;final EditText customName,quantity,cost,lotCode,expiryDate;
        SupplierLineInput(LinearLayout card,Spinner product,Spinner unit,CheckBox createRawMaterial,EditText customName,EditText quantity,EditText cost,EditText lotCode,EditText expiryDate){
            this.card=card;this.product=product;this.unit=unit;this.createRawMaterial=createRawMaterial;this.customName=customName;this.quantity=quantity;this.cost=cost;this.lotCode=lotCode;this.expiryDate=expiryDate;
        }
    }

    private void addSupplierPurchaseLine(LinearLayout host,List<JSONObject> products,List<String> labels,List<SupplierLineInput> lines){
        LinearLayout card=formBox();
        TextView heading=new TextView(activity);heading.setText("PURCHASE ITEM "+(lines.size()+1));heading.setTextColor(NAVY);heading.setTypeface(Typeface.DEFAULT,Typeface.BOLD);heading.setTextSize(9);card.addView(heading);
        Spinner picker=new Spinner(activity);picker.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,labels));card.addView(picker,new LinearLayout.LayoutParams(-1,dp(44)));
        EditText custom=field(card,"Custom item name (if not in catalogue)",InputType.TYPE_CLASS_TEXT);
        CheckBox createRaw=new CheckBox(activity);createRaw.setText("Create / reuse this item as a Raw Material stock product");createRaw.setTextColor(NAVY);createRaw.setTextSize(10);card.addView(createRaw);
        String[] units={"kg","liter","piece","bag","carton","pack"};
        Spinner unit=new Spinner(activity);unit.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,units));unit.setEnabled(false);card.addView(unit,new LinearLayout.LayoutParams(-1,dp(42)));
        EditText quantity=field(card,"Quantity *",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        EditText cost=field(card,"Unit purchase cost (PKR) *",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        EditText lotCode=field(card,"Batch / lot code (optional)",InputType.TYPE_CLASS_TEXT);
        EditText expiryDate=field(card,"Expiry date (YYYY-MM-DD · optional)",InputType.TYPE_CLASS_DATETIME);
        SupplierLineInput input=new SupplierLineInput(card,picker,unit,createRaw,custom,quantity,cost,lotCode,expiryDate);
        picker.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(android.widget.AdapterView<?> parent,View view,int position,long id){
                if(position>0&&position<=products.size()){
                    JSONObject selected=products.get(position-1);custom.setText(selected.optString("name",""));custom.setEnabled(false);
                    createRaw.setChecked(false);createRaw.setEnabled(false);unit.setEnabled(false);
                    String savedUnit=selected.optString("unit","piece");for(int i=0;i<units.length;i++)if(units[i].equalsIgnoreCase(savedUnit))unit.setSelection(i);
                }else{custom.setEnabled(true);createRaw.setEnabled(true);unit.setEnabled(createRaw.isChecked());}
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent){}
        });
        createRaw.setOnCheckedChangeListener((button,checked)->unit.setEnabled(checked&&picker.getSelectedItemPosition()==0));
        Button remove=actionButton("Remove item");
        remove.setOnClickListener(v->{if(lines.size()<=1){Toast.makeText(activity,"A purchase bill needs at least one item.",Toast.LENGTH_SHORT).show();return;}lines.remove(input);host.removeView(card);});
        card.addView(remove,new LinearLayout.LayoutParams(-1,dp(38)));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(8);host.addView(card,lp);lines.add(input);
    }

    private void addSupplierPayment(){
        if(isBusinessRecordReadOnly()){
            Toast.makeText(activity,"This rank is read-only for business records.",Toast.LENGTH_LONG).show();
            return;
        }
        if(!supplierFinanceAccess()){Toast.makeText(activity,"Warehouse and Payments access are required.",Toast.LENGTH_LONG).show();return;}
        if(!androidOnline()){Toast.makeText(activity,"Connect to the internet to record a supplier payment. No offline payment was created.",Toast.LENGTH_LONG).show();return;}
        JSONArray current=supplierRows(),bills=supplierBills();
        if(current.length()==0){Toast.makeText(activity,"Add a supplier first.",Toast.LENGTH_LONG).show();return;}
        List<JSONObject> suppliers=new ArrayList<>(),unpaidBills=new ArrayList<>();List<String> names=new ArrayList<>(),billLabels=new ArrayList<>();
        for(int i=0;i<current.length();i++){JSONObject x=current.optJSONObject(i);if(x!=null){suppliers.add(x);names.add(x.optString("name","Supplier"));}}
        List<String> billNames=new ArrayList<>();billNames.add("Account payment · no bill link");
        for(int i=0;i<bills.length();i++){JSONObject x=bills.optJSONObject(i);if(x!=null&&x.optDouble("total")>x.optDouble("paid_amount")){unpaidBills.add(x);billNames.add(x.optString("bill_no","Bill")+" · "+x.optString("supplier_name","Supplier")+" · "+money(x.optDouble("total")-x.optDouble("paid_amount")));}}
        LinearLayout form=formBox();
        Spinner supplier=new Spinner(activity);supplier.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,names));form.addView(supplier,new LinearLayout.LayoutParams(-1,dp(46)));
        Spinner bill=new Spinner(activity);bill.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,billNames));form.addView(bill,new LinearLayout.LayoutParams(-1,dp(46)));
        EditText amount=field(form,"Payment amount (PKR) *",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        TextView methodLabel=new TextView(activity);methodLabel.setText("PAYMENT METHOD");methodLabel.setTextColor(MUTED);methodLabel.setTextSize(9);methodLabel.setTypeface(Typeface.DEFAULT,Typeface.BOLD);form.addView(methodLabel);
        Spinner method=paymentMethodSpinner(form);
        EditText date=field(form,"Payment date (YYYY-MM-DD)",InputType.TYPE_CLASS_DATETIME);date.setText(today());
        EditText note=field(form,"Payment note",InputType.TYPE_CLASS_TEXT);
        final long[] proofId={0};
        TextView proofStatus=new TextView(activity);proofStatus.setText("Cash supplier payments need no slip. Every online payment needs the bank / wallet receipt.");proofStatus.setTextColor(MUTED);proofStatus.setTextSize(9);form.addView(proofStatus);
        Button attachProof=actionButton("Attach supplier payment slip");
        form.addView(attachProof,new LinearLayout.LayoutParams(-1,dp(42)));
        attachProof.setOnClickListener(v->{
            if(!androidOnline()){Toast.makeText(activity,"Connect to the internet to upload the supplier payment slip.",Toast.LENGTH_LONG).show();return;}
            documentUploadAction.upload("supplier_payment_proof",(documentId,error)->{
                if(error!=null&&!error.isEmpty()){Toast.makeText(activity,error,Toast.LENGTH_LONG).show();return;}
                proofId[0]=documentId;proofStatus.setText("Supplier payment slip uploaded securely · reference "+documentId);proofStatus.setTextColor(0xFF18734A);
            });
        });
        bill.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(android.widget.AdapterView<?> parent,View view,int position,long id){
                if(position>0&&position<=unpaidBills.size()){
                    JSONObject selected=unpaidBills.get(position-1);
                    int supplierPosition=0;for(int i=0;i<suppliers.size();i++)if(suppliers.get(i).optLong("id")==selected.optLong("supplier_id"))supplierPosition=i;
                    supplier.setSelection(supplierPosition);
                    amount.setText(String.valueOf(Math.max(0,selected.optDouble("total")-selected.optDouble("paid_amount"))));
                }
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent){}
        });
        showForm("Record supplier payment",form,"Save payment",()->{
            if(!androidOnline())throw new IllegalStateException("Internet is required to validate the supplier payment.");
            double value=decimal(amount);if(value<=0)throw new IllegalArgumentException("Enter a payment greater than zero.");
            String paymentMethod=String.valueOf(method.getSelectedItem());
            boolean onlinePayment=!paymentMethod.equalsIgnoreCase("cash");
            if(onlinePayment&&proofId[0]<=0)throw new IllegalArgumentException("Upload the original bank / wallet slip before saving an online supplier payment.");
            JSONObject request=new JSONObject();jsonPut(request,"action","payment");jsonPut(request,"supplier_id",suppliers.get(supplier.getSelectedItemPosition()).optLong("id"));
            int selectedBill=bill.getSelectedItemPosition();if(selectedBill>0&&selectedBill<=unpaidBills.size())jsonPut(request,"supplier_bill_id",unpaidBills.get(selectedBill-1).optLong("id"));
            jsonPut(request,"amount",value);jsonPut(request,"method",paymentMethod);jsonPut(request,"payment_date",dateOrToday(text(date)));jsonPut(request,"note",text(note));if(onlinePayment)jsonPut(request,"document_id",proofId[0]);
            requestSupplierOperation("Record supplier payment","/api/suppliers",request);
        });
    }

    private void requestSupplierOperation(String label,String path,JSONObject request){
        remoteAction.request(path,"POST",request,(data,error)->{
            if(error!=null&&!error.isEmpty()){Toast.makeText(activity,label+" failed: "+error,Toast.LENGTH_LONG).show();return;}
            Toast.makeText(activity,label+" saved in PRIME TRADE Official.",Toast.LENGTH_LONG).show();
            syncAction.run();
            body.postDelayed(()->render("suppliers"),1800);
        });
    }

    private void cardTitleForForm(LinearLayout form,String value){
        TextView title=new TextView(activity);title.setText(value);title.setTextColor(NAVY);title.setTextSize(10);title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(12);lp.bottomMargin=dp(5);form.addView(title,lp);
    }

    private void openSupplierLedger(long supplierId){
        if(supplierId<=0||!canViewBusinessRecords("suppliers"))return;
        if(!supplierFinanceAccess()){Toast.makeText(activity,"Payments permission is required to open supplier financial details.",Toast.LENGTH_LONG).show();return;}
        remoteAction.request("/api/supplier-ledger?supplier_id="+supplierId,"GET",null,(data,error)->{
            if(error!=null&&!error.isEmpty()){Toast.makeText(activity,"Supplier ledger: "+error,Toast.LENGTH_LONG).show();return;}
            renderSupplierLedger(data);
        });
    }

    private void renderSupplierLedger(JSONObject data){
        if(!canViewBusinessRecords("suppliers")){
            Toast.makeText(activity,"Supplier account history is restricted by your rank.",Toast.LENGTH_LONG).show();
            return;
        }
        JSONObject supplier=data.optJSONObject("supplier"),summary=data.optJSONObject("summary");
        if(supplier==null)supplier=new JSONObject();if(summary==null)summary=new JSONObject();
        LinearLayout content=new LinearLayout(activity);content.setOrientation(VERTICAL);content.setPadding(dp(12),dp(8),dp(12),dp(8));
        String[] labels={"Opening payable","Purchases billed","Payments made","Outstanding payable"};
        String[] keys={"opening_balance","billed","paid","outstanding"};
        for(int i=0;i<labels.length;i++){
            LinearLayout row=new LinearLayout(activity);row.setGravity(Gravity.CENTER_VERTICAL);
            TextView l=new TextView(activity);l.setText(labels[i]);l.setTextColor(MUTED);l.setTextSize(11);
            TextView v=new TextView(activity);v.setText(money(summary.optDouble(keys[i])));v.setTextColor(NAVY);v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);v.setTextSize(12);
            row.addView(l,new LinearLayout.LayoutParams(0,-2,1));row.addView(v,new LinearLayout.LayoutParams(-2,-2));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(7);content.addView(row,lp);
        }
        TextView header=new TextView(activity);header.setText("SUPPLIER ACCOUNT TRANSACTIONS");header.setTextColor(0xFF9B793E);header.setTextSize(9);header.setTypeface(Typeface.DEFAULT,Typeface.BOLD);header.setPadding(0,dp(9),0,dp(7));content.addView(header);
        JSONArray events=data.optJSONArray("events");
        if(events==null||events.length()==0){TextView empty=new TextView(activity);empty.setText("No supplier transactions recorded.");empty.setTextColor(MUTED);empty.setTextSize(11);content.addView(empty);}
        else for(int i=0;i<events.length();i++){
            JSONObject e=events.optJSONObject(i);if(e==null)continue;
            LinearLayout card=new LinearLayout(activity);card.setOrientation(VERTICAL);card.setPadding(dp(10),dp(8),dp(10),dp(8));card.setBackground(round(0xFFF5F7F9,10));
            TextView title=new TextView(activity);title.setText(e.optString("reference","Transaction")+" · "+e.optString("description",e.optString("kind")));title.setTextColor(NAVY);title.setTextSize(11);title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);card.addView(title);
            TextView detail=new TextView(activity);detail.setText(e.optString("date","")+"   Debit "+money(e.optDouble("debit"))+"   Credit "+money(e.optDouble("credit"))+"\nRunning balance: "+money(e.optDouble("running_balance")));detail.setTextColor(MUTED);detail.setTextSize(9);card.addView(detail);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(6);content.addView(card,lp);
        }
        ScrollView scroll=new ScrollView(activity);scroll.addView(content);
        new AlertDialog.Builder(activity).setTitle(supplier.optString("name","Supplier")+" · Supplier ledger").setView(scroll).setPositiveButton("Close",null).show();
    }

    private void applyPreferredDirection() {
        SharedPreferences prefs=activity.getSharedPreferences("pt_global_preferences",Context.MODE_PRIVATE);
        String language=prefs.getString("language","en");
        int direction=("ur".equals(language)||"ar".equals(language))
                ?View.LAYOUT_DIRECTION_RTL:View.LAYOUT_DIRECTION_LTR;
        activity.getWindow().getDecorView().setLayoutDirection(direction);
    }

    private void renderDashboardUpdateCard() {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(VERTICAL);
        card.setPadding(dp(14),dp(12),dp(14),dp(11));
        card.setBackground(gradient(0xFF102B3D,0xFF28616B,17,0xFFD6AA61));
        card.setElevation(dp(3));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin = dp(10);
        lp.bottomMargin = dp(4);
        TextView kicker = new TextView(activity);
        kicker.setText("PRIME TRADE UPDATE AVAILABLE");
        kicker.setTextColor(0xFFFFE2A2);
        kicker.setTextSize(8);
        kicker.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        TextView title = new TextView(activity);
        title.setText("New version " + latestAppVersion);
        title.setTextColor(Color.WHITE);
        title.setTextSize(15);
        title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        TextView note = new TextView(activity);
        note.setText(appUpdateNotes.isEmpty()?appUpdateStatus:appUpdateNotes);
        note.setTextColor(0xFFDCE9ED);
        note.setTextSize(10);
        note.setMaxLines(3);
        note.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(-1,-2);
        titleLp.topMargin = dp(4);
        LinearLayout.LayoutParams noteLp = new LinearLayout.LayoutParams(-1,-2);
        noteLp.topMargin = dp(3);
        card.addView(kicker);
        card.addView(title,titleLp);
        card.addView(note,noteLp);
        Button update = smallButton("DOWNLOAD UPDATE");
        update.setTextColor(0xFF173247);
        update.setBackground(gradient(0xFFF5D99B,0xFFD6AA61,12,0xFFFFE9B8));
        LinearLayout.LayoutParams buttonLp = new LinearLayout.LayoutParams(-1,dp(43));
        buttonLp.topMargin = dp(9);
        card.addView(update,buttonLp);
        update.setOnClickListener(v->{ if(installAppUpdateAction!=null)installAppUpdateAction.run(); });
        body.addView(card,lp);
    }

    
    /** PRIME CORE device resource and memory unit. Read-only metrics; no device settings are changed. */
    private String primeCoreFormatGb(long megabytes) {
        return String.format(Locale.ROOT, "%.1f GB", Math.max(0L,megabytes) / 1024d);
    }

    private String primeCoreMetricText(PrimeCoreRuntimeUnit.Snapshot snapshot) {
        return "CPU LOGICAL CORES     " + snapshot.cpuCores
                + "\nTOTAL DEVICE RAM       " + primeCoreFormatGb(snapshot.totalRamMb)
                + "\nAVAILABLE SYSTEM RAM   " + primeCoreFormatGb(snapshot.availableRamMb)
                + "\nPRIME TRADE APP MEMORY " + snapshot.appPssMb + " MB"
                + "\nRECOMMENDED TIER       " + snapshot.recommendedTier
                + "\nGRAPHICS PROFILE      " + PrimeGamePerformanceProfile.selectedLabel(activity)
                + (snapshot.lowMemory ? "\nANDROID LOW-MEMORY SIGNAL IS ACTIVE" : "");
    }

    private void addPrimeCoreRuntimeUnit(String area) {
        PrimeCoreRuntimeUnit.Snapshot initial = PrimeCoreRuntimeUnit.inspect(activity);
        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(VERTICAL);
        panel.setPadding(dp(15),dp(14),dp(15),dp(14));
        panel.setBackground(gradient(0xFF071D31,0xFF14524F,17,0x99D8B675));
        panel.setElevation(dp(3));

        TextView kicker = new TextView(activity);
        kicker.setText("PRIME CORE  ·  " + area + " RESOURCE UNIT");
        kicker.setTextColor(0xFF8FE1D1);
        kicker.setTextSize(8);
        kicker.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        kicker.setLetterSpacing(.12f);
        panel.addView(kicker);

        TextView title = new TextView(activity);
        title.setText("Runtime Pulse & Device Memory");
        title.setTextColor(Color.WHITE);
        title.setTextSize(17);
        title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(-1,-2);
        titleLp.topMargin=dp(5);
        panel.addView(title,titleLp);

        TextView metrics = new TextView(activity);
        metrics.setText(primeCoreMetricText(initial));
        metrics.setTextColor(0xFFE1EDF0);
        metrics.setTextSize(10);
        metrics.setLineSpacing(dp(5),1f);
        metrics.setTypeface(Typeface.MONOSPACE,Typeface.NORMAL);
        LinearLayout.LayoutParams metricsLp = new LinearLayout.LayoutParams(-1,-2);
        metricsLp.topMargin=dp(11);
        panel.addView(metrics,metricsLp);

        TextView memoryNote = new TextView(activity);
        memoryNote.setText("CORE MEMORY VAULT  ·  " + initial.scanCount
                + " device-local diagnostic snapshots saved. Only resource metrics and the recommended tier are remembered.");
        memoryNote.setTextColor(0xFFB8D0D3);
        memoryNote.setTextSize(9);
        memoryNote.setLineSpacing(dp(2),1f);
        LinearLayout.LayoutParams noteLp = new LinearLayout.LayoutParams(-1,-2);
        noteLp.topMargin=dp(9);
        panel.addView(memoryNote,noteLp);

        Button refresh = actionButton("↻  REFRESH CPU & MEMORY");
        LinearLayout.LayoutParams buttonLp = new LinearLayout.LayoutParams(-1,dp(43));
        buttonLp.topMargin=dp(10);
        panel.addView(refresh,buttonLp);
        refresh.setOnClickListener(v -> {
            refresh.setEnabled(false);
            refresh.setText("CHECKING DEVICE RESOURCES…");
            PrimeCoreRuntimeUnit.Snapshot updated = PrimeCoreRuntimeUnit.inspect(activity);
            metrics.setText(primeCoreMetricText(updated));
            memoryNote.setText("CORE MEMORY VAULT  ·  " + updated.scanCount
                    + " device-local diagnostic snapshots saved. No customer, invoice, payment or employee records are read.");
            refresh.setText("↻  REFRESH CPU & MEMORY");
            refresh.setEnabled(true);
        });

        TextView foot = new TextView(activity);
        foot.setText("Device-only measurements · no server CPU claim · no root access · no business-data collection.");
        foot.setTextColor(0xFF91ADB5);
        foot.setTextSize(8);
        LinearLayout.LayoutParams footLp = new LinearLayout.LayoutParams(-1,-2);
        footLp.topMargin=dp(8);
        panel.addView(foot,footLp);

        LinearLayout.LayoutParams panelLp = new LinearLayout.LayoutParams(-1,-2);
        panelLp.topMargin=dp(11);
        panelLp.bottomMargin=dp(12);
        body.addView(panel,panelLp);
    }

private String privateMediaSize(long bytes) {
        long safe=Math.max(0L,bytes);
        if(safe<1024L)return safe+" B";
        if(safe<1024L*1024L)return String.format(Locale.ROOT,"%.1f KB",safe/1024d);
        return String.format(Locale.ROOT,"%.2f MB",safe/(1024d*1024d));
    }

    private void addMessengerStorageManager() {
        cardTitle("Smart storage & Messenger media");
        PrimeNativeChatMedia.CacheStats initial=PrimeNativeChatMedia.getTemporaryPreviewCacheStats(activity);
        TextView usage=new TextView(activity);
        usage.setTextColor(MUTED);
        usage.setTextSize(10);
        usage.setLineSpacing(dp(3),1f);
        usage.setPadding(dp(12),dp(11),dp(12),dp(11));
        usage.setBackground(round(0xFFF0F7F5,12));
        usage.setText("PRIVATE CHAT CACHE  ·  "+privateMediaSize(initial.bytes)+"  ·  "+initial.files+" temporary file(s)"
                +"\nVoice notes are removed after playback or when Remove copy is tapped. Image/PDF previews are removed when closed.");
        body.addView(usage,new LinearLayout.LayoutParams(-1,-2));

        TextView privacyNote=new TextView(activity);
        privacyNote.setText("These temporary copies stay inside PRIME TRADE's private app storage. They are not saved to Gallery or public Downloads. This manager never clears saved messages on the server, encrypted business records, invoices, payments or pending sync entries.");
        privacyNote.setTextColor(MUTED);
        privacyNote.setTextSize(9);
        privacyNote.setLineSpacing(dp(2),1f);
        LinearLayout.LayoutParams privacyLp=new LinearLayout.LayoutParams(-1,-2);
        privacyLp.topMargin=dp(7);
        body.addView(privacyNote,privacyLp);

        Button refresh=actionButton("↻  Refresh temporary storage");
        LinearLayout.LayoutParams refreshLp=new LinearLayout.LayoutParams(-1,dp(43));
        refreshLp.topMargin=dp(9);
        body.addView(refresh,refreshLp);
        refresh.setOnClickListener(v->{
            PrimeNativeChatMedia.CacheStats stats=PrimeNativeChatMedia.getTemporaryPreviewCacheStats(activity);
            usage.setText("PRIVATE CHAT CACHE  ·  "+privateMediaSize(stats.bytes)+"  ·  "+stats.files+" temporary file(s)"
                    +"\nVoice notes are removed after playback or when Remove copy is tapped. Image/PDF previews are removed when closed.");
            Toast.makeText(activity,"Temporary Messenger storage refreshed.",Toast.LENGTH_SHORT).show();
        });

        Button clear=primaryButton("Clear temporary chat previews");
        LinearLayout.LayoutParams clearLp=new LinearLayout.LayoutParams(-1,dp(44));
        clearLp.topMargin=dp(7);
        body.addView(clear,clearLp);
        clear.setOnClickListener(v->new AlertDialog.Builder(activity)
                .setTitle("Clear temporary Messenger files?")
                .setMessage("This stops any voice note currently playing and removes only temporary voice / attachment preview copies from PRIME TRADE's private cache. Saved chat messages remain on the server. Encrypted business records, invoices, payments and the offline sync queue are not touched.")
                .setNegativeButton("Keep files",null)
                .setPositiveButton("Clear temporary files",(dialog,which)->{
                    clear.setEnabled(false);
                    clear.setText("CLEARING TEMPORARY FILES…");
                    PrimeNativeChatMedia.clearTemporaryPreviewCache(activity,(freedBytes,removedFiles)->{
                        PrimeNativeChatMedia.CacheStats stats=PrimeNativeChatMedia.getTemporaryPreviewCacheStats(activity);
                        usage.setText("PRIVATE CHAT CACHE  ·  "+privateMediaSize(stats.bytes)+"  ·  "+stats.files+" temporary file(s)"
                                +"\nCleanup removed "+removedFiles+" file(s) and reclaimed "+privateMediaSize(freedBytes)+".");
                        clear.setEnabled(true);
                        clear.setText("Clear temporary chat previews");
                        Toast.makeText(activity,"Temporary Messenger copies cleared. Saved chats and business records are unchanged.",Toast.LENGTH_LONG).show();
                    });
                }).show());
    }

    private String formatResourceBytes(long bytes) {
        if (bytes < 0) return "Not available";
        if (bytes >= 1024L * 1024L) return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0));
        if (bytes >= 1024L) return String.format(Locale.US, "%.1f KB", bytes / 1024.0);
        return bytes + " bytes";
    }

    private void addNativeResourceGuardian() {
        cardTitle("Resource & Recovery Guard");

        int queueTotal = store.pendingCount();
        int failed = store.failedCount();
        int pending = queueTotal >= 0 && failed >= 0 ? Math.max(0, queueTotal - failed) : -1;
        int cached = store.cacheCount();
        int localRows = store.localRowCount();
        int integrityIssues = store.integrityIssueCount();
        String integrityWarning = store.integrityWarning();

        java.io.File database = activity.getDatabasePath("prime_trade_offline.db");
        long databaseBytes = 0L;
        for (String suffix : new String[]{"", "-wal", "-shm"}) {
            java.io.File part = new java.io.File(database.getAbsolutePath() + suffix);
            if (part.isFile()) databaseBytes += Math.max(0L, part.length());
        }

        addListRow("Local encrypted database",
                formatResourceBytes(databaseBytes) + " across the SQLite database and active WAL/SHM files. This is a device-local measurement; it is not uploaded.",
                database.exists() ? "ON THIS DEVICE" : "NOT CREATED");
        addListRow("Encrypted API cache",
                cached < 0 ? "The cache index could not be read. Do not clear app storage." :
                        cached + " cached API snapshot(s). Payload columns remain protected by the existing Android Keystore encryption layer.",
                cached < 0 ? "CHECK NEEDED" : "ENCRYPTED CACHE");
        addListRow("Local optimistic rows",
                localRows < 0 ? "The local row index could not be read. Original encrypted rows have not been removed." :
                        localRows + " locally saved row(s) awaiting their normal server mapping / acknowledgement.",
                localRows < 0 ? "CHECK NEEDED" : "DEVICE ONLY");
        addListRow("Offline outbox",
                queueTotal < 0 || failed < 0
                        ? "The outbox count could not be verified. Do not uninstall or clear app data."
                        : pending + " waiting entry/entries · " + failed + " failed or quarantined. Existing queue semantics are unchanged.",
                queueTotal < 0 || failed < 0 ? "CHECK NEEDED" : (failed > 0 ? "REVIEW REQUIRED" : (pending > 0 ? "WAITING FOR SERVER" : "CLEAR")));
        addListRow("Last successful data refresh",
                store.latestSyncLabel() + ". The date is taken from the existing local cache metadata.",
                "LOCAL SYNC HISTORY");
        addListRow("Offline data integrity",
                integrityWarning == null
                        ? (integrityIssues == 0 ? "No local integrity exception is recorded. A full SQLite quick-check can be run below." :
                            integrityIssues + " integrity warning(s) are recorded for Owner / support review.")
                        : integrityWarning,
                integrityIssues < 0 ? "NOT VERIFIED" : (integrityIssues == 0 ? "NO RECORDED ISSUES" : "REVIEW REQUIRED"));
        addListRow("Encryption at rest",
                "Offline cache, queued business payloads and local rows use AES-GCM through the existing non-exportable Android Keystore key. This panel never reads or exports that key.",
                "ANDROID KEYSTORE");
        addListRow("Telemetry & privacy",
                "These counters stay on this phone. No customer names, invoices, payment values, message bodies, session tokens, device IDs or GPS data are sent by this panel.",
                "LOCAL ONLY");

        Button check = primaryButton("◈  Run local integrity & resource check");
        check.setOnClickListener(v -> {
            check.setEnabled(false);
            Toast.makeText(activity, "Checking local SQLite integrity in the background…", Toast.LENGTH_SHORT).show();
            Thread worker = new Thread(() -> {
                boolean healthy = store.verifyDatabaseIntegrity();
                int afterIssues = store.integrityIssueCount();
                String message = healthy
                        ? "Local SQLite quick-check passed. No business records or pending mutations were changed."
                        : "Local integrity check needs review. Keep this app installed; encrypted records were not automatically reset.";
                if (afterIssues > 0) message += " Recorded integrity warning(s): " + afterIssues + ".";
                final String resultMessage = message;
                new Handler(Looper.getMainLooper()).post(() -> {
                    Toast.makeText(activity, resultMessage, Toast.LENGTH_LONG).show();
                    render("settings");
                });
            }, "pt-resource-integrity-check");
            worker.setDaemon(true);
            worker.start();
        });
        body.addView(check);
    }

    private void runLocalIntegrityResourceCheck(Button trigger) {
        if(trigger!=null){trigger.setEnabled(false);trigger.setText("Checking local database…");}
        Thread worker=new Thread(()->{
            boolean healthy=false;
            int cache=-1,localRows=-1,pending=-1,failed=-1,issues=-1;
            long bytes=0L;
            String failure=null;
            try {
                healthy=store.verifyDatabaseIntegrity();
                cache=store.cacheCount();
                localRows=store.localRowCount();
                pending=store.pendingCount();
                failed=store.failedCount();
                issues=store.integrityIssueCount();
                File database=activity.getDatabasePath("prime_trade_offline.db");
                if(database.isFile())bytes+=database.length();
                File wal=new File(database.getPath()+"-wal");
                File shm=new File(database.getPath()+"-shm");
                if(wal.isFile())bytes+=wal.length();
                if(shm.isFile())bytes+=shm.length();
            } catch(Exception error) {
                failure=error.getMessage()==null?"The local check could not be completed.":error.getMessage();
            }
            final boolean databaseHealthy=healthy;
            final int cacheCount=cache,localRowCount=localRows,pendingCount=pending,failedCount=failed,issueCount=issues;
            final long databaseBytes=bytes;
            final String errorText=failure;
            activity.runOnUiThread(()->{
                if(trigger!=null){trigger.setEnabled(true);trigger.setText("Run local integrity & resource check");}
                String size=databaseBytes>=1024L*1024L
                        ?String.format(Locale.US,"%.2f MB",databaseBytes/(1024d*1024d))
                        :String.format(Locale.US,"%.1f KB",databaseBytes/1024d);
                String status=errorText!=null?"CHECK NEEDS ATTENTION":databaseHealthy?"SQLITE INTEGRITY · PASS":"SQLITE INTEGRITY · FAILED";
                String message=status
                        +"\nLocal database footprint: "+size
                        +"\nEncrypted API cache entries: "+cacheCount
                        +"\nLocal optimistic rows: "+localRowCount
                        +"\nPending offline mutations: "+pendingCount
                        +"\nFailed / quarantined mutations: "+failedCount
                        +"\nRecorded integrity warnings: "+issueCount
                        +"\n\n"+(errorText!=null?errorText:
                            databaseHealthy&&failedCount==0&&issueCount==0
                                ?"No local integrity or sync-queue issue was detected."
                                :"Review the recorded warnings and pending queue before signing out or changing devices.")
                        +"\n\nPRIME TRADE does not automatically clear this database. Do not clear app storage or uninstall to resolve an integrity warning.";
                new AlertDialog.Builder(activity)
                        .setTitle("Local integrity & resource check")
                        .setMessage(message)
                        .setPositiveButton("Close",null)
                        .show();
            });
        },"pt-local-integrity-check");
        worker.start();
    }

    private void renderSettings() {
        heading("My PRIME TRADE app","Security, privacy, offline storage and device protection.");
        addNativeSecurityCommandPanel();
        addNativeResourceGuardian();
        addPrimeCoreRuntimeUnit("SETTINGS");
        addMessengerStorageManager();
        cardTitle("Ultra Pro appearance & interaction");
        addPremiumToggle("Compact workspace","Tighter spacing and denser cards across the native app. Display only; records and calculations are unchanged.","compact_ui",false);
        addPremiumToggle("Reduced motion","Use calmer screen transitions and remove decorative entrance movement.","reduced_motion",false);
        addPremiumToggle("Haptic touch feedback","Enable or disable tactile feedback for supported buttons and Prime Snake events.","haptics_enabled",true);
        addListRow("Adaptive Game Zone graphics",
                PrimeGamePerformanceProfile.label(activity) + " · Automatically selected for this phone.",
                "DEVICE OPTIMIZED");

        cardTitle("Automatic app updates");
        addListRow("Installed app version",appVersionLabel(),"THIS PHONE");
        addListRow("Update service",appUpdateStatus,appUpdateMandatory?"MANDATORY UPDATE":(appUpdateAvailable?"DOWNLOAD AVAILABLE":"LIVE RELEASE CHECK"));
        if(!latestAppVersion.isEmpty())addListRow("Latest published version",latestAppVersion,"GITHUB SIGNED RELEASE");
        if(!appUpdateNotes.isEmpty())addListRow("Release notes",appUpdateNotes,"LATEST RELEASE");
        addListRow("One-tap update","Check & download runs the live release check and starts the APK download automatically when a newer signed version is published.","OFFICIAL SIGNED RELEASES");
        Button checkUpdates=actionButton("↻  Check & download latest update");
        checkUpdates.setOnClickListener(v->{if(checkAppUpdateAction!=null)checkAppUpdateAction.run();});
        body.addView(checkUpdates);
        if(appUpdateAvailable){
            Button installUpdate=primaryButton("Retry download "+latestAppVersion);
            installUpdate.setOnClickListener(v->{if(installAppUpdateAction!=null)installAppUpdateAction.run();});
            body.addView(installUpdate);
        }


        cardTitle("Global language & regional preferences");
        SharedPreferences globalPrefs=activity.getSharedPreferences("pt_global_preferences",Context.MODE_PRIVATE);
        String[] languageLabels={"English (LTR)","Urdu / اردو (RTL)","Arabic / العربية (RTL)","Punjabi (LTR)"};
        String[] languageCodes={"en","ur","ar","pa"};
        String currentLanguage=globalPrefs.getString("language","en");
        int languageIndex=0;
        for(int i=0;i<languageCodes.length;i++)if(languageCodes[i].equals(currentLanguage))languageIndex=i;
        addListRow("Interface language & layout",
                "Choose the preferred writing direction for this phone. The saved preference is device-local; verified full translations for every module are still being rolled out.",
                languageLabels[languageIndex]);
        Spinner languageSpinner=new Spinner(activity);
        ArrayAdapter<String> languageAdapter=new ArrayAdapter<>(activity,android.R.layout.simple_spinner_item,languageLabels);
        languageAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        languageSpinner.setAdapter(languageAdapter);
        languageSpinner.setSelection(languageIndex);
        LinearLayout.LayoutParams languageLp=new LinearLayout.LayoutParams(-1,dp(48));
        languageLp.bottomMargin=dp(8);
        body.addView(languageSpinner,languageLp);

        String[] timeZones={"Asia/Karachi","Asia/Dubai","Asia/Riyadh","Europe/London","Europe/Berlin","America/New_York","Asia/Singapore","Asia/Tokyo","Australia/Sydney","UTC"};
        String currentZone=globalPrefs.getString("time_zone","Asia/Karachi");
        int zoneIndex=0;
        for(int i=0;i<timeZones.length;i++)if(timeZones[i].equals(currentZone))zoneIndex=i;
        addListRow("Preferred display time zone",
                "Saved on this phone for the regional display profile. Financial posting dates, due-date rules and the Official business calendar continue to use Asia/Karachi.",
                currentZone);
        Spinner zoneSpinner=new Spinner(activity);
        ArrayAdapter<String> zoneAdapter=new ArrayAdapter<>(activity,android.R.layout.simple_spinner_item,timeZones);
        zoneAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        zoneSpinner.setAdapter(zoneAdapter);
        zoneSpinner.setSelection(zoneIndex);
        LinearLayout.LayoutParams zoneLp=new LinearLayout.LayoutParams(-1,dp(48));
        zoneLp.bottomMargin=dp(8);
        body.addView(zoneSpinner,zoneLp);

        addListRow("Official accounting currency",
                "PKR is the active workspace ledger currency. Multi-currency invoices and exchange-rate conversion must be enabled in Official before this can change.",
                "PKR · LOCKED TO OFFICIAL");
        Button saveGlobal=primaryButton("Save language & regional preferences");
        saveGlobal.setOnClickListener(v->{
            String selectedLanguage=languageCodes[Math.max(0,Math.min(languageCodes.length-1,languageSpinner.getSelectedItemPosition()))];
            String selectedZone=timeZones[Math.max(0,Math.min(timeZones.length-1,zoneSpinner.getSelectedItemPosition()))];
            globalPrefs.edit().putString("language",selectedLanguage).putString("time_zone",selectedZone).apply();
            applyPreferredDirection();
            Toast.makeText(activity,"Regional preferences saved on this phone.",Toast.LENGTH_LONG).show();
            render("settings");
        });
        body.addView(saveGlobal);

        int integrityCount=store.integrityIssueCount();
        addListRow("Local data integrity",
                integrityCount==0
                        ?"No local encryption or cache-integrity exceptions have been recorded by this app."
                        :"The app recorded "+integrityCount+" integrity warning(s). Affected encrypted records are retained and excluded from sync until recovery.",
                integrityCount==0?"NO RECORDED ISSUES":"REVIEW REQUIRED");
        Button integrityAction=primaryButton("Run local integrity & resource check");
        integrityAction.setOnClickListener(v->runLocalIntegrityResourceCheck(integrityAction));
        body.addView(integrityAction);
        TextView integrityNote=new TextView(activity);
        integrityNote.setText("Runs SQLite quick_check and checks encrypted cache, local rows and pending sync counts. It never deletes or rewrites business records.");
        integrityNote.setTextColor(MUTED);integrityNote.setTextSize(9);integrityNote.setLineSpacing(dp(2),1f);
        LinearLayout.LayoutParams integrityNoteLp=new LinearLayout.LayoutParams(-1,-2);
        integrityNoteLp.topMargin=dp(5);integrityNoteLp.bottomMargin=dp(8);body.addView(integrityNote,integrityNoteLp);
        addListRow("Automatic sync & outbox",
                "Pending business entries stay in the encrypted local outbox. A record is removed from that queue only after a valid server acknowledgement. Corrupt entries are quarantined, not auto-retried.",
                store.pendingCount()+" pending · "+store.failedCount()+" needing attention");
        addListRow("Encrypted credentials",
                "Sign-in session data is encrypted with AES-GCM using a non-exportable Android Keystore key. Android device lock / biometric verification protects app access.",
                "ANDROID KEYSTORE");
        addListRow("Encrypted offline records",
                "Cached business payloads, pending invoice/payment bodies, local rows and sync error details are encrypted with AES-256-GCM. The SQLite database keeps only operational metadata outside those encrypted payload columns.",
                "AES-256-GCM");
        addListRow("Network protection",
                "Official API calls require the exact PRIME TRADE HTTPS host, system-trusted TLS certificates and validated internet. Redirects are blocked so session headers cannot be forwarded to another host. Cleartext HTTP and mixed content are blocked.",
                "HTTPS ONLY");
        addListRow("Authentication bridge",
                "The visible login is native Android. The hidden WebView is limited to the exact Official authentication page, main-frame origin-checked messages, no file/content access, no geolocation and Safe Browsing where Android supports it.",
                "ORIGIN RESTRICTED");
        addListRow("Screen & app switching",
                "The app uses Android's secure-window flag to block screenshots / screen recording and re-locks after the app has remained in the background for 15 seconds.",
                "SCREEN PROTECTED");

        cardTitle("Device protection & privacy");
        addListRow("Google Play Protect",
                "Keep Google Play Protect enabled. It checks installed apps for harmful behaviour. PRIME TRADE does not claim to scan or remove malware from other apps on your phone.",
                "");
        addListRow("App permissions",
                "Update checks use internet and network status. The update button opens the official PRIME TRADE GitHub release page in your browser; Android handles the user-confirmed install. PRIME TRADE does not request package-install permission. Approximate location is optional and requested only after you choose a location-aware action. No precise/background GPS, camera, contacts, SMS, phone, microphone, overlay or all-files access is requested.",
                "MINIMAL PERMISSIONS");
        addListRow("Backup & recovery",
                "Android cloud backup and device transfer are disabled for this app so the private local cache / outbox is not copied into consumer backups. Official server backups remain the recovery source for records already synced.",
                "DEVICE BACKUP OFF");
        addListRow("Updates & vulnerability checks",
                "Builds run static mobile analysis, Android lint, unit / emulator tests, dependency and secret scans, malware-signature scanning, APK signature and package checks. Keep Android System WebView and PRIME TRADE updated.",
                "AUTOMATED CI CHECKS");

        cardTitle("App information & diagnostics");
        addListRow("Installed app version",appVersionLabel(),"CURRENT INSTALLATION");
        addListRow("Android device",
                Build.MANUFACTURER+" "+Build.MODEL+" · Android "+Build.VERSION.RELEASE+" (API "+Build.VERSION.SDK_INT+")",
                "DEVICE DETAILS");
        addListRow("Safe support diagnostics",
                "A user-initiated report includes version/device, connection state, last sync label and local queue health. It excludes customer records, invoices, payment details, passwords, cookies and authentication tokens.",
                "PRIVATE BY DESIGN");
        Button smartCheck=primaryButton("◈  Run smart device checks");
        smartCheck.setOnClickListener(v->runSmartDeviceChecks());
        body.addView(smartCheck);
        TextView smartCheckNote=new TextView(activity);
        smartCheckNote.setText("Local database, encryption, app lock, APK signature, offline outbox and Official API are checked without opening or changing customer records.");
        smartCheckNote.setTextColor(MUTED);smartCheckNote.setTextSize(9);smartCheckNote.setLineSpacing(dp(2),1f);
        LinearLayout.LayoutParams smartNoteLp=new LinearLayout.LayoutParams(-1,-2);
        smartNoteLp.topMargin=dp(5);smartNoteLp.bottomMargin=dp(8);body.addView(smartCheckNote,smartNoteLp);
        Button diagnostics=primaryButton("Share safe diagnostics");
        diagnostics.setOnClickListener(v->shareDiagnosticSummary());
        body.addView(diagnostics);

        Button security=actionButton("Open Android security settings");
        security.setOnClickListener(v->{
            try {
                activity.startActivity(new Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS));
            } catch (Exception error) {
                Toast.makeText(activity,"Open Android Settings > Security & privacy > Google Play Protect.",Toast.LENGTH_LONG).show();
            }
        });
        body.addView(security);
        Button online=primaryButton("Open secure native sign-in");
        online.setOnClickListener(v->onlineAction.run());body.addView(online);
        Button signOut=actionButton("Sign out on this phone");
        signOut.setOnClickListener(v->signOutAction.run());body.addView(signOut);
    }

    private void addNativeSecurityCommandPanel() {
        android.app.KeyguardManager keyguard =
                (android.app.KeyguardManager)activity.getSystemService(Context.KEYGUARD_SERVICE);
        boolean deviceLockReady=keyguard!=null&&keyguard.isDeviceSecure();
        boolean biometricReady=androidx.biometric.BiometricManager.from(activity).canAuthenticate(
                androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK)
                ==androidx.biometric.BiometricManager.BIOMETRIC_SUCCESS;
        String lockStatus=biometricReady?"BIOMETRIC READY":deviceLockReady?"DEVICE PIN READY":"SET DEVICE LOCK";

        LinearLayout panel=new LinearLayout(activity);
        panel.setOrientation(VERTICAL);
        panel.setPadding(dp(15),dp(15),dp(15),dp(14));
        panel.setBackground(gradient(0xFF09263B,0xFF155957,19,0x99D8B675));
        panel.setElevation(dp(5));

        LinearLayout hero=new LinearLayout(activity);
        hero.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout emblem=new FrameLayout(activity);
        GradientDrawable emblemBg=new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,new int[]{0xFF3B918A,0xFF163E56});
        emblemBg.setCornerRadius(dp(20));
        emblemBg.setStroke(dp(1),0x99E6CB91);
        emblem.setBackground(emblemBg);
        TextView shield=new TextView(activity);
        shield.setText("⬡");
        shield.setTextColor(0xFFFFE2A9);
        shield.setTextSize(43);
        shield.setGravity(Gravity.CENTER);
        shield.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        emblem.addView(shield,new FrameLayout.LayoutParams(-1,-1));
        TextView verified=new TextView(activity);
        verified.setText("✓");
        verified.setGravity(Gravity.CENTER);
        verified.setTextColor(Color.WHITE);
        verified.setTextSize(10);
        verified.setBackground(round(0xFF2D9B72,12));
        FrameLayout.LayoutParams verifiedLp=new FrameLayout.LayoutParams(dp(21),dp(21),Gravity.RIGHT|Gravity.BOTTOM);
        verifiedLp.rightMargin=dp(1);verifiedLp.bottomMargin=dp(1);
        emblem.addView(verified,verifiedLp);
        hero.addView(emblem,new LinearLayout.LayoutParams(dp(62),dp(62)));

        LinearLayout headingCopy=new LinearLayout(activity);
        headingCopy.setOrientation(VERTICAL);
        headingCopy.setPadding(dp(12),0,0,0);
        TextView kicker=new TextView(activity);
        kicker.setText("PRIME TRADE · PROTECTION CENTER");
        kicker.setTextColor(0xFFE7CC98);
        kicker.setTextSize(8);
        kicker.setLetterSpacing(.12f);
        kicker.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        headingCopy.addView(kicker);
        TextView title=new TextView(activity);
        title.setText("Your device security");
        title.setTextColor(Color.WHITE);
        title.setTextSize(15);
        title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        LinearLayout.LayoutParams titleLp=new LinearLayout.LayoutParams(-1,-2);
        titleLp.topMargin=dp(5);
        headingCopy.addView(title,titleLp);
        TextView subtitle=new TextView(activity);
        subtitle.setText("Protected mobile workspace · local and network safeguards");
        subtitle.setTextColor(0xFFD5E4DF);
        subtitle.setTextSize(9);
        subtitle.setLineSpacing(dp(2),1f);
        LinearLayout.LayoutParams subtitleLp=new LinearLayout.LayoutParams(-1,-2);
        subtitleLp.topMargin=dp(4);
        headingCopy.addView(subtitle,subtitleLp);
        hero.addView(headingCopy,new LinearLayout.LayoutParams(0,-2,1));
        panel.addView(hero);

        LinearLayout firstRow=new LinearLayout(activity);
        firstRow.setGravity(Gravity.CENTER_VERTICAL);
        firstRow.setPadding(0,dp(13),0,0);
        addNativeSecurityTile(firstRow,"⌑","ANDROID KEYSTORE",
                "Sign-in credentials use a non-exportable Android Keystore key.","PROTECTED");
        addNativeSecurityTile(firstRow,"▦","AES-256-GCM",
                "Offline records and pending entries stay encrypted on this phone.","ENCRYPTED");
        panel.addView(firstRow);

        LinearLayout secondRow=new LinearLayout(activity);
        secondRow.setGravity(Gravity.CENTER_VERTICAL);
        secondRow.setPadding(0,dp(8),0,0);
        addNativeSecurityTile(secondRow,"⇄","HTTPS ONLY",
                "Official API calls use the trusted PRIME TRADE host and TLS.","TLS");
        addNativeSecurityTile(secondRow,"▣","SCREEN SHIELD",
                "Secure-window screenshots are blocked; the app relocks after 15 seconds away.",lockStatus);
        panel.addView(secondRow);

        TextView note=new TextView(activity);
        note.setText("Location remains optional. PRIME TRADE does not scan other apps, messages or personal files.");
        note.setTextColor(0xFFD4E3DC);
        note.setTextSize(8);
        note.setLineSpacing(dp(2),1f);
        LinearLayout.LayoutParams noteLp=new LinearLayout.LayoutParams(-1,-2);
        noteLp.topMargin=dp(11);
        panel.addView(note,noteLp);

        LinearLayout.LayoutParams panelLp=new LinearLayout.LayoutParams(-1,-2);
        panelLp.bottomMargin=dp(13);
        body.addView(panel,panelLp);
    }

    private void addNativeSecurityTile(LinearLayout row,String icon,String label,String detail,String state) {
        LinearLayout tile=new LinearLayout(activity);
        tile.setOrientation(VERTICAL);
        tile.setPadding(dp(10),dp(10),dp(9),dp(10));
        GradientDrawable tileBg=round(0x1FFFFFFF,13);
        tileBg.setStroke(dp(1),0x44E6D5B5);
        tile.setBackground(tileBg);
        TextView symbol=new TextView(activity);
        symbol.setText(icon);
        symbol.setTextColor(0xFFF1D69E);
        symbol.setTextSize(20);
        symbol.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        tile.addView(symbol);
        TextView name=new TextView(activity);
        name.setText(label);
        name.setTextColor(0xFFFFF0CE);
        name.setTextSize(8);
        name.setLetterSpacing(.04f);
        name.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        LinearLayout.LayoutParams nameLp=new LinearLayout.LayoutParams(-1,-2);
        nameLp.topMargin=dp(4);
        tile.addView(name,nameLp);
        TextView description=new TextView(activity);
        description.setText(detail);
        description.setTextColor(0xFFD1E0DB);
        description.setTextSize(8);
        description.setLineSpacing(dp(2),1f);
        LinearLayout.LayoutParams descriptionLp=new LinearLayout.LayoutParams(-1,dp(44));
        descriptionLp.topMargin=dp(4);
        tile.addView(description,descriptionLp);
        TextView badge=new TextView(activity);
        badge.setText(state);
        badge.setTextColor(0xFFBCEFD2);
        badge.setTextSize(7);
        badge.setLetterSpacing(.08f);
        badge.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        LinearLayout.LayoutParams badgeLp=new LinearLayout.LayoutParams(-1,-2);
        badgeLp.topMargin=dp(6);
        tile.addView(badge,badgeLp);
        LinearLayout.LayoutParams tileLp=new LinearLayout.LayoutParams(0,-2,1);
        tileLp.leftMargin=dp(4);tileLp.rightMargin=dp(4);
        row.addView(tile,tileLp);
    }

    private String appVersionLabel() {
        try {
            PackageInfo info=activity.getPackageManager().getPackageInfo(activity.getPackageName(),0);
            String version=info.versionName==null?"Unknown":info.versionName;
            long build=Build.VERSION.SDK_INT>=28?info.getLongVersionCode():info.versionCode;
            return version+" · build "+build;
        } catch(Exception ignored) {
            return "Version information unavailable";
        }
    }

    private void runSmartDeviceChecks() {
        boolean databaseOk=store.verifyDatabaseIntegrity();
        int pending=store.pendingCount(),failed=store.failedCount(),integrity=store.integrityIssueCount();
        boolean cipherOk=false;
        try {
            String proof="PRIME-TRADE-LOCAL-SELF-TEST";
            String encrypted=LocalDataCipher.encrypt(proof);
            cipherOk=LocalDataCipher.isEncrypted(encrypted)&&proof.equals(LocalDataCipher.decrypt(encrypted));
        } catch(Exception ignored) { cipherOk=false; }
        boolean authVaultOk=AuthVault.hasCredentials(activity);
        boolean secureWindow=(activity.getWindow().getAttributes().flags
                & android.view.WindowManager.LayoutParams.FLAG_SECURE)!=0;
        boolean apkSigned=false;
        String signingDetail="Not verified";
        try {
            PackageInfo info;
            if(Build.VERSION.SDK_INT>=28){
                info=activity.getPackageManager().getPackageInfo(activity.getPackageName(),
                        android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES);
                apkSigned=info.signingInfo!=null&&info.signingInfo.getApkContentsSigners()!=null
                        &&info.signingInfo.getApkContentsSigners().length>0;
            }else{
                info=activity.getPackageManager().getPackageInfo(activity.getPackageName(),
                        android.content.pm.PackageManager.GET_SIGNATURES);
                apkSigned=info.signatures!=null&&info.signatures.length>0;
            }
            signingDetail=apkSigned?"Android package has a valid signing certificate.":"No package signer was returned.";
        }catch(Exception error){signingDetail="Package signing details unavailable: "+error.getMessage();}
        String queueState=pending<0||failed<0?"UNVERIFIED":failed>0?failed+" NEED REVIEW":pending>0?pending+" WAITING":"CLEAR";
        StringBuilder report=new StringBuilder();
        report.append("PRIME TRADE · SMART DEVICE CHECK\n\n");
        report.append("App: ").append(appVersionLabel()).append("\n");
        report.append("Device: ").append(Build.MANUFACTURER).append(" ").append(Build.MODEL)
                .append(" · Android ").append(Build.VERSION.RELEASE).append("\n\n");
        report.append(databaseOk?"PASS":"REVIEW").append(" · SQLite quick_check\n");
        report.append(cipherOk?"PASS":"ACTION REQUIRED").append(" · AES-256-GCM / Android Keystore round-trip\n");
        report.append(authVaultOk?"PASS":"INFO").append(" · Encrypted sign-in vault ")
                .append(authVaultOk?"has saved credentials":"has no saved session").append("\n");
        report.append(secureWindow?"PASS":"ACTION REQUIRED").append(" · Screenshot / screen-recording protection\n");
        report.append(apkSigned?"PASS":"ACTION REQUIRED").append(" · APK package signature · ").append(signingDetail).append("\n");
        report.append(androidOnline()?"PASS":"REVIEW").append(" · Validated internet connectivity\n");
        report.append("INFO · Local outbox: ").append(queueState).append("\n");
        report.append("INFO · Pending: ").append(pending<0?"Unknown":pending)
                .append(" · Failed/quarantined: ").append(failed<0?"Unknown":failed)
                .append(" · Integrity warnings: ").append(integrity<0?"Unknown":integrity).append("\n");
        report.append("INFO · Last successful refresh: ").append(store.latestSyncLabel()).append("\n");
        report.append("\nPrivacy: no customer names, invoice numbers, amounts, payment slips, passwords or session tokens are included.");
        if(!androidOnline()||remoteAction==null){
            report.append("\n\nOfficial API checks skipped: connect to the internet to verify the shared workspace settings.");
            showSmartDeviceCheckDialog(report.toString());
            return;
        }
        try{
            remoteAction.request("/api/workspace-settings","GET",null,(settings,error)->{
                if(error!=null&&!error.isEmpty()||settings==null){
                    report.append("\n").append("REVIEW · Official workspace settings API: ")
                            .append(error==null||error.isEmpty()?"No response":error);
                    showSmartDeviceCheckDialog(report.toString());
                    return;
                }
                JSONObject values=settings.optJSONObject("settings");
                if(values==null){
                    report.append("\nREVIEW · Workspace settings returned no settings object.");
                }else{
                    boolean taxEnabled=values.optBoolean("pos_tax_enabled",values.optBoolean("pus_tax_enabled",true));
                    double taxAmount=values.optDouble("pos_tax_amount",values.optDouble("pus_tax_amount",1.0));
                    boolean valid=Double.isFinite(taxAmount)&&taxAmount>=0&&taxAmount<=1000000;
                    report.append("\n").append(valid?"PASS":"REVIEW").append(" · Official workspace settings API");
                    report.append("\n").append(valid?"PASS":"ACTION REQUIRED").append(" · POS Tax: ")
                            .append(taxEnabled?"Enabled · PKR "+String.format(Locale.ROOT,"%.2f",taxAmount):"Disabled by Owner");
                }
                if(allowed("dashboard")||allowed("reports")){
                    remoteAction.request("/api/summary","GET",null,(summary,summaryError)->{
                        report.append("\n").append(summaryError==null&&summary!=null?"PASS":"REVIEW")
                                .append(" · Read-only Official summary API");
                        if(summaryError!=null&&!summaryError.isEmpty())report.append(": ").append(summaryError);
                        showSmartDeviceCheckDialog(report.toString());
                    });
                }else{
                    report.append("\nINFO · Summary API test skipped because Dashboard / Reports are not assigned to this account.");
                    showSmartDeviceCheckDialog(report.toString());
                }
            });
        }catch(Exception error){
            report.append("\nREVIEW · Official API test could not start: ").append(error.getMessage());
            showSmartDeviceCheckDialog(report.toString());
        }
    }

    private void showSmartDeviceCheckDialog(String report){
        activity.runOnUiThread(()->new AlertDialog.Builder(activity)
                .setTitle("PRIME TRADE · Smart device health")
                .setMessage(report)
                .setPositiveButton("Share safe report",(dialog,which)->shareDiagnosticSummary())
                .setNegativeButton("Close",null)
                .show());
    }

    private void shareDiagnosticSummary() {
        int pending=store.pendingCount();
        int failed=store.failedCount();
        int integrity=store.integrityIssueCount();
        String manufacturer=Build.MANUFACTURER==null?"Android":Build.MANUFACTURER;
        String model=Build.MODEL==null?"Unknown device":Build.MODEL;
        String queuePending=pending<0?"Unknown":String.valueOf(pending);
        String queueFailed=failed<0?"Unknown":String.valueOf(failed);
        String report="PRIME TRADE · Safe Android diagnostics\n"
                +"App version: "+appVersionLabel()+"\n"
                +"Android: "+Build.VERSION.RELEASE+" (API "+Build.VERSION.SDK_INT+")\n"
                +"Device: "+manufacturer+" "+model+"\n"
                +"Validated internet: "+(androidOnline()?"Available":"Not available")+"\n"
                +"Last sync: "+store.latestSyncLabel()+"\n"
                +"Pending local records: "+queuePending+"\n"
                +"Records needing attention: "+queueFailed+"\n"
                +"Local integrity warnings: "+integrity+"\n\n"
                +"Privacy: This report contains no customer data, invoices, payment details, passwords, session cookies or authentication tokens.";
        Intent share=new Intent(Intent.ACTION_SEND);
        share.setType("text/plain");
        share.putExtra(Intent.EXTRA_SUBJECT,"PRIME TRADE safe diagnostics");
        share.putExtra(Intent.EXTRA_TEXT,report);
        try {
            activity.startActivity(Intent.createChooser(share,"Share PRIME TRADE diagnostics"));
        } catch(Exception error) {
            Toast.makeText(activity,"The Android share sheet is unavailable on this device.",Toast.LENGTH_LONG).show();
        }
    }

    /** Save a report to Downloads without launching an Android share sheet. */
    private String saveFileToDownloads(File source,String displayName,String mimeType) throws Exception {
        if(source==null||!source.isFile()||source.length()<=0)throw new IllegalStateException("The report file is empty.");
        String safeName=(displayName==null?"prime_trade_export":displayName).replaceAll("[^A-Za-z0-9._-]","_");
        if(Build.VERSION.SDK_INT>=29){
            android.content.ContentResolver resolver=activity.getContentResolver();
            android.content.ContentValues values=new android.content.ContentValues();
            values.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME,safeName);
            values.put(android.provider.MediaStore.MediaColumns.MIME_TYPE,mimeType);
            values.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH,
                    android.os.Environment.DIRECTORY_DOWNLOADS+"/PRIME TRADE");
            values.put(android.provider.MediaStore.MediaColumns.IS_PENDING,1);
            Uri destination=resolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI,values);
            if(destination==null)throw new IllegalStateException("Android could not create a file in Downloads.");
            try{
                try(java.io.InputStream input=new java.io.FileInputStream(source);
                    java.io.OutputStream output=resolver.openOutputStream(destination,"w")){
                    if(output==null)throw new IllegalStateException("Android could not open the Downloads file.");
                    byte[] buffer=new byte[8192];int count;
                    while((count=input.read(buffer))!=-1)output.write(buffer,0,count);
                    output.flush();
                }
                android.content.ContentValues ready=new android.content.ContentValues();
                ready.put(android.provider.MediaStore.MediaColumns.IS_PENDING,0);
                resolver.update(destination,ready,null,null);
                return "Downloads/PRIME TRADE/"+safeName;
            }catch(Exception error){
                resolver.delete(destination,null,null);
                throw error;
            }
        }
        File external=activity.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS);
        if(external==null)throw new IllegalStateException("External app storage is not available on this device.");
        File directory=new File(external,"PRIME TRADE");
        if(!directory.exists()&&!directory.mkdirs())throw new IllegalStateException("Could not create the PRIME TRADE download folder.");
        File destination=new File(directory,safeName);
        try(java.io.InputStream input=new java.io.FileInputStream(source);
            java.io.OutputStream output=new java.io.FileOutputStream(destination)){
            byte[] buffer=new byte[8192];int count;
            while((count=input.read(buffer))!=-1)output.write(buffer,0,count);
            output.flush();
        }
        return destination.getAbsolutePath();
    }

    private void addRecordDownloadButton(String type,JSONArray rows) {
        if(!canDownloadBusinessRecords())return;
        Button download=actionButton("⇩  Download "+type.replace('_',' ')+" CSV · No sharing");
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(42));
        lp.bottomMargin=dp(8);
        body.addView(download,lp);
        download.setOnClickListener(v->exportCachedRecordsCsv(type,rows));
    }

    private void exportCachedRecordsCsv(String type,JSONArray rows) {
        if(!canDownloadBusinessRecords()){
            Toast.makeText(activity,"Only the Owner, Main Branch Admin and Deputy Admin may download records.",Toast.LENGTH_LONG).show();
            return;
        }
        String[] fields;
        switch(type){
            case "customers": fields=new String[]{"id","name","phone","email","address","opening_balance","created_at"};break;
            case "invoices": fields=new String[]{"id","invoice_no","customer_name","invoice_date","due_date","status","subtotal","discount","tax_amount","total","paid_amount","created_by_name","created_by_email"};break;
            case "payments": fields=new String[]{"id","invoice_no","customer_name","amount","method","payment_date","reference","created_at"};break;
            case "expenses": fields=new String[]{"id","title","category","amount","method","expense_date","note","created_at"};break;
            case "suppliers": fields=new String[]{"id","name","phone","email","address","tax_id","payment_terms_days","outstanding_balance"};break;
            case "supplier_bills": fields=new String[]{"id","bill_no","supplier_name","bill_date","due_date","status","subtotal","tax_amount","total","paid_amount"};break;
            case "products": fields=new String[]{"id","name","sku","barcode","category","purchase_price","sale_price","stock_quantity","unit","reorder_level"};break;
            case "stock": fields=new String[]{"id","product_name","movement_type","quantity","reference","note","movement_date","created_at"};break;
            default:
                Toast.makeText(activity,"This record type cannot be exported.",Toast.LENGTH_LONG).show();return;
        }
        StringBuilder csv=new StringBuilder("\uFEFF");
        appendCsvRow(csv,"PRIME TRADE · "+type.replace('_',' ').toUpperCase(Locale.ROOT));
        appendCsvRow(csv,"Generated",today());
        appendCsvRow(csv,"Last sync",store.latestSyncLabel());
        appendCsvRow(csv,"Snapshot","Cached records on this device; compare Last sync with Official before relying on completeness.");
        appendCsvRow(csv,fields);
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.optJSONObject(i);if(row==null)continue;
            String[] values=new String[fields.length];
            for(int j=0;j<fields.length;j++){
                Object value=row.opt(fields[j]);
                values[j]=(value==null||value==JSONObject.NULL||value instanceof JSONObject||value instanceof JSONArray)?"":String.valueOf(value);
            }
            appendCsvRow(csv,values);
        }
        File report=null;
        try{
            File directory=new File(activity.getCacheDir(),"reports");
            if(!directory.exists()&&!directory.mkdirs())throw new IllegalStateException("Could not prepare the private records folder.");
            String stamp=new SimpleDateFormat("yyyyMMdd_HHmmss",Locale.US).format(new Date());
            report=new File(directory,"prime_trade_"+type+"_"+stamp+".csv");
            try(FileOutputStream output=new FileOutputStream(report)){
                output.write(csv.toString().getBytes(StandardCharsets.UTF_8));output.flush();
            }
            String destination=saveFileToDownloads(report,report.getName(),"text/csv");
            report.delete();
            Toast.makeText(activity,"CSV downloaded without sharing: "+destination,Toast.LENGTH_LONG).show();
        }catch(Exception error){
            if(report!=null)report.delete();
            Toast.makeText(activity,"Record download failed: "+(error.getMessage()==null?"Try again.":error.getMessage()),Toast.LENGTH_LONG).show();
        }
    }

    private void exportReportSummaryCsv() {
        if(!canDownloadBusinessRecords()){
            Toast.makeText(activity,"Only the Owner, Main Branch Admin and Deputy Admin may download business reports.",Toast.LENGTH_LONG).show();
            return;
        }
        int pending=store.pendingCount();
        String snapshotState=pending>0
                ?"Includes "+pending+" local record(s) awaiting Official confirmation"
                :"Cached workspace snapshot; see last-sync field before relying on totals";
        StringBuilder csv=new StringBuilder();
        csv.append("\uFEFF");
        appendCsvRow(csv,"PRIME TRADE REPORT SUMMARY");
        appendCsvRow(csv,"Generated",today());
        appendCsvRow(csv,"Report period",reportFrom+" to "+reportTo);
        appendCsvRow(csv,"Last sync",store.latestSyncLabel());
        appendCsvRow(csv,"Data status",snapshotState);
        appendCsvRow(csv,"Metric","Value","Currency / Unit");
        JSONArray invoices=store.rows("invoices");
        JSONArray payments=store.rows("payments");
        JSONArray expenses=store.rows("expenses");
        JSONArray customers=store.rows("customers");
        JSONArray products=store.rows("products");
        double sales=sumInRange(invoices,"total","invoices",reportFrom,reportTo);
        double collected=sumInRange(payments,"amount","payments",reportFrom,reportTo);
        double expenseTotal=sumInRange(expenses,"amount","expenses",reportFrom,reportTo);
        double receivable=sum(customers,"opening_balance")+sum(invoices,"total")-sum(payments,"amount");
        double stockValue=0;
        int lowStock=0;
        for(int i=0;i<products.length();i++){
            JSONObject product=products.optJSONObject(i);
            if(product==null)continue;
            double quantity=availableStock(product);
            stockValue+=quantity*product.optDouble("purchase_price");
            double threshold=product.optDouble("reorder_level");
            if(threshold>0&&quantity<=threshold)lowStock++;
        }
        if(allowed("cash_memos"))appendCsvRow(csv,"Invoice sales",String.format(Locale.US,"%.2f",sales),"PKR");
        if(allowed("payments"))appendCsvRow(csv,"Customer receipts",String.format(Locale.US,"%.2f",collected),"PKR");
        if(allowed("payments")&&allowed("customers"))appendCsvRow(csv,"Customer receivable (all-time snapshot estimate)",String.format(Locale.US,"%.2f",receivable),"PKR");
        if(allowed("expenses"))appendCsvRow(csv,"Recorded expenses",String.format(Locale.US,"%.2f",expenseTotal),"PKR");
        if(allowed("products")||allowed("warehouse")){
            appendCsvRow(csv,"Stock valuation at current purchase cost",String.format(Locale.US,"%.2f",stockValue),"PKR");
            appendCsvRow(csv,"Low-stock product count",String.valueOf(lowStock),"Products");
        }
        if(allowed("payments")&&allowed("expenses")){
            appendCsvRow(csv,"Cash movement (receipts less expenses)",String.format(Locale.US,"%.2f",collected-expenseTotal),"PKR");
            appendCsvRow(csv,"Cash movement note","Not net profit");
        }
        try{
            File directory=new File(activity.getCacheDir(),"reports");
            if(!directory.exists()&&!directory.mkdirs())throw new IllegalStateException("Could not prepare the private report folder.");
            String stamp=new SimpleDateFormat("yyyyMMdd_HHmmss",Locale.US).format(new Date());
            File report=new File(directory,"prime_trade_summary_"+stamp+".csv");
            try(FileOutputStream output=new FileOutputStream(report)){
                output.write(csv.toString().getBytes(StandardCharsets.UTF_8));
                output.flush();
            }
            String savedPath=saveFileToDownloads(report,report.getName(),"text/csv");
            report.delete();
            Toast.makeText(activity,"Report downloaded: "+savedPath,Toast.LENGTH_LONG).show();
        }catch(Exception error){
            Toast.makeText(activity,"Report export failed: "+(error.getMessage()==null?"Try again.":error.getMessage()),Toast.LENGTH_LONG).show();
        }
    }

    private void appendCsvRow(StringBuilder csv,String... values) {
        if(values==null)values=new String[0];
        for(int i=0;i<values.length;i++){
            if(i>0)csv.append(',');
            String value=values[i]==null?"":values[i];
            csv.append('"').append(value.replace("\"","\"\"")).append('"');
        }
        csv.append("\r\n");
    }

    private void renderInvoiceRows(LinearLayout target,JSONArray rows) {
        for(int i=0;i<rows.length();i++){
            JSONObject invoice=rows.optJSONObject(i);if(invoice==null)continue;
            String number=invoice.optString("invoice_no","Cash memo");
            String customer=invoice.optString("customer_name","Customer");
            double total=invoice.optDouble("total"),paid=invoice.optDouble("paid_amount");
            double balance=Math.max(0,total-paid);
            boolean pending=invoice.optBoolean("local_pending")||invoice.optLong("id")<0;
            String state=pending?"PENDING · Saved on this phone":invoice.optString("status","unconfirmed").toUpperCase(Locale.ROOT);
            LinearLayout card=new LinearLayout(activity);
            card.setOrientation(VERTICAL);
            card.setTag(searchIndex(number,customer,invoice.optString("invoice_date",""),state,invoice.optString("created_by_email",""),invoice.optString("created_by_name","")));
            card.setPadding(dp(12),dp(11),dp(12),dp(10));
            card.setBackground(outlined(Color.WHITE,13,0xFFE6E4DF));
            card.setElevation(dp(1));
            TextView title=new TextView(activity);
            title.setText(number);title.setTextColor(NAVY);title.setTextSize(13);
            title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);card.addView(title);
            TextView detail=new TextView(activity);
            detail.setText(customer+" · "+dateOf(invoice,"invoices"));
            detail.setTextColor(MUTED);detail.setTextSize(10);
            LinearLayout.LayoutParams detailLp=new LinearLayout.LayoutParams(-1,-2);
            detailLp.topMargin=dp(4);card.addView(detail,detailLp);
            String creatorName=invoice.optString("created_by_name","").trim();
            String creatorEmail=invoice.optString("created_by_email","").trim();
            String creatorLabel=!creatorName.isEmpty()?creatorName+(creatorEmail.isEmpty()?"":" · "+creatorEmail):creatorEmail;
            if(!creatorLabel.isEmpty()){
                TextView creator=new TextView(activity);creator.setText("Created by: "+creatorLabel);creator.setTextColor(MUTED);creator.setTextSize(9);
                LinearLayout.LayoutParams creatorLp=new LinearLayout.LayoutParams(-1,-2);creatorLp.topMargin=dp(4);card.addView(creator,creatorLp);
            }
            TextView amounts=new TextView(activity);
            amounts.setText("Total "+money(total)+" · Received "+money(paid)+" · Balance "+money(balance));
            amounts.setTextColor(NAVY);amounts.setTextSize(10);
            amounts.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
            LinearLayout.LayoutParams amountLp=new LinearLayout.LayoutParams(-1,-2);
            amountLp.topMargin=dp(5);card.addView(amounts,amountLp);
            TextView status=new TextView(activity);
            status.setText(state);
            status.setTextColor(pending?0xFF986C24:("PAID".equalsIgnoreCase(state)?0xFF23804A:0xFF8D6B32));
            status.setTextSize(9);status.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
            LinearLayout.LayoutParams statusLp=new LinearLayout.LayoutParams(-1,-2);
            statusLp.topMargin=dp(4);card.addView(status,statusLp);
            card.setContentDescription("Open invoice "+number+" for "+customer+". Total "+money(total)+". Balance "+money(balance));
            card.setOnClickListener(v->openInvoice(invoice));
            LinearLayout.LayoutParams cardLp=new LinearLayout.LayoutParams(-1,-2);
            cardLp.bottomMargin=dp(8);target.addView(card,cardLp);
        }
        if(rows.length()==0)empty("No invoices are cached yet. Connect once to load the sales history.");
    }
    private void openInvoice(JSONObject row) {
        long id=row.optLong("id");
        boolean provisional=row.optBoolean("local_pending")||id<0;
        if(provisional) {
            JSONObject local=store.findLocalInvoice(String.valueOf(id));
            if(local!=null){showInvoiceDetail(local,true,null);return;}
        }
        if(id>0&&androidOnline()) {
            remoteAction.request("/api/data?type=invoices&id="+id,"GET",null,(data,error)->{
                if(error!=null)showInvoiceDetail(invoiceFallback(row),false,error);
                else showInvoiceDetail(data,false,null);
            });
            return;
        }
        showInvoiceDetail(invoiceFallback(row),provisional,
                "Connect to the internet to load the complete saved item breakdown.");
    }

    private JSONObject invoiceFallback(JSONObject row) {
        JSONObject wrapper=new JSONObject();
        jsonPut(wrapper,"invoice",copyObject(row));
        JSONArray items=row.optJSONArray("items");
        jsonPut(wrapper,"items",items==null?new JSONArray():items);
        JSONArray taxLines=row.optJSONArray("tax_lines");jsonPut(wrapper,"tax_lines",taxLines==null?new JSONArray():taxLines);
        JSONObject customer=new JSONObject();
        jsonPut(customer,"name",row.optString("customer_name","Customer"));
        jsonPut(wrapper,"customer",customer);
        return wrapper;
    }

    private void showInvoiceDetail(JSONObject data,boolean provisional,String warningText) {
        JSONObject invoice=data==null?null:data.optJSONObject("invoice");
        if(invoice==null){Toast.makeText(activity,"Invoice details are unavailable in this saved snapshot.",Toast.LENGTH_LONG).show();return;}
        if(!canViewBusinessRecords("invoices")
                &&(isBusinessRecordReadOnly()||!allowed("cash_memos")||!isInvoiceCreator(invoice))){
            Toast.makeText(activity,"Invoice history is not available for this rank.",Toast.LENGTH_LONG).show();
            return;
        }
        final JSONArray items=data.optJSONArray("items")==null?new JSONArray():data.optJSONArray("items");
        final JSONArray taxLines=data.optJSONArray("tax_lines")==null?new JSONArray():data.optJSONArray("tax_lines");
        final JSONObject customer=data.optJSONObject("customer")==null?new JSONObject():data.optJSONObject("customer");
        ScrollView scroll=new ScrollView(activity);
        LinearLayout content=new LinearLayout(activity);content.setOrientation(VERTICAL);
        content.setPadding(dp(14),dp(10),dp(14),dp(16));scroll.addView(content);
        TextView invoiceNo=new TextView(activity);
        invoiceNo.setText(invoice.optString("invoice_no","PRIME TRADE Cash Memo"));
        invoiceNo.setTextColor(NAVY);invoiceNo.setTextSize(19);
        invoiceNo.setTypeface(Typeface.DEFAULT,Typeface.BOLD);content.addView(invoiceNo);
        TextView buyer=new TextView(activity);
        buyer.setText("Customer: "+invoice.optString("customer_name",customer.optString("name","Customer"))
                +"\nInvoice date: "+invoice.optString("invoice_date","—")
                +"\nDue date: "+invoice.optString("due_date","—")
                +"\nStatus: "+(provisional?"PENDING SYNC":invoice.optString("status","—").toUpperCase(Locale.ROOT)));
        buyer.setTextColor(MUTED);buyer.setTextSize(11);
        LinearLayout.LayoutParams buyerLp=new LinearLayout.LayoutParams(-1,-2);
        buyerLp.topMargin=dp(7);content.addView(buyer,buyerLp);
        cardTitleInto(content,"Item details");
        if(items.length()==0){
            TextView noItems=new TextView(activity);
            noItems.setText(warningText==null?"No item breakdown is included in this cached snapshot.":"Item details need an internet connection. "+warningText);
            noItems.setTextColor(MUTED);noItems.setTextSize(11);content.addView(noItems);
        }else{
            for(int i=0;i<items.length();i++){
                JSONObject item=items.optJSONObject(i);if(item==null)continue;
                String name=item.optString("product_name",item.optString("name","Item"));
                double quantity=item.optDouble("quantity");
                double rate=item.optDouble("unit_price",item.optDouble("rate"));
                double line=item.optDouble("line_total",quantity*rate);
                String itemUnit=PrimeInvoiceUnitMath.normalizeUnit(item.optString("unit","piece"));
                addListRowInto(content,name,number(quantity)+" "+itemUnit+" × "+money(rate)+" / "+itemUnit+" = "+money(line));
            }
        }
        double subtotal=invoice.optDouble("subtotal",invoice.optDouble("total")+invoice.optDouble("discount"));
        double discount=invoice.optDouble("discount");
        double taxTotal=invoice.optDouble("tax_amount");
        if(taxLines.length()>0){
            cardTitleInto(content,"Taxes & levies");
            double calculatedTaxTotal=0;
            for(int i=0;i<taxLines.length();i++){
                JSONObject tax=taxLines.optJSONObject(i);if(tax==null)continue;
                double taxAmount=tax.optDouble("tax_amount");calculatedTaxTotal+=taxAmount;
                addInvoiceSummaryRow(content,tax.optString("tax_name","Tax / levy"),money(taxAmount));
            }
            if(calculatedTaxTotal>0)taxTotal=calculatedTaxTotal;
        }
        double total=invoice.optDouble("total"),paid=invoice.optDouble("paid_amount");
        cardTitleInto(content,"Payment summary");
        addInvoiceSummaryRow(content,"Subtotal",money(subtotal));
        addInvoiceSummaryRow(content,"Discount",money(discount));
        if(taxTotal>0)addInvoiceSummaryRow(content,"Total taxes / levies",money(taxTotal));
        addInvoiceSummaryRow(content,"Invoice total",money(total));
        addInvoiceSummaryRow(content,"Received",money(paid));
        addInvoiceSummaryRow(content,"Remaining balance",money(Math.max(0,total-paid)));
        if(provisional){
            TextView note=new TextView(activity);
            note.setText("This cash memo is saved on this phone and has not yet been confirmed by PRIME TRADE Official. Do not treat it as a final server invoice until sync succeeds.");
            note.setTextColor(0xFF8B5C18);note.setTextSize(10);
            note.setPadding(dp(10),dp(9),dp(10),dp(9));
            note.setBackground(outlined(0xFFFFF6E3,10,0xFFE7CF9C));
            LinearLayout.LayoutParams noteLp=new LinearLayout.LayoutParams(-1,-2);
            noteLp.topMargin=dp(10);content.addView(note,noteLp);
        }else if(warningText!=null){
            TextView note=new TextView(activity);
            note.setText("Showing the saved invoice summary. "+warningText);
            note.setTextColor(0xFF8B5C18);note.setTextSize(10);content.addView(note);
        }
        String creatorName=invoice.optString("created_by_name","").trim();
        String creatorEmail=invoice.optString("created_by_email","").trim();
        String creatorLabel=!creatorName.isEmpty()?creatorName+(creatorEmail.isEmpty()?"":" · "+creatorEmail):creatorEmail;
        if(!creatorLabel.isEmpty())addInvoiceSummaryRow(content,"Created by",creatorLabel);
        final boolean officialConfirmed=!provisional&&warningText==null;
        Button previewPdf=primaryButton("View PDF invoice");
        previewPdf.setContentDescription("Preview invoice PDF inside PRIME TRADE without downloading it");
        previewPdf.setOnClickListener(v->previewInvoicePdf(invoice,items,taxLines,customer,provisional,officialConfirmed));
        LinearLayout.LayoutParams previewLp=new LinearLayout.LayoutParams(-1,dp(48));
        previewLp.topMargin=dp(12);content.addView(previewPdf,previewLp);
        if(canPrintInvoicePdf(invoice)){
            Button printInvoice=actionButton("Print cash memo · A4 / 80mm / 58mm");
            printInvoice.setOnClickListener(v->chooseInvoicePrint(invoice,items,taxLines,customer,provisional,officialConfirmed));
            LinearLayout.LayoutParams printLp=new LinearLayout.LayoutParams(-1,dp(44));
            printLp.topMargin=dp(7);content.addView(printInvoice,printLp);
        }
        if(canDownloadInvoicePdf(invoice)){
            Button downloadPdf=actionButton(canShareInvoicePdf(invoice)
                    ?"Download / Share PDF":"Download PDF · In-app sharing disabled");
            downloadPdf.setOnClickListener(v->exportInvoicePdf(invoice,items,taxLines,customer,provisional,officialConfirmed));
            LinearLayout.LayoutParams downloadLp=new LinearLayout.LayoutParams(-1,dp(44));
            downloadLp.topMargin=dp(7);content.addView(downloadPdf,downloadLp);
        }else{
            TextView viewOnly=new TextView(activity);
            viewOnly.setText("View-only access. This rank cannot print, download or share this cash memo.");
            viewOnly.setTextColor(MUTED);viewOnly.setTextSize(9);viewOnly.setLineSpacing(dp(2),1f);
            LinearLayout.LayoutParams viewOnlyLp=new LinearLayout.LayoutParams(-1,-2);
            viewOnlyLp.topMargin=dp(8);content.addView(viewOnly,viewOnlyLp);
        }
        new AlertDialog.Builder(activity)
                .setTitle(provisional?"Invoice preview · Pending sync":"Invoice details")
                .setView(scroll).setPositiveButton("Close",null).show();
    }

    private void cardTitleInto(LinearLayout parent,String value) {
        TextView title=new TextView(activity);
        title.setText(value);title.setTextColor(NAVY);title.setTextSize(13);
        title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin=dp(13);lp.bottomMargin=dp(6);parent.addView(title,lp);
    }

    private void addInvoiceSummaryRow(LinearLayout parent,String label,String value) {
        LinearLayout row=new LinearLayout(activity);row.setGravity(Gravity.CENTER_VERTICAL);
        TextView left=new TextView(activity);left.setText(label);left.setTextColor(MUTED);left.setTextSize(11);
        row.addView(left,new LinearLayout.LayoutParams(0,-2,1));
        TextView right=new TextView(activity);right.setText(value);right.setTextColor(NAVY);
        right.setTextSize(11);right.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        right.setGravity(Gravity.RIGHT);row.addView(right,new LinearLayout.LayoutParams(-2,-2));
        parent.addView(row,new LinearLayout.LayoutParams(-1,dp(30)));
    }

    private void addListRowInto(LinearLayout parent,String title,String subtitle) {
        LinearLayout card=new LinearLayout(activity);card.setOrientation(VERTICAL);
        card.setPadding(dp(10),dp(8),dp(10),dp(8));
        card.setBackground(outlined(Color.WHITE,10,0xFFE7EAF0));
        TextView name=new TextView(activity);name.setText(title);name.setTextColor(NAVY);
        name.setTextSize(11);name.setTypeface(Typeface.DEFAULT,Typeface.BOLD);card.addView(name);
        TextView detail=new TextView(activity);detail.setText(subtitle);detail.setTextColor(MUTED);detail.setTextSize(10);
        LinearLayout.LayoutParams detailLp=new LinearLayout.LayoutParams(-1,-2);
        detailLp.topMargin=dp(3);card.addView(detail,detailLp);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.bottomMargin=dp(6);parent.addView(card,lp);
    }

    /**
     * Builds the native PDF seal from the checksum-verified original PRIME TRADE logo.
     * The source logo itself is drawn as-is; only the surrounding stamp ring is added.
     */
    private Bitmap createOfficialStampBitmap(int size) {
        int edge=Math.max(180,Math.min(512,size));
        Bitmap stamp=Bitmap.createBitmap(edge,edge,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(stamp);
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(0xFFFFFEF8);
        canvas.drawCircle(edge/2f,edge/2f,edge*.475f,paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(edge*.026f);
        paint.setColor(0xFF14533F);
        canvas.drawCircle(edge/2f,edge/2f,edge*.465f,paint);
        paint.setStrokeWidth(edge*.012f);
        paint.setColor(0xFFC69A47);
        canvas.drawCircle(edge/2f,edge/2f,edge*.425f,paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF14533F);
        paint.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(edge*.075f);
        Path topArc=new Path();
        topArc.addArc(new RectF(edge*.13f,edge*.13f,edge*.87f,edge*.87f),205f,130f);
        canvas.drawTextOnPath("PRIME TRADE",topArc,0f,0f,paint);

        paint.setColor(Color.WHITE);
        canvas.drawRoundRect(new RectF(edge*.225f,edge*.275f,edge*.775f,edge*.765f),
                edge*.035f,edge*.035f,paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(edge*.009f);
        paint.setColor(0xFFC69A47);
        canvas.drawRoundRect(new RectF(edge*.225f,edge*.275f,edge*.775f,edge*.765f),
                edge*.035f,edge*.035f,paint);
        paint.setStyle(Paint.Style.FILL);
        Bitmap logo=null;
        try(java.io.InputStream input=activity.getAssets().open("prime_trade_original_logo.jpg")) {
            logo=BitmapFactory.decodeStream(input);
        } catch(Exception error) {
            android.util.Log.e("PRIME TRADE","Original PRIME TRADE logo could not be loaded for the official stamp.",error);
        }
        if(logo!=null) {
            Paint logoPaint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
            canvas.drawBitmap(logo,null,new RectF(edge*.245f,edge*.295f,edge*.755f,edge*.745f),logoPaint);
            logo.recycle();
        }
        paint.setColor(0xFF14533F);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
        paint.setTextSize(edge*.050f);
        canvas.drawText("TRUST & QUANTITY",edge/2f,edge*.895f,paint);
        return stamp;
    }

    private void drawOfficialStamp(Canvas canvas,float left,float top,float size) {
        Bitmap stamp=createOfficialStampBitmap(320);
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        canvas.drawBitmap(stamp,null,new RectF(left,top,left+size,top+size),paint);
        stamp.recycle();
    }

    private int drawInvoicePdfHeader(Canvas canvas,Paint paint,JSONObject invoice,boolean provisional,boolean officialConfirmed,int pageNumber) {
        paint.setColor(NAVY);paint.setTextSize(pageNumber==1?22:14);
        paint.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
        canvas.drawText(pageNumber==1?"PRIME TRADE":"PRIME TRADE · "+invoice.optString("invoice_no","Invoice")+" (continued)",40,52,paint);
        int y=pageNumber==1?82:82;
        if(pageNumber==1){
            paint.setColor(0xFF9B793E);paint.setTextSize(10);paint.setTypeface(Typeface.DEFAULT);
            canvas.drawText("OFFICIAL BUSINESS INVOICE",40,72,paint);
            paint.setColor(NAVY);paint.setTextSize(15);paint.setTypeface(Typeface.DEFAULT_BOLD);
            canvas.drawText("CASH MEMO / INVOICE",40,112,paint);y=140;
            paint.setTextSize(10);paint.setTypeface(Typeface.DEFAULT);
            canvas.drawText("Invoice: "+invoice.optString("invoice_no","—"),40,y,paint);y+=18;
            canvas.drawText("Customer: "+invoice.optString("customer_name","Customer"),40,y,paint);y+=18;
            canvas.drawText("Invoice date: "+invoice.optString("invoice_date","—"),40,y,paint);
            canvas.drawText("Due date: "+invoice.optString("due_date","—"),330,y,paint);y+=22;
            if(provisional){
                paint.setColor(0xFF8B5C18);
                canvas.drawText("PENDING SYNC · NOT CONFIRMED BY OFFICIAL",40,y,paint);
                paint.setColor(NAVY);y+=22;
            }else if(!officialConfirmed){
                paint.setColor(0xFF8B5C18);
                canvas.drawText("CACHED COPY · ONLINE CONFIRMATION UNAVAILABLE",40,y,paint);
                paint.setColor(NAVY);y+=22;
            }
        }
        paint.setColor(NAVY);paint.setTextSize(9);paint.setTypeface(Typeface.DEFAULT_BOLD);
        canvas.drawLine(40,y,555,y,paint);y+=17;
        canvas.drawText("ITEM",40,y,paint);paint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText("QTY",365,y,paint);canvas.drawText("RATE (PKR)",455,y,paint);
        canvas.drawText("TOTAL (PKR)",555,y,paint);
        paint.setTextAlign(Paint.Align.LEFT);y+=10;canvas.drawLine(40,y,555,y,paint);y+=18;
        paint.setTypeface(Typeface.DEFAULT);paint.setTextSize(9);
        return y;
    }
    private boolean isInvoiceCreator(JSONObject invoice) {
        if(invoice==null)return false;
        JSONObject profile=currentStaffProfile();
        String currentUserId=profile.optString("user_id","").trim();
        String creatorUserId=invoice.optString("created_by_user_id",invoice.optString("user_id","")).trim();
        if(!currentUserId.isEmpty()&&!creatorUserId.isEmpty())return currentUserId.equals(creatorUserId);
        String currentEmail=profile.optString("email","").trim();
        String creatorEmail=invoice.optString("created_by_email","").trim();
        return !currentEmail.isEmpty()&&!creatorEmail.isEmpty()&&currentEmail.equalsIgnoreCase(creatorEmail);
    }

    private boolean canDownloadInvoicePdf(JSONObject invoice) {
        if(invoice==null)return false;
        return isOwner()||canDownloadBusinessRecords()
                ||(!isBusinessRecordReadOnly()&&allowed("cash_memos")&&isInvoiceCreator(invoice));
    }

    private boolean canPrintInvoicePdf(JSONObject invoice) {
        if(isOwner())return true;
        return !isBusinessRecordReadOnly()&&allowed("cash_memos")&&isInvoiceCreator(invoice);
    }

    private boolean canShareInvoicePdf(JSONObject invoice) {
        if(isOwner())return true;
        return !isBusinessRecordReadOnly()&&allowed("cash_memos")&&isInvoiceCreator(invoice);
    }

    private File createInvoicePdfFile(JSONObject invoice,JSONArray items,JSONArray taxLines,
                                      JSONObject customer,boolean provisional,boolean officialConfirmed) throws Exception {
        return createInvoicePdfFile(invoice,items,taxLines,customer,provisional,officialConfirmed,"A4");
    }

    private File createInvoicePdfFile(JSONObject invoice,JSONArray items,JSONArray taxLines,
                                      JSONObject customer,boolean provisional,boolean officialConfirmed,
                                      String paperSize) throws Exception {
        int pageWidth="A6".equals(paperSize)?298:"A5".equals(paperSize)?420:595;
        int pageHeight="A6".equals(paperSize)?420:"A5".equals(paperSize)?595:842;
        float pageScale=pageWidth/595f;
        PdfDocument document=new PdfDocument();
        try{
            File directory=new File(activity.getCacheDir(),"reports");
            if(!directory.exists()&&!directory.mkdirs())throw new IllegalStateException("Could not prepare the private invoice folder.");
            int pageNumber=1;
            PdfDocument.Page page=document.startPage(new PdfDocument.PageInfo.Builder(pageWidth,pageHeight,pageNumber).create());
            Canvas canvas=page.getCanvas();canvas.scale(pageScale,pageScale);Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
            int y=drawInvoicePdfHeader(canvas,paint,invoice,provisional,officialConfirmed,pageNumber);
            for(int i=0;i<items.length();i++){
                JSONObject item=items.optJSONObject(i);if(item==null)continue;
                if(y>735){
                    canvas.drawText("Continued on next page",40,810,paint);
                    document.finishPage(page);pageNumber++;
                    page=document.startPage(new PdfDocument.PageInfo.Builder(pageWidth,pageHeight,pageNumber).create());
                    canvas=page.getCanvas();canvas.scale(pageScale,pageScale);y=drawInvoicePdfHeader(canvas,paint,invoice,provisional,officialConfirmed,pageNumber);
                }
                String name=item.optString("product_name",item.optString("name","Item"));
                if(name.length()>43)name=name.substring(0,40)+"...";
                double quantity=item.optDouble("quantity");
                double rate=item.optDouble("unit_price",item.optDouble("rate"));
                double line=item.optDouble("line_total",quantity*rate);
                canvas.drawText(name,40,y,paint);paint.setTextAlign(Paint.Align.RIGHT);
                String itemUnit=PrimeInvoiceUnitMath.normalizeUnit(item.optString("unit","piece"));
                canvas.drawText(number(quantity)+" "+itemUnit,365,y,paint);
                canvas.drawText(String.format(Locale.US,"%.2f",rate),455,y,paint);
                canvas.drawText(String.format(Locale.US,"%.2f",line),555,y,paint);
                paint.setTextAlign(Paint.Align.LEFT);y+=20;
            }
            if(y>690){
                document.finishPage(page);pageNumber++;
                page=document.startPage(new PdfDocument.PageInfo.Builder(pageWidth,pageHeight,pageNumber).create());
                canvas=page.getCanvas();canvas.scale(pageScale,pageScale);y=drawInvoicePdfHeader(canvas,paint,invoice,provisional,officialConfirmed,pageNumber);
            }
            double subtotal=invoice.optDouble("subtotal",invoice.optDouble("total")+invoice.optDouble("discount"));
            double discount=invoice.optDouble("discount");
            double total=invoice.optDouble("total"),paid=invoice.optDouble("paid_amount");
            paint.setColor(NAVY);paint.setTextSize(10);paint.setTypeface(Typeface.DEFAULT_BOLD);
            canvas.drawLine(330,y,555,y,paint);y+=22;paint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText("Subtotal: PKR "+String.format(Locale.US,"%,.2f",subtotal),555,y,paint);y+=18;
            canvas.drawText("Discount: PKR "+String.format(Locale.US,"%,.2f",discount),555,y,paint);y+=18;
            for(int i=0;i<taxLines.length();i++){
                JSONObject tax=taxLines.optJSONObject(i);if(tax==null)continue;
                if(y>755){paint.setTextAlign(Paint.Align.LEFT);document.finishPage(page);pageNumber++;page=document.startPage(new PdfDocument.PageInfo.Builder(pageWidth,pageHeight,pageNumber).create());canvas=page.getCanvas();canvas.scale(pageScale,pageScale);y=drawInvoicePdfHeader(canvas,paint,invoice,provisional,officialConfirmed,pageNumber);paint.setTextAlign(Paint.Align.RIGHT);}
                String taxLabel=tax.optString("tax_name","Tax / levy");if(taxLabel.length()>34)taxLabel=taxLabel.substring(0,31)+"...";
                canvas.drawText(taxLabel+": PKR "+String.format(Locale.US,"%,.2f",tax.optDouble("tax_amount")),555,y,paint);y+=17;
            }
            paint.setTextSize(12);canvas.drawText("TOTAL: PKR "+String.format(Locale.US,"%,.2f",total),555,y,paint);y+=21;
            paint.setTextSize(10);canvas.drawText("Received: PKR "+String.format(Locale.US,"%,.2f",paid),555,y,paint);y+=18;
            canvas.drawText("Balance due: PKR "+String.format(Locale.US,"%,.2f",Math.max(0,total-paid)),555,y,paint);y+=28;
            paint.setTextAlign(Paint.Align.LEFT);paint.setTypeface(Typeface.DEFAULT);paint.setTextSize(9);
            String provenance=provisional?"PROVISIONAL COPY · Awaiting Official server confirmation"
                    :officialConfirmed?"Generated from PRIME TRADE Official invoice data"
                    :"CACHED SUMMARY · Official server was not re-verified";
            if(items.length()==0)provenance+=" · ITEM DETAILS NOT CACHED";
            if(y>635){
                document.finishPage(page);pageNumber++;
                page=document.startPage(new PdfDocument.PageInfo.Builder(pageWidth,pageHeight,pageNumber).create());
                canvas=page.getCanvas();canvas.scale(pageScale,pageScale);
                y=drawInvoicePdfHeader(canvas,paint,invoice,provisional,officialConfirmed,pageNumber)+24;
            }
            canvas.drawText(provenance,40,Math.min(y,800),paint);
            float signatureTop=Math.max(y+28f,650f);
            if(signatureTop+100f>805f){
                document.finishPage(page);pageNumber++;
                page=document.startPage(new PdfDocument.PageInfo.Builder(pageWidth,pageHeight,pageNumber).create());
                canvas=page.getCanvas();canvas.scale(pageScale,pageScale);
                y=drawInvoicePdfHeader(canvas,paint,invoice,provisional,officialConfirmed,pageNumber);
                signatureTop=Math.max(y+28f,650f);
            }
            paint.setColor(0xFF7A8C88);paint.setStrokeWidth(0.8f);paint.setTextSize(8.5f);
            paint.setTypeface(Typeface.DEFAULT);paint.setTextAlign(Paint.Align.LEFT);
            canvas.drawLine(40,signatureTop+57f,220,signatureTop+57f,paint);
            canvas.drawText("Customer acknowledgement",40,signatureTop+72f,paint);
            canvas.drawLine(382,signatureTop+57f,555,signatureTop+57f,paint);
            canvas.drawText("Issued by / Authorised signature",382,signatureTop+72f,paint);
            drawOfficialStamp(canvas,426f,signatureTop,82f);
            document.finishPage(page);
            String safeNumber=invoice.optString("invoice_no","cash_memo").replaceAll("[^A-Za-z0-9._-]","_");
            File file=new File(directory,"prime_trade_invoice_"+safeNumber+"_"+System.currentTimeMillis()+".pdf");
            try(FileOutputStream output=new FileOutputStream(file)){document.writeTo(output);output.flush();}
            if(!file.isFile()||file.length()<=0)throw new IllegalStateException("The invoice PDF file was empty.");
            return file;
        }finally{document.close();}
    }

    private void previewInvoicePdf(JSONObject invoice,JSONArray items,JSONArray taxLines,JSONObject customer,
                                    boolean provisional,boolean officialConfirmed) {
        File previewFile=null;
        try{
            previewFile=createInvoicePdfFile(invoice,items,taxLines,customer,provisional,officialConfirmed);
            showInvoicePdfPreview(previewFile);
        }catch(Exception error){
            if(previewFile!=null)previewFile.delete();
            Toast.makeText(activity,"PDF preview could not be opened: "+(error.getMessage()==null?"Try again.":error.getMessage()),Toast.LENGTH_LONG).show();
        }
    }

    private void showInvoicePdfPreview(File file) throws Exception {
        List<Bitmap> renderedPages=new ArrayList<>();
        LinearLayout pages=new LinearLayout(activity);pages.setOrientation(VERTICAL);
        pages.setPadding(dp(8),dp(8),dp(8),dp(12));
        try(ParcelFileDescriptor descriptor=ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY);
            PdfRenderer renderer=new PdfRenderer(descriptor)){
            int pageCount=renderer.getPageCount();
            if(pageCount<1||pageCount>30)throw new IllegalStateException("This invoice has an unsupported number of PDF pages.");
            for(int i=0;i<pageCount;i++){
                PdfRenderer.Page page=renderer.openPage(i);
                Bitmap bitmap=null;
                try{
                    int width=Math.min(1190,page.getWidth()*2);
                    int height=Math.max(1,(int)Math.round(width*(page.getHeight()/(double)page.getWidth())));
                    bitmap=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
                    bitmap.eraseColor(Color.WHITE);
                    page.render(bitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                }finally{page.close();}
                renderedPages.add(bitmap);
                TextView pageLabel=new TextView(activity);pageLabel.setText("PAGE "+(i+1)+" / "+pageCount);
                pageLabel.setTextColor(MUTED);pageLabel.setTextSize(9);pageLabel.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams labelLp=new LinearLayout.LayoutParams(-1,dp(28));pages.addView(pageLabel,labelLp);
                ImageView image=new ImageView(activity);image.setImageBitmap(bitmap);
                image.setScaleType(ImageView.ScaleType.FIT_CENTER);image.setAdjustViewBounds(true);
                image.setBackground(outlined(Color.WHITE,5,0xFFE0E5EB));
                LinearLayout.LayoutParams imageLp=new LinearLayout.LayoutParams(-1,-2);
                imageLp.bottomMargin=dp(13);pages.addView(image,imageLp);
            }
        }catch(Exception error){
            for(Bitmap bitmap:renderedPages)if(bitmap!=null&&!bitmap.isRecycled())bitmap.recycle();
            file.delete();
            throw error;
        }
        ScrollView scroll=new ScrollView(activity);scroll.addView(pages);
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle("Cash memo PDF · View only")
                .setView(scroll).setPositiveButton("Close",null).create();
        dialog.setOnDismissListener(ignored->{
            for(Bitmap bitmap:renderedPages)if(bitmap!=null&&!bitmap.isRecycled())bitmap.recycle();
            file.delete();
        });
        dialog.show();
    }

    private void exportInvoicePdf(JSONObject invoice,JSONArray items,JSONArray taxLines,JSONObject customer,
                                   boolean provisional,boolean officialConfirmed) {
        if(!canDownloadInvoicePdf(invoice)){
            Toast.makeText(activity,"This account cannot download this cash memo.",Toast.LENGTH_LONG).show();
            return;
        }
        File file=null;
        try{
            file=createInvoicePdfFile(invoice,items,taxLines,customer,provisional,officialConfirmed);
            if(isConfirmedBranchAdmin()){
                String destination=saveFileToDownloads(file,file.getName(),"application/pdf");
                file.delete();
                Toast.makeText(activity,"PDF downloaded without sharing: "+destination,Toast.LENGTH_LONG).show();
                return;
            }
            if(!canShareInvoicePdf(invoice)){
                file.delete();
                Toast.makeText(activity,"In-app sharing is not enabled for this rank.",Toast.LENGTH_LONG).show();
                return;
            }
            Uri uri=FileProvider.getUriForFile(activity,activity.getPackageName()+".fileprovider",file);
            Intent send=new Intent(Intent.ACTION_SEND);send.setType("application/pdf");
            send.putExtra(Intent.EXTRA_SUBJECT,"PRIME TRADE invoice "+invoice.optString("invoice_no",""));
            send.putExtra(Intent.EXTRA_STREAM,uri);send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            activity.startActivity(Intent.createChooser(send,"Download / share your PRIME TRADE invoice PDF"));
        }catch(Exception error){
            if(file!=null)file.delete();
            Toast.makeText(activity,"Invoice PDF could not be downloaded: "+(error.getMessage()==null?"Try again.":error.getMessage()),Toast.LENGTH_LONG).show();
        }
    }


    private void chooseInvoicePrint(JSONObject invoice,JSONArray items,JSONArray taxLines,JSONObject customer,
                                    boolean provisional,boolean officialConfirmed) {
        if(!canPrintInvoicePdf(invoice)){
            Toast.makeText(activity,"Printing is not available for this read-only rank.",Toast.LENGTH_LONG).show();
            return;
        }
        final String[] paperSizes={
                "A4 · Detailed office invoice",
                "A5 · Standard compact",
                "A6 · Pocket invoice",
                "80 mm · Standard thermal",
                "58 mm · Compact thermal",
                "58 mm · Ultra-compact thermal"
        };
        new AlertDialog.Builder(activity)
                .setTitle("Choose PRIME TRADE print format")
                .setItems(paperSizes,(dialog,which)->{
                    String[] paperCodes={"A4","A5","A6","80mm","58mm","58mm-ultra"};
                    startInvoicePrint(invoice,items,taxLines,customer,provisional,officialConfirmed,paperCodes[which]);
                })
                .setNegativeButton("Cancel",null)
                .show();
    }

    private int countReceiptLines(String value,Paint paint,float maxWidth) {
        String remaining=value==null?"":value.trim();
        if(remaining.isEmpty())return 1;
        int lines=0;
        while(!remaining.isEmpty()) {
            int fit=paint.breakText(remaining,true,maxWidth,null);
            if(fit<=0)fit=1;
            if(fit<remaining.length()) {
                int word=remaining.lastIndexOf(' ',Math.min(fit,remaining.length())-1);
                if(word>0)fit=word;
            }
            fit=Math.min(fit,remaining.length());
            remaining=remaining.substring(fit).trim();
            lines++;
        }
        return Math.max(1,lines);
    }

    private float drawReceiptWrappedText(Canvas canvas,Paint paint,String value,float x,float y,
                                         float maxWidth,float lineHeight) {
        String remaining=value==null?"":value.trim();
        if(remaining.isEmpty())remaining="—";
        while(!remaining.isEmpty()) {
            int fit=paint.breakText(remaining,true,maxWidth,null);
            if(fit<=0)fit=1;
            if(fit<remaining.length()) {
                int word=remaining.lastIndexOf(' ',Math.min(fit,remaining.length())-1);
                if(word>0)fit=word;
            }
            fit=Math.min(fit,remaining.length());
            String line=remaining.substring(0,fit).trim();
            if(line.isEmpty()) {
                line=remaining.substring(0,1);
                fit=1;
            }
            canvas.drawText(line,x,y,paint);
            y+=lineHeight;
            remaining=remaining.substring(fit).trim();
        }
        return y;
    }

    private float drawReceiptSummaryRow(Canvas canvas,Paint paint,String label,String value,
                                        float left,float right,float y,float lineHeight,boolean bold) {
        paint.setTextSize(8f);
        paint.setTypeface(bold?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);
        paint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(label,left,y,paint);
        paint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(value,right,y,paint);
        paint.setTextAlign(Paint.Align.LEFT);
        return y+lineHeight;
    }

    private int thermalReceiptHeightPoints(JSONObject invoice,JSONArray items,JSONArray taxLines,boolean narrow58,boolean ultraCompact) {
        int width=narrow58?164:227;
        float margin=narrow58?(ultraCompact?5f:7f):9f;
        float fontSize=narrow58?(ultraCompact?6f:7f):8f;
        float lineHeight=fontSize*1.48f;
        float textWidth=width-margin*2;
        Paint measure=new Paint(Paint.ANTI_ALIAS_FLAG);
        measure.setTextSize(fontSize);
        int lines=18;
        lines+=countReceiptLines("Invoice: "+invoice.optString("invoice_no","—"),measure,textWidth);
        lines+=countReceiptLines("Customer: "+invoice.optString("customer_name","Customer"),measure,textWidth);
        lines+=countReceiptLines("Invoice date: "+invoice.optString("invoice_date","—"),measure,textWidth);
        lines+=countReceiptLines("Due date: "+invoice.optString("due_date","—"),measure,textWidth);
        if(items.length()==0)lines+=2;
        for(int i=0;i<items.length();i++) {
            JSONObject item=items.optJSONObject(i);
            if(item==null)continue;
            String name=item.optString("product_name",item.optString("name","Item"));
            lines+=countReceiptLines(name,measure,textWidth)+3;
        }
        for(int i=0;i<taxLines.length();i++) {
            JSONObject tax=taxLines.optJSONObject(i);
            if(tax==null)continue;
            lines+=countReceiptLines(tax.optString("tax_name","Tax / levy"),measure,textWidth)+1;
        }
        return Math.max(300,(int)Math.ceil(38+lines*lineHeight+170));
    }

    private File createThermalReceiptPdfFile(JSONObject invoice,JSONArray items,JSONArray taxLines,
                                             boolean provisional,boolean officialConfirmed,boolean narrow58,
                                             boolean ultraCompact) throws Exception {
        int width=narrow58?164:227;
        float margin=narrow58?(ultraCompact?5f:7f):9f;
        float right=width-margin;
        float textWidth=width-margin*2;
        float bodySize=narrow58?(ultraCompact?6f:7f):8f;
        float lineHeight=bodySize*1.48f;
        int height=thermalReceiptHeightPoints(invoice,items,taxLines,narrow58,ultraCompact);
        PdfDocument document=new PdfDocument();
        try {
            File directory=new File(activity.getCacheDir(),"reports");
            if(!directory.exists()&&!directory.mkdirs())throw new IllegalStateException("Could not prepare the private receipt folder.");
            PdfDocument.Page page=document.startPage(new PdfDocument.PageInfo.Builder(width,height,1).create());
            Canvas canvas=page.getCanvas();
            Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setColor(NAVY);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
            paint.setTextSize(narrow58?11f:13f);
            float y=15;
            canvas.drawText("PRIME TRADE",width/2f,y,paint);
            y+=lineHeight+2;
            paint.setTextSize(narrow58?(ultraCompact?5.6f:6.5f):7.2f);
            paint.setTypeface(Typeface.DEFAULT);
            canvas.drawText("BUSINESS MANAGEMENT · OFFICIAL",width/2f,y,paint);
            y+=lineHeight+2;
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            canvas.drawText("CASH MEMO / INVOICE",width/2f,y,paint);
            y+=lineHeight+3;
            paint.setTextAlign(Paint.Align.LEFT);
            canvas.drawLine(margin,y,right,y,paint);
            y+=lineHeight;

            paint.setTypeface(Typeface.DEFAULT);
            paint.setTextSize(bodySize);
            y=drawReceiptWrappedText(canvas,paint,"Invoice: "+invoice.optString("invoice_no","—"),margin,y,textWidth,lineHeight);
            y=drawReceiptWrappedText(canvas,paint,"Customer: "+invoice.optString("customer_name","Customer"),margin,y,textWidth,lineHeight);
            y=drawReceiptWrappedText(canvas,paint,"Invoice date: "+invoice.optString("invoice_date","—"),margin,y,textWidth,lineHeight);
            y=drawReceiptWrappedText(canvas,paint,"Due date: "+invoice.optString("due_date","—"),margin,y,textWidth,lineHeight);
            if(provisional) {
                paint.setColor(0xFF8B5C18);
                y=drawReceiptWrappedText(canvas,paint,"PENDING SYNC · NOT CONFIRMED BY OFFICIAL",margin,y,textWidth,lineHeight);
                paint.setColor(NAVY);
            } else if(!officialConfirmed) {
                paint.setColor(0xFF8B5C18);
                y=drawReceiptWrappedText(canvas,paint,"CACHED COPY · SERVER NOT RE-VERIFIED",margin,y,textWidth,lineHeight);
                paint.setColor(NAVY);
            }
            y+=3;
            canvas.drawLine(margin,y,right,y,paint);
            y+=lineHeight;

            paint.setTypeface(Typeface.DEFAULT_BOLD);
            canvas.drawText("ITEMS",margin,y,paint);
            y+=lineHeight;
            paint.setTypeface(Typeface.DEFAULT);
            if(items.length()==0) {
                y=drawReceiptWrappedText(canvas,paint,"Item details are not available in this saved copy.",margin,y,textWidth,lineHeight);
            }
            for(int i=0;i<items.length();i++) {
                JSONObject item=items.optJSONObject(i);
                if(item==null)continue;
                String name=item.optString("product_name",item.optString("name","Item"));
                double quantity=item.optDouble("quantity");
                double rate=item.optDouble("unit_price",item.optDouble("rate"));
                double line=item.optDouble("line_total",quantity*rate);
                paint.setTypeface(Typeface.DEFAULT_BOLD);
                y=drawReceiptWrappedText(canvas,paint,name,margin,y,textWidth,lineHeight);
                paint.setTypeface(Typeface.DEFAULT);
                String itemUnit=PrimeInvoiceUnitMath.normalizeUnit(item.optString("unit","piece"));
                y=drawReceiptWrappedText(canvas,paint,"Qty "+number(quantity)+" "+itemUnit+" × Rate "+String.format(Locale.US,"%.2f",rate)+" / "+itemUnit,
                        margin,y,textWidth,lineHeight);
                paint.setTextAlign(Paint.Align.RIGHT);
                canvas.drawText("Amount "+money(line),right,y,paint);
                paint.setTextAlign(Paint.Align.LEFT);
                y+=lineHeight+2;
            }

            y+=2;
            canvas.drawLine(margin,y,right,y,paint);
            y+=lineHeight;
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            canvas.drawText("SUMMARY",margin,y,paint);
            y+=lineHeight;
            paint.setTypeface(Typeface.DEFAULT);
            double subtotal=invoice.optDouble("subtotal",invoice.optDouble("total")+invoice.optDouble("discount"));
            double discount=invoice.optDouble("discount");
            double total=invoice.optDouble("total");
            double paid=invoice.optDouble("paid_amount");
            y=drawReceiptSummaryRow(canvas,paint,"Subtotal",money(subtotal),margin,right,y,lineHeight,false);
            y=drawReceiptSummaryRow(canvas,paint,"Discount",money(discount),margin,right,y,lineHeight,false);
            for(int i=0;i<taxLines.length();i++) {
                JSONObject tax=taxLines.optJSONObject(i);
                if(tax==null)continue;
                String label=tax.optString("tax_name","Tax / levy");
                y=drawReceiptWrappedText(canvas,paint,label,margin,y,textWidth,lineHeight);
                y=drawReceiptSummaryRow(canvas,paint,"Tax amount",money(tax.optDouble("tax_amount")),margin,right,y,lineHeight,false);
            }
            y+=2;
            canvas.drawLine(margin,y,right,y,paint);
            y+=lineHeight+1;
            y=drawReceiptSummaryRow(canvas,paint,"TOTAL",money(total),margin,right,y,lineHeight,true);
            y=drawReceiptSummaryRow(canvas,paint,"Received",money(paid),margin,right,y,lineHeight,false);
            y=drawReceiptSummaryRow(canvas,paint,"Balance due",money(Math.max(0,total-paid)),margin,right,y,lineHeight,true);
            y+=lineHeight;
            float stampSize=narrow58?(ultraCompact?36f:41f):50f;
            float stampTop=y+3f;
            drawOfficialStamp(canvas,(width-stampSize)/2f,stampTop,stampSize);
            paint.setColor(0xFF7A8C88);paint.setStrokeWidth(0.65f);
            canvas.drawLine(margin,stampTop+stampSize*.72f,right,stampTop+stampSize*.72f,paint);
            y=stampTop+stampSize+lineHeight;
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTypeface(Typeface.DEFAULT);
            paint.setTextSize(narrow58?(ultraCompact?5.5f:6f):7f);
            canvas.drawText("Issued by / Authorised signature",width/2f,y,paint);
            y+=lineHeight;
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            paint.setTextSize(narrow58?(ultraCompact?6f:6.5f):8f);
            canvas.drawText("PRIME TRADE Official",width/2f,y,paint);
            y+=lineHeight;
            paint.setTypeface(Typeface.DEFAULT);
            paint.setTextSize(narrow58?(ultraCompact?5f:5.5f):6.5f);
            canvas.drawText(provisional?"Saved on this phone · Awaiting sync":"Thank you",width/2f,y,paint);

            document.finishPage(page);
            String safeNumber=invoice.optString("invoice_no","cash_memo").replaceAll("[^A-Za-z0-9._-]","_");
            File file=new File(directory,"prime_trade_receipt_"+safeNumber+"_"+System.currentTimeMillis()+".pdf");
            try(FileOutputStream output=new FileOutputStream(file)) {
                document.writeTo(output);
                output.flush();
            }
            if(!file.isFile()||file.length()<=0)throw new IllegalStateException("The thermal receipt PDF was empty.");
            return file;
        } finally {
            document.close();
        }
    }

    private void startInvoicePrint(JSONObject invoice,JSONArray items,JSONArray taxLines,JSONObject customer,
                                   boolean provisional,boolean officialConfirmed,String paper) {
        File printFile=null;
        try {
            if(!canDownloadInvoicePdf(invoice)) {
                Toast.makeText(activity,"Only the account that created this cash memo can print it in the Android app.",Toast.LENGTH_LONG).show();
                return;
            }
            boolean officePaper="A4".equals(paper)||"A5".equals(paper)||"A6".equals(paper);
            boolean narrow58=paper.startsWith("58mm");
            boolean ultraCompact="58mm-ultra".equals(paper);
            printFile=officePaper
                    ?createInvoicePdfFile(invoice,items,taxLines,customer,provisional,officialConfirmed,paper)
                    :createThermalReceiptPdfFile(invoice,items,taxLines,customer,provisional,officialConfirmed,narrow58,ultraCompact);
            PrintManager printManager=(PrintManager)activity.getSystemService(Context.PRINT_SERVICE);
            if(printManager==null)throw new IllegalStateException("Android print service is not available on this device.");
            PrintAttributes.MediaSize mediaSize;
            if("A5".equals(paper))mediaSize=PrintAttributes.MediaSize.ISO_A5;
            else if("A6".equals(paper))mediaSize=PrintAttributes.MediaSize.ISO_A6;
            else if(officePaper)mediaSize=PrintAttributes.MediaSize.ISO_A4;
            else {
                int widthMils=narrow58?2283:3150;
                int heightMils=(int)Math.ceil(thermalReceiptHeightPoints(invoice,items,taxLines,narrow58,ultraCompact)*1000.0/72.0);
                mediaSize=new PrintAttributes.MediaSize(narrow58?"PRIME_TRADE_58MM":"PRIME_TRADE_80MM",
                        ultraCompact?"58 mm ultra-compact receipt":narrow58?"58 mm compact receipt":"80 mm thermal receipt",
                        widthMils,heightMils);
            }
            PrintAttributes attributes=new PrintAttributes.Builder()
                    .setMediaSize(mediaSize)
                    .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                    .build();
            final File queuedFile=printFile;
            final String jobName="PRIME TRADE "+invoice.optString("invoice_no","Cash Memo")+" · "+paper;
            PrintDocumentAdapter adapter=new PrintDocumentAdapter() {
                @Override public void onLayout(PrintAttributes oldAttributes,PrintAttributes newAttributes,
                                               CancellationSignal cancellationSignal,LayoutResultCallback callback,
                                               Bundle extras) {
                    if(cancellationSignal.isCanceled()) {
                        callback.onLayoutCancelled();
                        return;
                    }
                    PrintDocumentInfo info=new PrintDocumentInfo.Builder(jobName+".pdf")
                            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                            .setPageCount(1)
                            .build();
                    callback.onLayoutFinished(info,true);
                }

                @Override public void onWrite(PageRange[] pages,ParcelFileDescriptor destination,
                                              CancellationSignal cancellationSignal,WriteResultCallback callback) {
                    if(cancellationSignal.isCanceled()) {
                        callback.onWriteCancelled();
                        return;
                    }
                    try(FileInputStream input=new FileInputStream(queuedFile)) {
                        OutputStream output=new FileOutputStream(destination.getFileDescriptor());
                        byte[] buffer=new byte[8192];
                        int count;
                        while((count=input.read(buffer))!=-1) {
                            if(cancellationSignal.isCanceled()) {
                                callback.onWriteCancelled();
                                return;
                            }
                            output.write(buffer,0,count);
                        }
                        output.flush();
                        callback.onWriteFinished(new PageRange[]{PageRange.ALL_PAGES});
                    } catch(Exception error) {
                        callback.onWriteFailed("Could not send the cash memo to the selected printer.");
                    }
                }

                @Override public void onFinish() {
                    queuedFile.delete();
                }
            };
            printManager.print(jobName,adapter,attributes);
        } catch(Exception error) {
            if(printFile!=null)printFile.delete();
            Toast.makeText(activity,"Print setup failed: "+(error.getMessage()==null?"Choose a compatible Android printer service and try again.":error.getMessage()),Toast.LENGTH_LONG).show();
        }
    }

    private void addRecentRows(JSONArray rows,String type,String titleField,String subField,String amountField) {
        addRecentRowsTo(body,rows,type,titleField,subField,amountField);
    }

    private void addRecentRowsTo(LinearLayout target,JSONArray rows,String type,String titleField,String subField,String amountField) {
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.optJSONObject(i);if(row==null)continue;
            String sub=row.optString(subField,"");
            String amount=row.optString(amountField,"");
            if("total".equals(amountField)||"amount".equals(amountField))amount=money(row.optDouble(amountField));
            String label=row.optString(titleField,"Record");
            String detail=sub+" · "+amount+" · "+dateOf(row,type);
            addListRowTo(target,label,detail,pendingLabel(row),
                    searchIndex(label,detail,row.optString("invoice_no",""),row.optString("reference",""),row.optString("id","")));
        }
        if(rows.length()==0)empty("No records available offline yet. Connect once to download your workspace data.");
    }

    private boolean uiPreference(String key,boolean fallback) {
        return activity.getSharedPreferences("pt_global_preferences",Context.MODE_PRIVATE).getBoolean(key,fallback);
    }
    private boolean compactUiEnabled(){return uiPreference("compact_ui",false);}
    private boolean reducedMotionEnabled(){return uiPreference("reduced_motion",false);}
    private boolean hapticsEnabled(){return uiPreference("haptics_enabled",true);}

    private String sectionIcon(String page) {
        switch(page==null?"":page){
            case "customers": return "customer";
            case "invoices": return "memo";
            case "payments": return "payment";
            case "expenses": return "expense";
            case "products": return "product";
            case "warehouse": return "warehouse";
            case "suppliers": return "supplier";
            case "reports": return "chart";
            case "profile": return "profile";
            case "settings": return "settings";
            case "notifications": return "bell";
            case "game":
            case "game_snake":
            case "game_block":
            case "game_sort":
            case "game_word": return "game";
            default: return "home";
        }
    }

    private void animatePremiumEntrance(View view) {
        if(view==null)return;
        if(reducedMotionEnabled()){
            view.setAlpha(1f);view.setTranslationY(0f);return;
        }
        view.setAlpha(0f);view.setTranslationY(dp(7));
        view.animate().alpha(1f).translationY(0f).setDuration(190L).start();
    }

    private void addPremiumToggle(String title,String description,String key,boolean defaultValue) {
        LinearLayout card=new LinearLayout(activity);
        card.setOrientation(VERTICAL);
        card.setPadding(dp(13),dp(10),dp(13),dp(10));
        card.setBackground(gradient(Color.WHITE,0xFFF4F8FA,15,0xFFD9E4E9));
        LinearLayout top=new LinearLayout(activity);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView heading=new TextView(activity);
        heading.setText(title);heading.setTextColor(NAVY);heading.setTextSize(12);
        heading.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        top.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        CheckBox toggle=new CheckBox(activity);
        toggle.setText("On");toggle.setTextSize(10);toggle.setTextColor(0xFF315766);
        toggle.setButtonTintList(android.content.res.ColorStateList.valueOf(0xFF148A7E));
        toggle.setChecked(uiPreference(key,defaultValue));
        toggle.setContentDescription(title+" preference");
        top.addView(toggle,new LinearLayout.LayoutParams(-2,-2));
        card.addView(top);
        TextView note=new TextView(activity);
        note.setText(description);note.setTextColor(MUTED);note.setTextSize(9);
        note.setLineSpacing(dp(2),1f);
        LinearLayout.LayoutParams noteLp=new LinearLayout.LayoutParams(-1,-2);
        noteLp.topMargin=dp(2);card.addView(note,noteLp);
        toggle.setOnCheckedChangeListener((button,checked)->{
            activity.getSharedPreferences("pt_global_preferences",Context.MODE_PRIVATE)
                    .edit().putBoolean(key,checked).apply();
            Toast.makeText(activity,title+(checked?" enabled.":" disabled."),Toast.LENGTH_SHORT).show();
            render("settings");
        });
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.bottomMargin=dp(7);body.addView(card,lp);
    }

    private void heading(String title,String subtitle) {
        LinearLayout hero=new LinearLayout(activity);
        hero.setOrientation(VERTICAL);
        boolean gameMode=isGameSection(section);
        hero.setPadding(dp(gameMode?9:(compactUiEnabled()?12:16)),dp(gameMode?6:(compactUiEnabled()?11:15)),
                dp(gameMode?9:(compactUiEnabled()?12:16)),dp(gameMode?6:(compactUiEnabled()?10:14)));
        hero.setBackground(gradient(0xFF0A2238,0xFF17655F,18,0x88D7B36D));
        hero.setElevation(dp(4));

        LinearLayout top=new LinearLayout(activity);
        top.setGravity(Gravity.CENTER_VERTICAL);
        SmartIconView icon=new SmartIconView(activity,sectionIcon(section),0xFFFFDFA1,0x24FFFFFF);
        if(gameMode){
            icon.setIcon("arrow-left");
            boolean childGame = section != null && section.startsWith("game_");
            boolean gameOnly=isGamingOnly();
            icon.setVisibility(gameOnly&&"game".equals(section)?View.INVISIBLE:View.VISIBLE);
            icon.setContentDescription(childGame||gameOnly?"Back to PRIME TRADE Game Zone":"Back to PRIME TRADE workspace");
            icon.setOnClickListener(v -> render(childGame||gameOnly?"game":"dashboard"));
        }
        top.addView(icon,new LinearLayout.LayoutParams(dp(gameMode?40:43),dp(gameMode?40:43)));
        // Drop the Game Zone back/dashboard control slightly below the title baseline.
        if(gameMode) icon.setTranslationY(dp(4));
        LinearLayout copy=new LinearLayout(activity);
        copy.setOrientation(VERTICAL);
        LinearLayout.LayoutParams copyLp=new LinearLayout.LayoutParams(0,-2,1);
        copyLp.leftMargin=dp(10);top.addView(copy,copyLp);
        TextView kicker=new TextView(activity);
        kicker.setText(isGamingOnly()?"PRIME TRADE  /  GAME ZONE":"PRIME TRADE  /  ULTRA PRO WORKSPACE");
        kicker.setTextColor(0xFFFFDFA1);kicker.setTextSize(7.5f);
        kicker.setLetterSpacing(.13f);kicker.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        if(gameMode)kicker.setVisibility(View.GONE);
        TextView h=new TextView(activity);
        h.setText(title);h.setTextColor(Color.WHITE);h.setTextSize(gameMode?17:(compactUiEnabled()?19:21));
        h.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
        h.setMaxLines(gameMode?1:2);h.setEllipsize(android.text.TextUtils.TruncateAt.END);
        copy.addView(kicker);copy.addView(h);
        if(gameMode && "game".equals(section)) {
            top.addView(createGameMemoryHeaderAction());
        }
        hero.addView(top);
        TextView s=new TextView(activity);
        s.setText(subtitle);s.setTextColor(0xFFD8E7E8);s.setTextSize(10.5f);
        s.setLineSpacing(dp(2),1f);s.setMaxLines(3);
        if(gameMode)s.setVisibility(View.GONE);
        LinearLayout.LayoutParams subtitleLp=new LinearLayout.LayoutParams(-1,-2);
        subtitleLp.topMargin=dp(9);hero.addView(s,subtitleLp);
        TextView statusChip=new TextView(activity);
        statusChip.setText(androidOnline()?"●  ONLINE · OFFLINE-READY WORKSPACE":"●  OFFLINE MODE · LOCAL WORKSPACE");
        statusChip.setTextColor(0xFFFFE6B4);statusChip.setTextSize(7.5f);
        statusChip.setTypeface(Typeface.DEFAULT,Typeface.BOLD);statusChip.setLetterSpacing(.06f);
        statusChip.setBackground(round(0x22FFFFFF,20));
        statusChip.setPadding(dp(9),dp(5),dp(9),dp(5));
        if(gameMode)statusChip.setVisibility(View.GONE);
        LinearLayout.LayoutParams chipLp=new LinearLayout.LayoutParams(-2,-2);
        chipLp.topMargin=dp(9);hero.addView(statusChip,chipLp);
        LinearLayout.LayoutParams heroLp=new LinearLayout.LayoutParams(-1,-2);
        heroLp.bottomMargin=dp(gameMode?5:(compactUiEnabled()?10:15));body.addView(hero,heroLp);
        animatePremiumEntrance(hero);
    }

    /** Compact, always-visible Memory Unit shortcut in the PRIME ARCADE header. */
    private View createGameMemoryHeaderAction() {
        LinearLayout badge = new LinearLayout(activity);
        badge.setOrientation(VERTICAL);
        badge.setGravity(Gravity.CENTER);
        badge.setPadding(dp(5), dp(4), dp(5), dp(4));
        badge.setBackground(gradient(0xFF164657, 0xFF09283A, 12, 0x88D7BB82));
        badge.setElevation(dp(5));
        badge.setFocusable(true);
        badge.setClickable(true);

        View icon = createGameMemoryCoreIcon();
        badge.addView(icon, new LinearLayout.LayoutParams(dp(40), dp(40)));

        TextView label = new TextView(activity);
        label.setText("MEMORY UNIT");
        label.setTextColor(0xFFFFE7B6);
        label.setTextSize(6.5f);
        label.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        label.setLetterSpacing(.07f);
        label.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(-1, -2);
        labelLp.topMargin = dp(2);
        badge.addView(label, labelLp);
        badge.setContentDescription("Open PRIME TRADE Game Memory Unit. View secure save status and sync checkpoints.");
        badge.setOnClickListener(v -> showGameMemoryHeaderDialog());
        return badge;
    }

    private void showGameMemoryHeaderDialog() {
        int pendingCount = PrimeGameMemoryStore.pending(activity).length();
        String state = pendingCount > 0
                ? pendingCount + " encrypted checkpoint(s) are waiting to sync."
                : "No pending checkpoints. Your Game Memory Unit is ready for automatic secure sync when online.";
        String message = state
                + "\n\nYour player progress is shared through PRIME TRADE Official, with an encrypted Android queue and a private Owner archive. Business records and employee permissions remain separate.";
        new android.app.AlertDialog.Builder(activity)
                .setTitle("PRIME TRADE · GAME MEMORY UNIT")
                .setMessage(message)
                .setNegativeButton("CLOSE", null)
                .setPositiveButton("SYNC NOW", (dialog, which) -> {
                    PrimeGameMemorySync.enqueue(activity);
                    Toast.makeText(activity,
                            "Encrypted Game Memory sync has been queued.",
                            Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void cardTitle(String text) {
        LinearLayout row=new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        SmartIconView icon=new SmartIconView(activity,metricIcon(text),0xFF85602F,0xFFFFF1D5);
        row.addView(icon,new LinearLayout.LayoutParams(dp(30),dp(30)));
        TextView title=new TextView(activity);
        title.setText(text);title.setTextColor(NAVY);title.setTextSize(12.5f);
        title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        LinearLayout.LayoutParams titleLp=new LinearLayout.LayoutParams(-1,-2);
        titleLp.leftMargin=dp(8);row.addView(title,titleLp);
        View line=new View(activity);
        line.setBackground(gradient(0xFFD2A65D,0x00D2A65D,2,0));
        LinearLayout.LayoutParams lineLp=new LinearLayout.LayoutParams(dp(36),dp(2));
        lineLp.leftMargin=dp(8);row.addView(line,lineLp);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin=dp(compactUiEnabled()?8:12);lp.bottomMargin=dp(8);body.addView(row,lp);
    }

    private void metricGrid(String[][] metrics) {
        for(int i=0;i<metrics.length;i+=2){
            LinearLayout row=new LinearLayout(activity);
            row.setGravity(Gravity.CENTER_VERTICAL);
            for(int j=i;j<Math.min(i+2,metrics.length);j++){
                LinearLayout card=new LinearLayout(activity);
                card.setOrientation(VERTICAL);
                card.setPadding(dp(14),dp(13),dp(13),dp(14));
                card.setBackground(gradient(Color.WHITE,0xFFEEF6F4,18,0xFFBFD8D0));
                card.setElevation(dp(5));
                View accent=new View(activity);
                accent.setBackground(gradient(0xFF159C83,0xFFE0BA75,4,0));
                card.addView(accent,new LinearLayout.LayoutParams(-1,dp(3)));
                LinearLayout top=new LinearLayout(activity);
                top.setGravity(Gravity.CENTER_VERTICAL);
                TextView label=new TextView(activity);
                label.setText(metrics[j][0]);label.setTextColor(0xFF667C89);
                label.setTextSize(9);label.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
                label.setMaxLines(2);label.setEllipsize(android.text.TextUtils.TruncateAt.END);
                top.addView(label,new LinearLayout.LayoutParams(0,-2,1));
                SmartIconView icon=new SmartIconView(activity,metricIcon(metrics[j][0]),0xFF956D31,0xFFFFF3DC);
                top.addView(icon,new LinearLayout.LayoutParams(dp(32),dp(32)));
                LinearLayout.LayoutParams topLp=new LinearLayout.LayoutParams(-1,-2);
                topLp.topMargin=dp(7);card.addView(top,topLp);
                TextView value=new TextView(activity);
                value.setText(metrics[j][1]);value.setTextColor(NAVY);
                value.setTextSize(compactUiEnabled()?18:21);
                value.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
                value.setMaxLines(2);value.setEllipsize(android.text.TextUtils.TruncateAt.END);
                LinearLayout.LayoutParams valueLp=new LinearLayout.LayoutParams(-1,-2);
                valueLp.topMargin=dp(8);card.addView(value,valueLp);
                TextView foot=new TextView(activity);
                foot.setText("WORKSPACE SNAPSHOT");foot.setTextColor(0xFF8A9AA4);
                foot.setTextSize(7);foot.setLetterSpacing(.10f);
                LinearLayout.LayoutParams footLp=new LinearLayout.LayoutParams(-1,-2);
                footLp.topMargin=dp(4);card.addView(foot,footLp);
                LinearLayout.LayoutParams clp=new LinearLayout.LayoutParams(0,-2,1);
                if(j>i)clp.leftMargin=dp(8);row.addView(card,clp);
                animatePremiumEntrance(card);
            }
            LinearLayout.LayoutParams rlp=new LinearLayout.LayoutParams(-1,-2);
            rlp.bottomMargin=dp(9);body.addView(row,rlp);
        }
    }

    private String metricIcon(String label) {
        String v=String.valueOf(label).toLowerCase(java.util.Locale.ROOT);
        if(v.contains("sales")||v.contains("profit"))return "chart";
        if(v.contains("receiv")||v.contains("due"))return "payment";
        if(v.contains("order")||v.contains("invoice"))return "memo";
        if(v.contains("stock")||v.contains("product"))return "product";
        if(v.contains("customer"))return "customer";
        if(v.contains("payment")||v.contains("receipt"))return "payment";
        if(v.contains("expense"))return "expense";
        if(v.contains("sync"))return "sync";
        return "report";
    }

    private void addListRow(String title,String subtitle,String state) {
        addListRowTo(body,title,subtitle,state,searchIndex(title,subtitle,state));
    }

    private LinearLayout addListRowTo(LinearLayout parent,String title,String subtitle,String state,String index) {
        LinearLayout card=new LinearLayout(activity);card.setOrientation(VERTICAL);
        card.setTag(index==null?"":index);
        card.setPadding(dp(12),dp(10),dp(12),dp(10));
        card.setBackground(outlined(Color.WHITE,15,0xFFDDE5EB));card.setElevation(dp(2));
        TextView h=new TextView(activity);h.setText(title);h.setTextColor(NAVY);h.setTextSize(12);h.setTypeface(Typeface.DEFAULT,Typeface.BOLD);card.addView(h);
        TextView s=new TextView(activity);s.setText(subtitle);s.setTextColor(MUTED);s.setTextSize(10);
        LinearLayout.LayoutParams slp=new LinearLayout.LayoutParams(-1,-2);slp.topMargin=dp(4);card.addView(s,slp);
        if(state!=null&&!state.isEmpty()){
            TextView st=new TextView(activity);st.setText(state);st.setTextColor(state.startsWith("SYNC ERROR")?0xFFAD443C:0xFF8D6B32);st.setTextSize(9);st.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
            LinearLayout.LayoutParams stLp=new LinearLayout.LayoutParams(-1,-2);stLp.topMargin=dp(5);card.addView(st,stLp);
        }
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(8);parent.addView(card,lp);
        return card;
    }

    private String searchIndex(String... values) {
        StringBuilder index=new StringBuilder();
        if(values!=null)for(String value:values){
            if(value!=null&&!value.trim().isEmpty())index.append(value.trim()).append(' ');
        }
        return index.toString().toLowerCase(Locale.ROOT);
    }

    private LinearLayout searchableResults(String hint) {
        EditText search=new EditText(activity);
        search.setSingleLine(true);
        search.setTextSize(13);
        search.setHint(hint);
        search.setTag("pt_search_input:"+hint);
        search.setContentDescription(hint);
        search.setInputType(InputType.TYPE_CLASS_TEXT);
        search.setPadding(dp(13),dp(7),dp(13),dp(7));
        search.setBackground(outlined(Color.WHITE,12,0xFFDCE3EC));
        LinearLayout.LayoutParams searchLp=new LinearLayout.LayoutParams(-1,dp(48));
        searchLp.bottomMargin=dp(9);
        body.addView(search,searchLp);

        LinearLayout results=new LinearLayout(activity);
        results.setOrientation(VERTICAL);
        body.addView(results,new LinearLayout.LayoutParams(-1,-2));
        TextView noResults=new TextView(activity);
        noResults.setText("No matching records. Try a different search.");
        noResults.setTextColor(MUTED);
        noResults.setTextSize(11);
        noResults.setGravity(Gravity.CENTER);
        noResults.setPadding(dp(14),dp(18),dp(14),dp(18));
        noResults.setBackground(outlined(0xFFFBF7EE,12,0xFFEADFC9));
        noResults.setVisibility(View.GONE);
        search.addTextChangedListener(new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){
                String query=s==null?"":s.toString().trim().toLowerCase(Locale.ROOT);
                int matches=0;
                for(int i=0;i<results.getChildCount();i++){
                    View child=results.getChildAt(i);
                    String index=child.getTag() instanceof String?(String)child.getTag():"";
                    boolean visible=query.isEmpty()||index.contains(query);
                    child.setVisibility(visible?View.VISIBLE:View.GONE);
                    if(visible)matches++;
                }
                if(!query.isEmpty()&&matches==0){
                    if(noResults.getParent()==null)results.addView(noResults);
                    noResults.setVisibility(View.VISIBLE);
                }else{
                    noResults.setVisibility(View.GONE);
                    if(noResults.getParent()!=null)results.removeView(noResults);
                }
            }
            @Override public void afterTextChanged(Editable editable){}
        });
        return results;
    }

    private void empty(String message) {
        LinearLayout card=new LinearLayout(activity);
        card.setOrientation(VERTICAL);card.setGravity(Gravity.CENTER);
        card.setPadding(dp(18),dp(21),dp(18),dp(21));
        card.setBackground(gradient(0xFFFAFCFD,0xFFF0F6F7,16,0xFFD8E5E8));
        SmartIconView icon=new SmartIconView(activity,"report",0xFF8B6B38,0xFFFFF3DB);
        card.addView(icon,new LinearLayout.LayoutParams(dp(42),dp(42)));
        TextView text=new TextView(activity);
        text.setText(message);text.setTextColor(0xFF6F7F8B);text.setTextSize(10.5f);
        text.setGravity(Gravity.CENTER);text.setLineSpacing(dp(2),1f);
        LinearLayout.LayoutParams textLp=new LinearLayout.LayoutParams(-1,-2);
        textLp.topMargin=dp(9);card.addView(text,textLp);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin=dp(8);body.addView(card,lp);
        animatePremiumEntrance(card);
    }

    private String pendingLabel(JSONObject row) {
        String error=row.optString("sync_error",row.optString("last_sync_error","")).trim();
        String syncStatus=row.optString("sync_status",row.optString("local_sync_status","")).toLowerCase(Locale.ROOT);
        boolean pending=row.optBoolean("local_pending")||row.optLong("id")<0||syncStatus.contains("pending");
        if(error.isEmpty()&&!(syncStatus.contains("reject")||syncStatus.contains("conflict")||syncStatus.contains("failed"))&&!pending)return "";
        if(!error.isEmpty())return "SYNC ERROR · "+error;
        if(syncStatus.contains("reject")||syncStatus.contains("conflict")||syncStatus.contains("failed"))return "SYNC ERROR · "+syncStatus.toUpperCase(Locale.ROOT);
        return pending?"PENDING · Saved on phone":"";
    }

    private String dateOf(JSONObject row,String type) {
        String value=rowDate(row,type);
        return value.length()>=10?value.substring(0,10):value;
    }

    private double sumInRange(JSONArray rows,String field,String type,String from,String to) {
        double total=0;
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.optJSONObject(i);
            if(row==null)continue;
            String date=dateOf(row,type);
            if(isIsoDate(date)&&date.compareTo(from)>=0&&date.compareTo(to)<=0)total+=row.optDouble(field);
        }
        return total;
    }

    private boolean isIsoDate(String value) {
        if(value==null||!value.matches("\\d{4}-\\d{2}-\\d{2}"))return false;
        try{
            SimpleDateFormat format=dateFormat();
            ParsePosition position=new ParsePosition(0);
            Date parsed=format.parse(value,position);
            return parsed!=null&&position.getIndex()==value.length()&&format.format(parsed).equals(value);
        }catch(Exception ignored){return false;}
    }

    private String monthStartDate() {
        Calendar calendar=Calendar.getInstance(TimeZone.getTimeZone("Asia/Karachi"));
        calendar.set(Calendar.DAY_OF_MONTH,1);
        return dateFormat().format(calendar.getTime());
    }

    private double sum(JSONArray rows,String field) {
        double total=0;for(int i=0;i<rows.length();i++){JSONObject r=rows.optJSONObject(i);if(r!=null)total+=r.optDouble(field);}
        return total;
    }
    private String money(double value){return "PKR "+String.format(java.util.Locale.US,"%,.2f",value);}
    private String number(double value){return String.format(java.util.Locale.US,"%,.3f",value).replaceAll("\\.?0+$","");}

    private Button primaryButton(String label){
        Button b=actionButton(label);
        b.setTextColor(Color.WHITE);b.setTextSize(12);
        b.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
        b.setBackground(gradient(0xFF103849,0xFF167365,15,0xFFD6B16B));
        b.setElevation(dp(3));b.setPadding(dp(14),0,dp(14),0);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(compactUiEnabled()?44:49));
        lp.bottomMargin=dp(9);b.setLayoutParams(lp);return b;
    }
    private Button actionButton(String label){
        Button b=new Button(activity);b.setText(label);b.setTextSize(10.5f);b.setAllCaps(false);
        b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);b.setTextColor(0xFF244252);
        b.setBackground(gradient(0xFFFFFBF2,0xFFF0E2C5,14,0xFFE4D0A7));
        b.setElevation(dp(2));b.setPadding(dp(9),0,dp(9),0);
        b.setHapticFeedbackEnabled(hapticsEnabled());
        return b;
    }
    private Button smallButton(String label){
        Button b=actionButton(label);b.setTextSize(10);b.setTextColor(0xFF70552D);
        b.setBackground(outlined(0xFFFFF7E9,13,0xFFE9D8B8));return b;
    }

    private LinearLayout formBox(){
        LinearLayout box=new LinearLayout(activity);
        box.setOrientation(VERTICAL);
        box.setPadding(dp(compactUiEnabled()?9:12),dp(compactUiEnabled()?7:10),
                dp(compactUiEnabled()?9:12),dp(compactUiEnabled()?7:10));
        box.setBackground(gradient(0xFFFDFEFE,0xFFF3F7F9,16,0xFFD9E4EA));
        box.setElevation(dp(1));
        return box;
    }

    private EditText field(LinearLayout box,String hint,int inputType){
        EditText edit=new EditText(activity);
        edit.setSingleLine(true);
        edit.setTextSize(compactUiEnabled()?12:13);
        edit.setTextColor(NAVY);
        edit.setHintTextColor(0xFF8496A2);
        edit.setHint(hint);
        edit.setInputType(inputType);
        edit.setPadding(dp(13),0,dp(13),0);
        edit.setBackground(outlined(0xFFFCFEFF,14,0xFFD1DEE6));
        edit.setMinHeight(dp(compactUiEnabled()?46:51));
        edit.setSelectAllOnFocus(false);
        edit.setOnFocusChangeListener((view,focused)->{
            edit.setBackground(outlined(focused?0xFFF2FAF8:0xFFFCFEFF,12,
                    focused?0xFF188B7D:0xFFD1DEE6));
            view.setElevation(focused?dp(1):0f);
        });
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(compactUiEnabled()?46:50));
        lp.bottomMargin=dp(8);box.addView(edit,lp);
        return edit;
    }

    private void showForm(String title,LinearLayout form,String action,Runnable save) {
        LinearLayout shell=new LinearLayout(activity);
        shell.setOrientation(VERTICAL);
        shell.setPadding(dp(12),dp(10),dp(12),dp(7));
        shell.setBackground(outlined(Color.WHITE,18,0xFFE2E8E9));

        LinearLayout hero=new LinearLayout(activity);
        hero.setOrientation(VERTICAL);
        hero.setPadding(dp(14),dp(12),dp(14),dp(12));
        hero.setBackground(gradient(0xFF173744,0xFF28515A,14,0x55CBA568));
        TextView kicker=new TextView(activity);
        kicker.setText("PRIME TRADE  ·  SECURE DATA ENTRY");
        kicker.setTextColor(0xFFFFE2A2);
        kicker.setTextSize(8);
        kicker.setLetterSpacing(.13f);
        kicker.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        TextView heading=new TextView(activity);
        heading.setText(title);
        heading.setTextColor(Color.WHITE);
        heading.setTextSize(17);
        heading.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        TextView note=new TextView(activity);
        note.setText("Enter the details carefully. Your saved business record stays linked to this workspace.");
        note.setTextColor(0xFFD9E7FA);
        note.setTextSize(9);
        LinearLayout.LayoutParams headingLp=new LinearLayout.LayoutParams(-1,-2);
        headingLp.topMargin=dp(4);
        LinearLayout.LayoutParams noteLp=new LinearLayout.LayoutParams(-1,-2);
        noteLp.topMargin=dp(3);
        hero.addView(kicker);hero.addView(heading,headingLp);hero.addView(note,noteLp);
        shell.addView(hero);

        ScrollView scroll=new ScrollView(activity);
        scroll.setClipToPadding(false);
        scroll.setFillViewport(false);
        scroll.setPadding(0,dp(11),0,dp(4));
        scroll.addView(form);
        shell.addView(scroll,new LinearLayout.LayoutParams(-1,-2));

        AlertDialog dialog=new AlertDialog.Builder(activity).setView(shell)
                .setNegativeButton("Cancel",null).setPositiveButton(action,null).create();
        dialog.setOnShowListener(v->{
            Button positive=dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            positive.setTextColor(NAVY);positive.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
            positive.setBackground(gradient(0xFFE9CA8A,0xFFD0A45D,10,0xFFEFD9AA));
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(0xFF6F7E87);
            positive.setOnClickListener(b->{try{save.run();dialog.dismiss();}catch(Exception e){Toast.makeText(activity,e.getMessage(),Toast.LENGTH_LONG).show();}});
        });
        dialog.show();
        Window window=dialog.getWindow();
        if(window!=null){
            window.setBackgroundDrawable(round(Color.TRANSPARENT,18));
            int width=Math.min(activity.getResources().getDisplayMetrics().widthPixels-dp(28),dp(520));
            window.setLayout(width,-2);
        }
    }
    private void addCustomer() {
        if(isBusinessRecordReadOnly()){
            Toast.makeText(activity,"This rank is read-only for business records.",Toast.LENGTH_LONG).show();
            return;
        }
        if(!allowed("customers")){Toast.makeText(activity,"Your Owner has not enabled Customers access.",Toast.LENGTH_LONG).show();return;}
        LinearLayout box=formBox();
        cardTitleForForm(box,"CUSTOMER DETAILS");
        EditText name=field(box,"Customer / shop name *",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        EditText phone=field(box,"Phone number",InputType.TYPE_CLASS_PHONE);
        EditText email=field(box,"Email address",InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        EditText address=field(box,"Full address / area",InputType.TYPE_CLASS_TEXT);
        cardTitleForForm(box,"OPENING ACCOUNT");
        EditText opening=field(box,"Opening balance (PKR)",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);opening.setText("0");
        showForm("Add customer",box,"Save offline",()->{
            String n=text(name);if(n.isEmpty())throw new IllegalArgumentException("Customer name is required.");
            String phoneValue=text(phone),emailValue=text(email);
            String digits=phoneValue.replaceAll("[^0-9]","");
            if(!phoneValue.isEmpty()&&(digits.length()<7||digits.length()>15))throw new IllegalArgumentException("Enter a valid phone number with 7 to 15 digits.");
            if(!emailValue.isEmpty()&&!android.util.Patterns.EMAIL_ADDRESS.matcher(emailValue).matches())throw new IllegalArgumentException("Enter a valid customer email address.");
            double openingBalance=decimal(opening);
            if(openingBalance>0&&!allowed("payments"))throw new IllegalArgumentException("Your Owner has not enabled Payments access. Ask the Owner to enter the opening balance.");
            JSONObject body=new JSONObject();jsonPut(body,"name",n);jsonPut(body,"phone",phoneValue);jsonPut(body,"email",emailValue);jsonPut(body,"address",text(address));jsonPut(body,"opening_balance",openingBalance);
            long id=store.nextLocalId();JSONObject row=copyObject(body);jsonPut(row,"id",id);jsonPut(row,"created_at",today());
            enqueue("customers","customers",row,body,String.valueOf(id));
        });
    }

    private void scanBarcode(EditText target) { scanBarcode(target,null); }

    private void scanBarcode(EditText target,Runnable afterScan) {
        GmsBarcodeScannerOptions options=new GmsBarcodeScannerOptions.Builder()
                .setBarcodeFormats(
                        Barcode.FORMAT_EAN_13,Barcode.FORMAT_EAN_8,
                        Barcode.FORMAT_UPC_A,Barcode.FORMAT_UPC_E,
                        Barcode.FORMAT_CODE_128,Barcode.FORMAT_CODE_39,
                        Barcode.FORMAT_ITF,Barcode.FORMAT_QR_CODE,
                        Barcode.FORMAT_PDF417)
                .enableAutoZoom()
                .build();
        GmsBarcodeScanner scanner=GmsBarcodeScanning.getClient(activity,options);
        ModuleInstallClient installer=ModuleInstall.getClient(activity);
        Toast.makeText(activity,"Checking barcode scanner installation…",Toast.LENGTH_SHORT).show();
        installer.areModulesAvailable(scanner)
                .addOnSuccessListener(availability->{
                    if(availability.areModulesAvailable()){
                        launchBarcodeScanner(scanner,target,afterScan);
                    }else if(!androidOnline()){
                        Toast.makeText(activity,"The barcode scanner is not installed yet. Connect once to install it; after that, scanning can also work offline.",Toast.LENGTH_LONG).show();
                    }else{
                        installBarcodeScannerModule(installer,scanner,target,afterScan);
                    }
                })
                .addOnFailureListener(error->showBarcodeScannerSetupHelp(error));
    }

    private void installBarcodeScannerModule(ModuleInstallClient installer,GmsBarcodeScanner scanner,EditText target,Runnable afterScan) {
        TextView progressText=new TextView(activity);
        progressText.setText("Preparing the secure barcode scanner through Google Play services…");
        progressText.setTextColor(NAVY);
        progressText.setTextSize(12);
        progressText.setPadding(dp(6),dp(10),dp(6),dp(8));
        android.widget.ProgressBar progress=new android.widget.ProgressBar(activity,null,android.R.attr.progressBarStyleHorizontal);
        progress.setIndeterminate(true);
        LinearLayout box=new LinearLayout(activity);
        box.setOrientation(VERTICAL);
        box.setPadding(dp(12),dp(4),dp(12),dp(4));
        box.addView(progressText);
        box.addView(progress,new LinearLayout.LayoutParams(-1,dp(6)));
        AlertDialog dialog=new AlertDialog.Builder(activity)
                .setTitle("Installing barcode scanner")
                .setView(box)
                .setCancelable(false)
                .create();
        dialog.show();
        final boolean[] scanLaunched={false};
        Runnable closeDialog=()->{if(dialog.isShowing())dialog.dismiss();};
        Runnable scanOnce=()->{
            if(scanLaunched[0])return;
            scanLaunched[0]=true;
            closeDialog.run();
            launchBarcodeScanner(scanner,target,afterScan);
        };
        InstallStatusListener listener=new InstallStatusListener(){
            @Override public void onInstallStatusUpdated(ModuleInstallStatusUpdate update){
                activity.runOnUiThread(()->{
                    if(update.getProgressInfo()!=null){
                        long total=update.getProgressInfo().getTotalBytesToDownload();
                        long done=update.getProgressInfo().getBytesDownloaded();
                        int percent=total>0?(int)Math.min(100,(done*100L)/total):0;
                        progress.setIndeterminate(total<=0);
                        if(total>0)progress.setProgress(percent);
                        progressText.setText(total>0
                                ?"Downloading scanner component… "+percent+"%"
                                :"Preparing the scanner component…");
                    }
                    int state=update.getInstallState();
                    if(state==ModuleInstallStatusUpdate.InstallState.STATE_COMPLETED){
                        installer.unregisterListener(this);
                        installer.areModulesAvailable(scanner).addOnSuccessListener(check->{
                            if(check.areModulesAvailable())scanOnce.run();
                            else{closeDialog.run();showBarcodeScannerSetupHelp(new IllegalStateException("Google Play services finished the request but the scanner module is still unavailable."));}
                        }).addOnFailureListener(error->{closeDialog.run();showBarcodeScannerSetupHelp(error);});
                    }else if(state==ModuleInstallStatusUpdate.InstallState.STATE_FAILED||
                            state==ModuleInstallStatusUpdate.InstallState.STATE_CANCELED){
                        installer.unregisterListener(this);
                        closeDialog.run();
                        showBarcodeScannerSetupHelp(new IllegalStateException(
                                state==ModuleInstallStatusUpdate.InstallState.STATE_CANCELED
                                        ?"Barcode scanner installation was cancelled."
                                        :"Google Play services could not finish installing the scanner module."));
                    }
                });
            }
        };
        ModuleInstallRequest request=ModuleInstallRequest.newBuilder()
                .addApi(scanner)
                .setListener(listener)
                .build();
        installer.installModules(request)
                .addOnSuccessListener(result->{
                    if(result.areModulesAlreadyInstalled()){
                        installer.unregisterListener(listener);
                        scanOnce.run();
                    }else{
                        progressText.setText("Downloading the scanner component. Keep internet connected until it finishes…");
                    }
                })
                .addOnFailureListener(error->{
                    installer.unregisterListener(listener);
                    closeDialog.run();
                    showBarcodeScannerSetupHelp(error);
                });
    }

    private void launchBarcodeScanner(GmsBarcodeScanner scanner,EditText target,Runnable afterScan) {
        try{
            scanner.startScan()
                    .addOnSuccessListener(result->{
                        String value=result==null?null:result.getRawValue();
                        if(value!=null&&!value.trim().isEmpty()){
                            target.setText(value.trim());
                            target.setSelection(target.getText().length());
                            if(afterScan!=null)target.post(afterScan);
                            else Toast.makeText(activity,"Barcode / QR captured.",Toast.LENGTH_SHORT).show();
                        }else{
                            Toast.makeText(activity,"No readable value was found in this code. Try better light and keep the full code inside the frame.",Toast.LENGTH_LONG).show();
                        }
                    })
                    .addOnCanceledListener(()->Toast.makeText(activity,"Barcode scan cancelled.",Toast.LENGTH_SHORT).show())
                    .addOnFailureListener(this::showBarcodeScannerSetupHelp);
        }catch(Exception error){
            showBarcodeScannerSetupHelp(error);
        }
    }

    private void showBarcodeScannerSetupHelp(Exception error) {
        int availability=GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(activity);
        String detail;
        if(availability!=ConnectionResult.SUCCESS){
            detail="Google Play services is missing, disabled or needs an update ("+
                    GoogleApiAvailability.getInstance().getErrorString(availability)+").";
        }else{
            String reason=error==null?"":String.valueOf(error.getMessage());
            detail=reason.trim().isEmpty()
                    ?"Google Play services could not install or open the barcode scanning component."
                    :reason;
        }
        new AlertDialog.Builder(activity)
                .setTitle("Barcode scanner needs setup")
                .setMessage(detail+"\n\nKeep internet on, update Google Play services from Play Store, then tap Scan barcode / QR again. PRIME TRADE does not need camera permission for this scanner.")
                .setPositiveButton("Update Google Play services",(dialog,which)->{
                    try{activity.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("market://details?id=com.google.android.gms")));}
                    catch(Exception ignored){
                        try{activity.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://play.google.com/store/apps/details?id=com.google.android.gms")));}
                        catch(Exception openError){Toast.makeText(activity,"Open Play Store and update Google Play services manually.",Toast.LENGTH_LONG).show();}
                    }
                })
                .setNegativeButton("Close",null)
                .show();
    }

    private void addProduct() {
        if(isBusinessRecordReadOnly()){
            Toast.makeText(activity,"This rank is read-only for business records.",Toast.LENGTH_LONG).show();
            return;
        }
        if(!allowed("products")){Toast.makeText(activity,"Menu Editor access has not been enabled for this account.",Toast.LENGTH_LONG).show();return;}
        LinearLayout box=formBox();
        EditText name=field(box,"Product name *",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        EditText sku=field(box,"SKU / product code",InputType.TYPE_CLASS_TEXT);
        EditText barcode=field(box,"Barcode / QR value",InputType.TYPE_CLASS_TEXT);
        Button scan=actionButton("Scan barcode / QR");
        LinearLayout.LayoutParams scanParams=new LinearLayout.LayoutParams(-1,dp(44));
        scanParams.bottomMargin=dp(7);
        box.addView(scan,scanParams);
        scan.setOnClickListener(v->scanBarcode(barcode));
        EditText category=field(box,"Category",InputType.TYPE_CLASS_TEXT);
        EditText purchase=field(box,"Purchase price (PKR)",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);purchase.setText("0");
        EditText sale=field(box,"Sale price (PKR)",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);sale.setText("0");
        EditText stock=field(box,"Opening stock quantity",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);stock.setText("0");
        EditText unit=field(box,"Unit (piece / kg / carton)",InputType.TYPE_CLASS_TEXT);unit.setText("piece");
        showForm("Add product",box,"Save offline",()->{
            String n=text(name);if(n.isEmpty())throw new IllegalArgumentException("Product name is required.");
            JSONObject body=new JSONObject();jsonPut(body,"name",n);jsonPut(body,"sku",text(sku));jsonPut(body,"barcode",text(barcode));jsonPut(body,"category",text(category));jsonPut(body,"purchase_price",decimal(purchase));jsonPut(body,"sale_price",decimal(sale));jsonPut(body,"stock_quantity",decimal(stock));jsonPut(body,"unit",text(unit).isEmpty()?"piece":text(unit));jsonPut(body,"reorder_level",0);
            long id=store.nextLocalId();JSONObject row=copyObject(body);jsonPut(row,"id",id);
            enqueue("products","products",row,body,String.valueOf(id));
        });
    }
    private void addExpense() {
        if(isBusinessRecordReadOnly()){
            Toast.makeText(activity,"This rank is read-only for business records.",Toast.LENGTH_LONG).show();
            return;
        }
        if(!allowed("expenses")){Toast.makeText(activity,"Your Owner has not enabled Expenses access.",Toast.LENGTH_LONG).show();return;}
        LinearLayout box=formBox();
        EditText title=field(box,"Expense title *",InputType.TYPE_CLASS_TEXT);
        TextView categoryLabel=new TextView(activity);categoryLabel.setText("EXPENSE CATEGORY");categoryLabel.setTextColor(MUTED);categoryLabel.setTextSize(9);categoryLabel.setTypeface(Typeface.DEFAULT,Typeface.BOLD);box.addView(categoryLabel);
        Spinner category=new Spinner(activity);category.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,new String[]{"General","Raw Material","Fuel / Energy","Transport","Utilities","Rent","Salary","Packaging","Marketing","Other"}));box.addView(category,new LinearLayout.LayoutParams(-1,dp(44)));
        EditText amount=field(box,"Amount (PKR) *",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        EditText date=field(box,"Date (YYYY-MM-DD)",InputType.TYPE_CLASS_DATETIME);date.setText(today());
        TextView methodLabel=new TextView(activity);methodLabel.setText("PAYMENT METHOD");methodLabel.setTextColor(MUTED);methodLabel.setTextSize(9);methodLabel.setTypeface(Typeface.DEFAULT,Typeface.BOLD);box.addView(methodLabel);
        Spinner method=paymentMethodSpinner(box);
        EditText note=field(box,"Note",InputType.TYPE_CLASS_TEXT);
        final long[] proofId={0};
        TextView proofStatus=new TextView(activity);proofStatus.setText("Cash expenses need no slip. Every non-cash expense requires the original payment receipt.");proofStatus.setTextColor(MUTED);proofStatus.setTextSize(9);box.addView(proofStatus);
        Button attachProof=actionButton("Attach expense payment receipt");
        box.addView(attachProof,new LinearLayout.LayoutParams(-1,dp(42)));
        attachProof.setOnClickListener(v->{
            if(!androidOnline()){Toast.makeText(activity,"Connect to the internet to upload the expense receipt.",Toast.LENGTH_LONG).show();return;}
            documentUploadAction.upload("expense_receipt",(documentId,error)->{
                if(error!=null&&!error.isEmpty()){Toast.makeText(activity,error,Toast.LENGTH_LONG).show();return;}
                proofId[0]=documentId;proofStatus.setText("Original expense receipt uploaded securely.");proofStatus.setTextColor(0xFF18734A);
            });
        });
        showForm("Add expense",box,"Save expense",()->{
            String t=text(title);double a=decimal(amount);if(t.isEmpty()||a<=0)throw new IllegalArgumentException("Expense title and amount are required.");
            String expenseMethod=String.valueOf(method.getSelectedItem());
            boolean onlineExpense=!expenseMethod.equalsIgnoreCase("cash");
            if(onlineExpense&&(!androidOnline()||proofId[0]<=0))throw new IllegalArgumentException("Upload the original bank / wallet receipt before saving a non-cash expense.");
            String expenseDate=dateOrToday(text(date));
            JSONObject body=new JSONObject();jsonPut(body,"title",t);jsonPut(body,"category",String.valueOf(category.getSelectedItem()));jsonPut(body,"amount",a);jsonPut(body,"method",expenseMethod);jsonPut(body,"expense_date",expenseDate);jsonPut(body,"note",text(note));
            if(onlineExpense){
                jsonPut(body,"document_id",proofId[0]);
                remoteAction.request("/api/data?type=expenses","POST",body,(response,error)->{
                    if(error!=null&&!error.isEmpty()){Toast.makeText(activity,"Expense was not saved: "+error,Toast.LENGTH_LONG).show();return;}
                    Toast.makeText(activity,"Expense and original payment receipt saved in PRIME TRADE Official.",Toast.LENGTH_LONG).show();syncAction.run();render(section);
                });
                return;
            }
            long id=store.nextLocalId();JSONObject row=copyObject(body);jsonPut(row,"id",id);
            enqueue("expenses","expenses",row,body,String.valueOf(id));
        });
    }

    private double queuedPaymentAmount(String invoiceNo) {
        if(invoiceNo==null||invoiceNo.trim().isEmpty())return 0;
        double reserved=0;
        for(OfflineStore.Pending item:store.getPending()){
            if(!"payments".equals(item.type))continue;
            if(invoiceNo.equalsIgnoreCase(item.body.optString("invoice_no","").trim())){
                reserved+=item.body.optDouble("amount",0);
            }
        }
        return reserved;
    }
    private void addPayment() {
        if(isBusinessRecordReadOnly()){
            Toast.makeText(activity,"This rank is read-only for business records.",Toast.LENGTH_LONG).show();
            return;
        }
        if(!allowed("payments")){Toast.makeText(activity,"Your Owner has not enabled Payments access.",Toast.LENGTH_LONG).show();return;}
        JSONArray savedInvoices=sortedNewestFirst(store.rows("invoices"),"invoices");
        List<JSONObject> unpaid=new ArrayList<>();
        List<String> invoiceLabels=new ArrayList<>();
        invoiceLabels.add("Account payment · no invoice link");
        for(int i=0;i<savedInvoices.length();i++){
            JSONObject invoice=savedInvoices.optJSONObject(i);if(invoice==null)continue;
            double balance=Math.max(0,invoice.optDouble("total")-invoice.optDouble("paid_amount")-queuedPaymentAmount(invoice.optString("invoice_no")));
            if(balance>0){
                unpaid.add(invoice);
                invoiceLabels.add(invoice.optString("invoice_no","Invoice")+" · "+invoice.optString("customer_name","Customer")+" · Due "+money(balance));
            }
        }
        LinearLayout box=formBox();
        TextView pickerLabel=new TextView(activity);pickerLabel.setText("LINK PAYMENT TO SAVED INVOICE");pickerLabel.setTextColor(MUTED);pickerLabel.setTextSize(9);pickerLabel.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        box.addView(pickerLabel);
        Spinner invoicePicker=new Spinner(activity);
        invoicePicker.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,invoiceLabels));
        box.addView(invoicePicker,new LinearLayout.LayoutParams(-1,dp(48)));
        EditText customer=field(box,"Customer / account name *",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        EditText amount=field(box,"Amount received (PKR) *",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        TextView methodLabel=new TextView(activity);methodLabel.setText("PAYMENT METHOD");methodLabel.setTextColor(MUTED);methodLabel.setTextSize(9);methodLabel.setTypeface(Typeface.DEFAULT,Typeface.BOLD);box.addView(methodLabel);
        Spinner method=paymentMethodSpinner(box);
        EditText date=field(box,"Payment date (YYYY-MM-DD)",InputType.TYPE_CLASS_DATETIME);date.setText(today());
        final long[] proofId={0};
        TextView proofStatus=new TextView(activity);proofStatus.setText("Cash does not need a slip. Every non-cash payment needs its original bank / wallet receipt.");proofStatus.setTextColor(MUTED);proofStatus.setTextSize(9);box.addView(proofStatus);
        Button attachProof=actionButton("Attach bank / wallet payment slip");
        box.addView(attachProof,new LinearLayout.LayoutParams(-1,dp(42)));
        attachProof.setOnClickListener(v->{
            if(!androidOnline()){Toast.makeText(activity,"Connect to the internet to upload the online payment slip.",Toast.LENGTH_LONG).show();return;}
            documentUploadAction.upload("customer_payment_proof",(documentId,error)->{
                if(error!=null&&!error.isEmpty()){Toast.makeText(activity,error,Toast.LENGTH_LONG).show();return;}
                proofId[0]=documentId;proofStatus.setText("Original payment slip uploaded securely.");proofStatus.setTextColor(0xFF18734A);
            });
        });
        invoicePicker.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(android.widget.AdapterView<?> parent,View view,int position,long id){
                if(position>0&&position<=unpaid.size()){
                    JSONObject invoice=unpaid.get(position-1);
                    customer.setText(invoice.optString("customer_name",""));
                    double balance=Math.max(0,invoice.optDouble("total")-invoice.optDouble("paid_amount")-queuedPaymentAmount(invoice.optString("invoice_no")));
                    amount.setText(String.valueOf(balance));
                }
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent){}
        });
        showForm("Record customer payment",box,"Save offline",()->{
            String name=text(customer);double a=decimal(amount);
            if(name.isEmpty()||a<=0)throw new IllegalArgumentException("Customer and amount greater than zero are required.");
            String paymentMethod=String.valueOf(method.getSelectedItem());
            boolean onlinePayment=!paymentMethod.equalsIgnoreCase("cash");
            if(onlinePayment&&(!androidOnline()||proofId[0]<=0))throw new IllegalArgumentException("Every non-cash payment needs its original bank / wallet slip uploaded before saving.");
            JSONObject body=new JSONObject();jsonPut(body,"customer_name",name);jsonPut(body,"amount",a);jsonPut(body,"method",paymentMethod);jsonPut(body,"payment_date",dateOrToday(text(date)));if(onlinePayment)jsonPut(body,"document_id",proofId[0]);
            JSONObject linked=null;int selected=invoicePicker.getSelectedItemPosition();
            if(selected>0&&selected<=unpaid.size()){
                linked=unpaid.get(selected-1);
                double remaining=Math.max(0,linked.optDouble("total")-linked.optDouble("paid_amount")-queuedPaymentAmount(linked.optString("invoice_no")));
                if(a>remaining)throw new IllegalArgumentException("Payment cannot exceed the selected invoice balance of "+money(remaining)+".");
                jsonPut(body,"invoice_no",linked.optString("invoice_no"));
                jsonPut(body,"customer_name",linked.optString("customer_name",name));
            }
            if(onlinePayment){
                remoteAction.request("/api/data?type=payments","POST",body,(response,error)->{
                    if(error!=null&&!error.isEmpty()){Toast.makeText(activity,"Payment was not saved: "+error,Toast.LENGTH_LONG).show();return;}
                    Toast.makeText(activity,"Online payment and proof saved in PRIME TRADE Official.",Toast.LENGTH_LONG).show();
                    syncAction.run();render(section);
                });
                return;
            }
            long id=store.nextLocalId();JSONObject row=copyObject(body);jsonPut(row,"id",id);
            enqueue("payments","payments",row,body,String.valueOf(id));
        });
    }

    private static final class InvoiceTaxInput {
        final LinearLayout card;final EditText name,value;final Spinner method;
        InvoiceTaxInput(LinearLayout card,EditText name,Spinner method,EditText value){this.card=card;this.name=name;this.method=method;this.value=value;}
    }

    private void refreshInvoiceDraftSummary(LinearLayout lineHost,LinearLayout taxHost,EditText discount,EditText paid,TextView summary){
        double subtotal=0,additionalTax=0;boolean taxValid=true;int activeItems=0;
        for(int i=0;i<lineHost.getChildCount();i++){
            View child=lineHost.getChildAt(i);
            if(!(child instanceof LinearLayout))continue;
            LinearLayout card=(LinearLayout)child;
            if(card.getChildCount()<7)continue;
            View qView=card.getChildAt(5),rateView=card.getChildAt(6);
            if(!(qView instanceof EditText)||!(rateView instanceof EditText))continue;
            double quantity=decimal((EditText)qView),rate=decimal((EditText)rateView);
            if(quantity>0&&rate>0){subtotal+=PrimeInvoiceUnitMath.lineTotal(quantity,rate);activeItems++;}
        }
        subtotal=Math.round(subtotal*100.0)/100.0;
        double taxableBeforeDiscount=Math.max(0,subtotal-Math.max(0,decimal(discount)));
        for(int i=0;i<taxHost.getChildCount();i++){
            View child=taxHost.getChildAt(i);
            if(!(child instanceof LinearLayout))continue;
            LinearLayout card=(LinearLayout)child;
            if(card.getChildCount()<4)continue;
            View nameView=card.getChildAt(1),methodView=card.getChildAt(2),valueView=card.getChildAt(3);
            if(!(nameView instanceof EditText)||!(methodView instanceof Spinner)||!(valueView instanceof EditText))continue;
            String label=text((EditText)nameView),raw=text((EditText)valueView);
            if(label.isEmpty()&&raw.isEmpty())continue;
            if(label.isEmpty()||raw.isEmpty()){taxValid=false;continue;}
            double amount=decimal((EditText)valueView);
            if(((Spinner)methodView).getSelectedItemPosition()==0){
                if(amount>100){taxValid=false;continue;}
                additionalTax+=taxableBeforeDiscount*amount/100.0;
            }else additionalTax+=amount;
        }
        additionalTax=Math.round(additionalTax*100.0)/100.0;
        double discountValue=Math.max(0,Math.min(subtotal,decimal(discount)));
        double taxableBase=Math.max(0,subtotal-discountValue);
        double posTax=posTaxEnabled?posTaxAmount:0;
        double taxTotal=Math.round((additionalTax+posTax)*100.0)/100.0;
        double total=Math.round((taxableBase+taxTotal)*100.0)/100.0;
        double received=Math.max(0,decimal(paid)),balance=Math.max(0,total-received);
        String taxLabel=taxValid?money(taxTotal):"Check tax entries";
        summary.setText("LIVE CASH MEMO PREVIEW  ·  "+activeItems+" item line(s)\n"+
                "Subtotal: "+money(subtotal)+"    Discount: "+money(discountValue)+"\n"+
                "Additional tax: "+money(additionalTax)+"    POS Tax: "+money(posTax)+"\n"+
                "TAX TOTAL: "+taxLabel+"\n"+
                "GRAND TOTAL: "+money(total)+"\n"+
                "Received: "+money(received)+"    BALANCE DUE: "+money(balance));
    }

    private void wireDraftSummaryWatcher(EditText field,LinearLayout lineHost,LinearLayout taxHost,EditText discount,EditText paid,TextView summary){
        field.addTextChangedListener(new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){refreshInvoiceDraftSummary(lineHost,taxHost,discount,paid,summary);}
            @Override public void afterTextChanged(Editable editable){}
        });
    }

    private void addInvoiceTaxLine(LinearLayout host,List<InvoiceTaxInput> lines){
        if(lines.size()>=8){Toast.makeText(activity,"A cash memo can contain up to 8 taxes / levies.",Toast.LENGTH_LONG).show();return;}
        LinearLayout card=formBox();
        TextView label=new TextView(activity);label.setText("TAX / LEVY "+(lines.size()+1));label.setTextColor(NAVY);label.setTypeface(Typeface.DEFAULT,Typeface.BOLD);label.setTextSize(9);card.addView(label);
        EditText name=field(card,"Tax name (e.g. Fuel Tax / GST)",InputType.TYPE_CLASS_TEXT);
        Spinner method=new Spinner(activity);method.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,new String[]{"Percentage (%)","Fixed PKR amount"}));card.addView(method,new LinearLayout.LayoutParams(-1,dp(42)));
        EditText value=field(card,"Tax value",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        Button remove=actionButton("Remove tax / levy");
        InvoiceTaxInput input=new InvoiceTaxInput(card,name,method,value);
        Runnable updater=host.getTag() instanceof Runnable?(Runnable)host.getTag():null;
        TextWatcher taxWatcher=new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){if(updater!=null)updater.run();}
            @Override public void afterTextChanged(Editable editable){}
        };
        name.addTextChangedListener(taxWatcher);value.addTextChangedListener(taxWatcher);
        method.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(android.widget.AdapterView<?> parent,View view,int position,long id){if(updater!=null)updater.run();}
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent){}
        });
        remove.setOnClickListener(v->{lines.remove(input);host.removeView(card);for(int i=0;i<lines.size();i++){View first=lines.get(i).card.getChildAt(0);if(first instanceof TextView)((TextView)first).setText("TAX / LEVY "+(i+1));}if(updater!=null)updater.run();});
        card.addView(remove,new LinearLayout.LayoutParams(-1,dp(36)));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(7);host.addView(card,lp);lines.add(input);
        if(updater!=null)updater.run();
    }

    private boolean addInvoiceProductByLookup(String query,List<JSONObject> products,LinearLayout host,List<InvoiceLineInput> lines){
        String q=query==null?"":query.trim().toLowerCase(Locale.ROOT);
        if(q.isEmpty()){Toast.makeText(activity,"Scan a barcode or enter a product name / SKU.",Toast.LENGTH_SHORT).show();return false;}
        List<Integer> matches=new ArrayList<>();
        for(int i=0;i<products.size();i++){
            JSONObject p=products.get(i);
            if(q.equals(p.optString("barcode","").trim().toLowerCase(Locale.ROOT))||q.equals(p.optString("sku","").trim().toLowerCase(Locale.ROOT)))matches.add(i);
        }
        if(matches.isEmpty())for(int i=0;i<products.size();i++)if(q.equals(products.get(i).optString("name","").trim().toLowerCase(Locale.ROOT)))matches.add(i);
        if(matches.isEmpty())for(int i=0;i<products.size();i++){
            JSONObject p=products.get(i);
            if(p.optString("name","").toLowerCase(Locale.ROOT).contains(q)||p.optString("sku","").toLowerCase(Locale.ROOT).contains(q)||p.optString("barcode","").toLowerCase(Locale.ROOT).contains(q))matches.add(i);
        }
        if(matches.size()!=1){
            Toast.makeText(activity,matches.isEmpty()?"No product matched. Add it to Products first.":"Multiple products matched. Enter the exact barcode or SKU.",Toast.LENGTH_LONG).show();
            return false;
        }
        int productIndex=matches.get(0);JSONObject product=products.get(productIndex);
        double available=availableStock(product);
        if(available<=0){Toast.makeText(activity,product.optString("name")+" has no available stock.",Toast.LENGTH_LONG).show();return false;}
        double requested=0;InvoiceLineInput existing=null;
        for(InvoiceLineInput line:lines){
            if(line.product.getSelectedItemPosition()==productIndex+1){requested+=decimal(line.quantity);if(existing==null)existing=line;}
        }
        if(requested+1d>available+0.000001d){
            Toast.makeText(activity,"Stock limit reached for "+product.optString("name")+". Available: "+number(available)+".",Toast.LENGTH_LONG).show();
            return false;
        }
        if(existing!=null){existing.quantity.setText(number(requested+1d));}
        else{
            InvoiceLineInput target=null;
            for(InvoiceLineInput line:lines)if(line.product.getSelectedItemPosition()==0&&text(line.customName).isEmpty()&&text(line.rate).isEmpty()){target=line;break;}
            if(target==null){addInvoiceLine(host,products,lines);target=lines.get(lines.size()-1);}
            target.product.setSelection(productIndex+1);
        }
        Toast.makeText(activity,product.optString("name")+(existing!=null?" · quantity increased":" added to cash memo"),Toast.LENGTH_SHORT).show();
        return true;
    }

    private String invoiceLineUnit(InvoiceLineInput input,List<JSONObject> products){
        int position=input.product.getSelectedItemPosition();
        if(position>0&&position<=products.size())return PrimeInvoiceUnitMath.normalizeUnit(products.get(position-1).optString("unit","piece"));
        Object selected=input.unit.getSelectedItem();
        return PrimeInvoiceUnitMath.normalizeUnit(selected==null?"piece":String.valueOf(selected));
    }

    private void refreshInvoiceLineUnitUi(InvoiceLineInput input,List<JSONObject> products,Runnable updater){
        int position=input.product.getSelectedItemPosition();
        boolean savedProduct=position>0&&position<=products.size();
        String unit=invoiceLineUnit(input,products);
        input.unit.setVisibility(savedProduct?View.GONE:View.VISIBLE);
        input.rate.setHint("Sale rate per "+unit+" (PKR) *");
        if(savedProduct){
            JSONObject product=products.get(position-1);
            input.unitHint.setText("STOCK UNIT · "+unit.toUpperCase(Locale.ROOT)+"  ·  AVAILABLE "+number(availableStock(product))+" "+unit);
        }else{
            input.unitHint.setText("CUSTOM ITEM · NO STOCK DEDUCTION  ·  PRICE PER "+unit.toUpperCase(Locale.ROOT));
        }
        input.quantityShortcuts.removeAllViews();
        double[] quantities=PrimeInvoiceUnitMath.quickQuantities(unit);
        String[] labels=PrimeInvoiceUnitMath.quickLabels(unit);
        for(int i=0;i<quantities.length;i++){
            final double preset=quantities[i];
            Button chip=new Button(activity);
            chip.setText(labels[i]);chip.setTextSize(8);chip.setAllCaps(false);
            chip.setTextColor(0xFF28695F);chip.setMinHeight(dp(28));chip.setMinWidth(0);
            chip.setPadding(dp(3),0,dp(3),0);
            chip.setBackground(outlined(0xFFF3FAF7,8,0xFFD6E7E2));
            LinearLayout.LayoutParams chipLp=new LinearLayout.LayoutParams(0,dp(31),1f);
            if(i>0)chipLp.leftMargin=dp(4);
            input.quantityShortcuts.addView(chip,chipLp);
            chip.setOnClickListener(v->{input.quantity.setText(number(preset));if(updater!=null)updater.run();});
            chip.setContentDescription("Set quantity to "+labels[i]+" for unit "+unit);
        }
    }

    private void addInvoiceLine(LinearLayout host,List<JSONObject> products,List<InvoiceLineInput> lines){
        if(lines.size()>=100){
            Toast.makeText(activity,"An invoice can contain up to 100 items.",Toast.LENGTH_LONG).show();
            return;
        }
        LinearLayout card=formBox();
        TextView heading=new TextView(activity);
        heading.setText("ITEM "+(lines.size()+1));
        heading.setTextColor(NAVY);heading.setTypeface(Typeface.DEFAULT,Typeface.BOLD);heading.setTextSize(10);
        card.addView(heading);
        List<String> labels=new ArrayList<>();labels.add("Custom / non-stock item");
        for(JSONObject product:products){
            String stockUnit=PrimeInvoiceUnitMath.normalizeUnit(product.optString("unit","piece"));
            labels.add(product.optString("name","Product")+" · Available "+number(availableStock(product))+" "+stockUnit);
        }
        Spinner picker=new Spinner(activity);
        picker.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,labels));
        card.addView(picker,new LinearLayout.LayoutParams(-1,dp(46)));
        EditText name=field(card,"Custom item name (when not selecting a product)",InputType.TYPE_CLASS_TEXT);
        EditText barcode=field(card,"Product barcode / SKU (optional)",InputType.TYPE_CLASS_TEXT);
        Button scan=actionButton("Scan barcode / QR");
        LinearLayout.LayoutParams scanLp=new LinearLayout.LayoutParams(-1,dp(42));
        scanLp.bottomMargin=dp(6);card.addView(scan,scanLp);
        scan.setOnClickListener(v->scanBarcode(barcode));
        barcode.addTextChangedListener(new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){
                String code=s==null?"":s.toString().trim();if(code.isEmpty())return;
                for(int i=0;i<products.size();i++){
                    JSONObject product=products.get(i);
                    if(code.equalsIgnoreCase(product.optString("barcode","").trim())||code.equalsIgnoreCase(product.optString("sku","").trim())){
                        picker.setSelection(i+1);return;
                    }
                }
            }
            @Override public void afterTextChanged(Editable editable){}
        });
        // Keep quantity/rate at child positions 5 and 6 for the existing live-draft calculator.
        EditText quantity=field(card,"Quantity *",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);quantity.setText("1");
        EditText rate=field(card,"Sale rate per unit (PKR) *",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        TextView unitHint=new TextView(activity);unitHint.setTextColor(MUTED);unitHint.setTextSize(8);
        LinearLayout.LayoutParams unitHintLp=new LinearLayout.LayoutParams(-1,-2);unitHintLp.topMargin=dp(3);card.addView(unitHint,unitHintLp);
        Spinner unit=new Spinner(activity);
        String[] units={"piece","kg","g","litre","ml","pack","box","dozen","bottle"};
        unit.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,units));
        LinearLayout.LayoutParams unitLp=new LinearLayout.LayoutParams(-1,dp(42));unitLp.topMargin=dp(4);card.addView(unit,unitLp);
        LinearLayout quantityShortcuts=new LinearLayout(activity);quantityShortcuts.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams shortcutLp=new LinearLayout.LayoutParams(-1,-2);shortcutLp.topMargin=dp(5);card.addView(quantityShortcuts,shortcutLp);
        InvoiceLineInput input=new InvoiceLineInput(card,picker,unit,name,quantity,rate,unitHint,quantityShortcuts);
        Runnable updater=host.getTag() instanceof Runnable?(Runnable)host.getTag():null;
        picker.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(android.widget.AdapterView<?> parent,View view,int position,long id){
                if(position>0&&position<=products.size()){
                    JSONObject product=products.get(position-1);name.setText(product.optString("name",""));
                    rate.setText(String.valueOf(product.optDouble("sale_price")));
                }
                refreshInvoiceLineUnitUi(input,products,updater);if(updater!=null)updater.run();
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent){}
        });
        unit.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(android.widget.AdapterView<?> parent,View view,int position,long id){
                refreshInvoiceLineUnitUi(input,products,updater);if(updater!=null)updater.run();
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent){}
        });
        TextWatcher draftWatcher=new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){if(updater!=null)updater.run();}
            @Override public void afterTextChanged(Editable editable){}
        };
        name.addTextChangedListener(draftWatcher);quantity.addTextChangedListener(draftWatcher);rate.addTextChangedListener(draftWatcher);
        Button remove=actionButton("Remove this item");
        remove.setOnClickListener(v->{
            if(lines.size()<=1){Toast.makeText(activity,"An invoice needs at least one item.",Toast.LENGTH_SHORT).show();return;}
            lines.remove(input);host.removeView(card);
            for(int i=0;i<lines.size();i++)((TextView)lines.get(i).card.getChildAt(0)).setText("ITEM "+(i+1));
            if(updater!=null)updater.run();
        });
        card.addView(remove,new LinearLayout.LayoutParams(-1,dp(40)));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(9);
        host.addView(card,lp);lines.add(input);
        refreshInvoiceLineUnitUi(input,products,updater);if(updater!=null)updater.run();
    }

    private void addInvoice() {
        if(isBusinessRecordReadOnly()){
            Toast.makeText(activity,"This rank is read-only for business records.",Toast.LENGTH_LONG).show();
            return;
        }
        if(!androidOnline()){buildInvoiceForm();return;}
        remoteAction.request("/api/workspace-settings","GET",null,(data,error)->{
            if(data!=null){
                JSONObject settings=data.optJSONObject("settings");
                if(settings!=null){
                    posTaxEnabled=settings.optBoolean("pos_tax_enabled",settings.optBoolean("pus_tax_enabled",true));
                    posTaxAmount=Math.max(0,Math.round(settings.optDouble("pos_tax_amount",settings.optDouble("pus_tax_amount",1.0))*100.0)/100.0);
                    activity.getSharedPreferences("pt_workspace_settings",Context.MODE_PRIVATE).edit()
                            .putBoolean("pos_tax_enabled",posTaxEnabled).putFloat("pos_tax_amount",(float)posTaxAmount).apply();
                }
            }
            buildInvoiceForm();
        });
    }

    private void buildInvoiceForm() {
        if(isBusinessRecordReadOnly()){
            Toast.makeText(activity,"This rank is read-only for business records.",Toast.LENGTH_LONG).show();
            return;
        }
        if(!allowed("cash_memos")){Toast.makeText(activity,"Your Owner has not enabled Cash Memos access.",Toast.LENGTH_LONG).show();return;}
        JSONArray cachedProducts=store.rows("products");
        List<JSONObject> products=new ArrayList<>();
        for(int i=0;i<cachedProducts.length();i++){JSONObject product=cachedProducts.optJSONObject(i);if(product!=null)products.add(product);}
        LinearLayout box=formBox();
        EditText customer=field(box,"Customer / shop name *",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        TextView sectionTitle=new TextView(activity);sectionTitle.setText("INVOICE ITEMS");sectionTitle.setTextColor(NAVY);sectionTitle.setTypeface(Typeface.DEFAULT,Typeface.BOLD);sectionTitle.setTextSize(11);
        LinearLayout.LayoutParams sectionLp=new LinearLayout.LayoutParams(-1,-2);sectionLp.topMargin=dp(12);sectionLp.bottomMargin=dp(6);box.addView(sectionTitle,sectionLp);
        LinearLayout lineHost=new LinearLayout(activity);lineHost.setOrientation(VERTICAL);box.addView(lineHost);
        List<InvoiceLineInput> lines=new ArrayList<>();
        EditText quickLookup=field(box,"Scan barcode or enter product name / SKU",InputType.TYPE_CLASS_TEXT);
        quickLookup.setSingleLine(true);
        Button quickAdd=actionButton("Add product to cart");
        box.addView(quickAdd,new LinearLayout.LayoutParams(-1,dp(42)));
        Button quickScan=actionButton("Scan barcode / QR and add");
        LinearLayout.LayoutParams quickScanLp=new LinearLayout.LayoutParams(-1,dp(42));quickScanLp.topMargin=dp(5);box.addView(quickScan,quickScanLp);
        quickAdd.setOnClickListener(v->{if(addInvoiceProductByLookup(text(quickLookup),products,lineHost,lines))quickLookup.setText("");});
        quickScan.setOnClickListener(v->scanBarcode(quickLookup,()->{if(addInvoiceProductByLookup(text(quickLookup),products,lineHost,lines))quickLookup.setText("");}));
        Button addItem=actionButton("＋  Add another item");
        box.addView(addItem,new LinearLayout.LayoutParams(-1,dp(44)));
        addItem.setOnClickListener(v->addInvoiceLine(lineHost,products,lines));
        TextView taxHeading=new TextView(activity);taxHeading.setText("TAXES & LEVIES");taxHeading.setTextColor(NAVY);taxHeading.setTypeface(Typeface.DEFAULT,Typeface.BOLD);taxHeading.setTextSize(11);
        LinearLayout.LayoutParams taxHeadingLp=new LinearLayout.LayoutParams(-1,-2);taxHeadingLp.topMargin=dp(12);taxHeadingLp.bottomMargin=dp(5);box.addView(taxHeading,taxHeadingLp);
        LinearLayout taxHost=new LinearLayout(activity);taxHost.setOrientation(VERTICAL);box.addView(taxHost);
        List<InvoiceTaxInput> taxInputs=new ArrayList<>();
        Button addTax=actionButton("＋  Add tax / levy");box.addView(addTax,new LinearLayout.LayoutParams(-1,dp(42)));
        addTax.setOnClickListener(v->addInvoiceTaxLine(taxHost,taxInputs));
        TextView taxHelp=new TextView(activity);taxHelp.setText("Enter your applicable Fuel Tax, GST or another charge. Percentage is calculated after discount; fixed tax is a PKR amount. No tax rate is pre-filled.");taxHelp.setTextColor(MUTED);taxHelp.setTextSize(9);box.addView(taxHelp);
        EditText discount=field(box,"Total discount (PKR)",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);discount.setText("0");
        TextView posTaxInfo=new TextView(activity);
        posTaxInfo.setText(posTaxEnabled?"POS Tax · Owner setting: "+money(posTaxAmount)+" (fixed)":"POS Tax · Disabled by Owner");
        posTaxInfo.setTextColor(MUTED);posTaxInfo.setTextSize(10);box.addView(posTaxInfo);
        EditText paid=field(box,"Amount received now (PKR)",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);paid.setText("0");
        TextView paidMethodLabel=new TextView(activity);paidMethodLabel.setText("PAYMENT METHOD FOR AMOUNT RECEIVED");paidMethodLabel.setTextColor(MUTED);paidMethodLabel.setTextSize(9);paidMethodLabel.setTypeface(Typeface.DEFAULT,Typeface.BOLD);box.addView(paidMethodLabel);
        Spinner paidMethod=paymentMethodSpinner(box);
        final long[] initialProofId={0};
        TextView initialProofStatus=new TextView(activity);initialProofStatus.setText("No bank / wallet slip attached.");initialProofStatus.setTextColor(MUTED);initialProofStatus.setTextSize(9);box.addView(initialProofStatus);
        Button attachInitialProof=actionButton("Attach bank / wallet payment slip");
        box.addView(attachInitialProof,new LinearLayout.LayoutParams(-1,dp(42)));
        attachInitialProof.setOnClickListener(v->{
            if(!androidOnline()){Toast.makeText(activity,"Connect to the internet to upload the bank / wallet slip.",Toast.LENGTH_LONG).show();return;}
            documentUploadAction.upload("customer_payment_proof",(documentId,error)->{
                if(error!=null&&!error.isEmpty()){Toast.makeText(activity,error,Toast.LENGTH_LONG).show();return;}
                initialProofId[0]=documentId;initialProofStatus.setText("Payment slip uploaded securely · reference "+documentId);
                initialProofStatus.setTextColor(0xFF18734A);
            });
        });
        EditText dueDate=field(box,"Due date (YYYY-MM-DD)",InputType.TYPE_CLASS_DATETIME);dueDate.setText(dateAfterDays(7));
        EditText note=field(box,"Invoice note (optional)",InputType.TYPE_CLASS_TEXT);
        TextView draftSummary=new TextView(activity);
        draftSummary.setTextColor(NAVY);draftSummary.setTextSize(12);draftSummary.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        draftSummary.setPadding(dp(14),dp(13),dp(14),dp(13));
        draftSummary.setBackground(gradient(0xFFF2F7F6,0xFFFFFFFF,14,0xFFDDE8E5));
        LinearLayout.LayoutParams draftLp=new LinearLayout.LayoutParams(-1,-2);draftLp.topMargin=dp(10);draftLp.bottomMargin=dp(7);
        box.addView(draftSummary,draftLp);
        Runnable draftUpdater=()->refreshInvoiceDraftSummary(lineHost,taxHost,discount,paid,draftSummary);
        lineHost.setTag(draftUpdater);taxHost.setTag(draftUpdater);
        wireDraftSummaryWatcher(discount,lineHost,taxHost,discount,paid,draftSummary);
        wireDraftSummaryWatcher(paid,lineHost,taxHost,discount,paid,draftSummary);
        addInvoiceLine(lineHost,products,lines);
        draftUpdater.run();
        showForm("Create multi-item cash memo",box,"Save on phone",()->{
            String customerName=text(customer);if(customerName.isEmpty())throw new IllegalArgumentException("Customer / shop name is required.");
            JSONArray items=new JSONArray();double subtotal=0;
            Map<Long,Double> requestedStock=new HashMap<>();
            if(lines.isEmpty()||lines.size()>100)throw new IllegalArgumentException("An invoice must contain between 1 and 100 items.");
            for(InvoiceLineInput input:lines){
                double q=decimal(input.quantity),rate=decimal(input.rate);
                if(q<=0||rate<=0)throw new IllegalArgumentException("Every invoice item needs a quantity and sale rate greater than zero.");
                JSONObject selected=null;int position=input.product.getSelectedItemPosition();
                JSONObject line=new JSONObject();
                if(position>0&&position<=products.size()){
                    selected=products.get(position-1);
                    long selectedProductId=selected.optLong("id");
                    double reserved=requestedStock.getOrDefault(selectedProductId,0d);
                    double available=availableStock(selected);
                    if(q+reserved>available+0.000001d){
                        throw new IllegalArgumentException("Not enough locally available stock for "+selected.optString("name")+
                                ". Required on this invoice: "+number(q+reserved)+", available: "+number(available)+".");
                    }
                    requestedStock.put(selectedProductId,reserved+q);
                    jsonPut(line,"product_id",selectedProductId);
                    jsonPut(line,"product_name",selected.optString("name"));
                }else{
                    String custom=text(input.customName);
                    if(custom.isEmpty())throw new IllegalArgumentException("Enter a custom item name or select a saved product.");
                    jsonPut(line,"product_id",JSONObject.NULL);jsonPut(line,"product_name",custom);
                }
                String itemUnit=selected==null?invoiceLineUnit(input,products):PrimeInvoiceUnitMath.normalizeUnit(selected.optString("unit","piece"));
                jsonPut(line,"quantity",q);jsonPut(line,"unit",itemUnit);jsonPut(line,"unit_price",rate);
                double lineTotal=PrimeInvoiceUnitMath.lineTotal(q,rate);
                subtotal=Math.round((subtotal+lineTotal)*100.0)/100.0;
                jsonAdd(items,line);
            }
            double d=decimal(discount),taxableBase=Math.max(0,Math.round((subtotal-d)*100.0)/100.0),taxTotal=0;
            JSONArray taxArray=new JSONArray();
            for(InvoiceTaxInput taxInput:taxInputs){
                String taxLabel=text(taxInput.name),valueText=text(taxInput.value);
                if(taxLabel.isEmpty()&&valueText.isEmpty())continue;
                if(taxLabel.isEmpty()||valueText.isEmpty())throw new IllegalArgumentException("Each tax / levy needs both a name and a value.");
                if("pos tax".equalsIgnoreCase(taxLabel)||"pus tax".equalsIgnoreCase(taxLabel))
                    throw new IllegalArgumentException("POS Tax is reserved for the Owner's single workspace setting and is added automatically.");
                double rate=decimal(taxInput.value);String taxMode=taxInput.method.getSelectedItemPosition()==0?"percent":"fixed";
                if(rate<0||(taxMode.equals("percent")&&rate>100))throw new IllegalArgumentException("Tax must be non-negative and a percentage cannot exceed 100.");
                double taxAmount=Math.round((taxMode.equals("percent")?taxableBase*rate/100.0:rate)*100.0)/100.0;
                JSONObject taxLine=new JSONObject();jsonPut(taxLine,"tax_name",taxLabel);jsonPut(taxLine,"calculation_method",taxMode);jsonPut(taxLine,"rate_value",rate);jsonPut(taxLine,"taxable_amount",taxableBase);jsonPut(taxLine,"tax_amount",taxAmount);taxArray.put(taxLine);
                taxTotal=Math.round((taxTotal+taxAmount)*100.0)/100.0;
            }
            if(posTaxEnabled){
                JSONObject posLine=new JSONObject();jsonPut(posLine,"tax_name","POS Tax");jsonPut(posLine,"calculation_method","fixed");
                jsonPut(posLine,"rate_value",posTaxAmount);jsonPut(posLine,"taxable_amount",taxableBase);jsonPut(posLine,"tax_amount",posTaxAmount);
                taxArray.put(posLine);taxTotal=Math.round((taxTotal+posTaxAmount)*100.0)/100.0;
            }
            double received=decimal(paid),total=Math.round((taxableBase+taxTotal)*100.0)/100.0;
            String initialMethod=String.valueOf(paidMethod.getSelectedItem());
            boolean initialOnline=received>0&&!initialMethod.equalsIgnoreCase("cash");
            if(items.length()==0||total<=0||d>subtotal||received>total)throw new IllegalArgumentException("Check the invoice subtotal, discount, taxes and amount received.");
            if(initialOnline&&(!androidOnline()||initialProofId[0]<=0))throw new IllegalArgumentException("Upload the original bank / wallet slip before saving a non-cash amount received.");
            if(received>0&&!allowed("payments"))throw new IllegalArgumentException("Your Owner has not enabled Payments access. Save this cash memo as unpaid instead.");
            String invoiceNo="PT-"+String.valueOf(System.currentTimeMillis()).substring(5);
            String businessDate=today(),due=dateOrToday(text(dueDate));
            JSONObject body=new JSONObject();jsonPut(body,"invoice_no",invoiceNo);jsonPut(body,"customer_name",customerName);jsonPut(body,"invoice_date",businessDate);jsonPut(body,"due_date",due);jsonPut(body,"items",items);jsonPut(body,"discount",d);jsonPut(body,"tax_lines",taxArray);jsonPut(body,"tax_amount",taxTotal);jsonPut(body,"paid_amount",received);jsonPut(body,"initial_payment_method",initialMethod);if(initialOnline)jsonPut(body,"initial_payment_document_id",initialProofId[0]);jsonPut(body,"notes",text(note).isEmpty()?"Created in PRIME TRADE native Android app":text(note));
            long id=store.nextLocalId();JSONObject row=new JSONObject();
            JSONObject creator=currentStaffProfile();
            String creatorUserId=creator.optString("user_id","").trim();
            jsonPut(row,"id",id);jsonPut(row,"user_id",creatorUserId);jsonPut(row,"created_by_user_id",creatorUserId);
            jsonPut(row,"created_by_email",creator.optString("email",""));
            jsonPut(row,"created_by_name",creator.optString("display_name",creator.optString("full_name",creator.optString("name",""))));
            jsonPut(row,"items",items);jsonPut(row,"invoice_no",invoiceNo);jsonPut(row,"customer_name",customerName);jsonPut(row,"invoice_date",businessDate);jsonPut(row,"due_date",due);jsonPut(row,"subtotal",subtotal);jsonPut(row,"discount",d);jsonPut(row,"tax_amount",taxTotal);jsonPut(row,"tax_lines",taxArray);jsonPut(row,"total",total);jsonPut(row,"paid_amount",received);jsonPut(row,"status",received>=total?"paid":received>0?"partial":"unpaid");
            if(initialOnline){
                remoteAction.request("/api/data?type=invoices","POST",body,(response,error)->{
                    if(error!=null&&!error.isEmpty()){Toast.makeText(activity,"Cash memo was not saved: "+error,Toast.LENGTH_LONG).show();return;}
                    Toast.makeText(activity,"Cash memo and online payment proof saved in PRIME TRADE Official.",Toast.LENGTH_LONG).show();
                    syncAction.run();render("invoices");
                });
                return;
            }
            enqueue("invoices","invoices",row,body,String.valueOf(id));
        });
    }

    private void addStock() {
        if(isBusinessRecordReadOnly()){
            Toast.makeText(activity,"This rank is read-only for business records.",Toast.LENGTH_LONG).show();
            return;
        }
        if(!allowed("warehouse")){Toast.makeText(activity,"Your Owner has not enabled Warehouse access.",Toast.LENGTH_LONG).show();return;}
        JSONArray products=store.rows("products");List<JSONObject> available=new ArrayList<>();List<String> labels=new ArrayList<>();
        for(int i=0;i<products.length();i++){JSONObject p=products.optJSONObject(i);if(p!=null){available.add(p);labels.add(p.optString("name")+" · "+number(availableStock(p)));}}
        if(available.isEmpty()){Toast.makeText(activity,"No cached products. Connect once or add a product first.",Toast.LENGTH_LONG).show();return;}
        LinearLayout box=formBox();Spinner product=new Spinner(activity);product.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,labels));box.addView(product,new LinearLayout.LayoutParams(-1,dp(48)));
        Spinner direction=new Spinner(activity);direction.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,new String[]{"Stock IN","Stock OUT"}));box.addView(direction,new LinearLayout.LayoutParams(-1,dp(48)));
        EditText quantity=field(box,"Quantity *",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        EditText lotCode=field(box,"Batch / lot code (Stock IN)",InputType.TYPE_CLASS_TEXT);
        EditText expiryDate=field(box,"Expiry date (YYYY-MM-DD · Stock IN)",InputType.TYPE_CLASS_DATETIME);
        EditText reference=field(box,"Reference",InputType.TYPE_CLASS_TEXT);
        EditText note=field(box,"Note",InputType.TYPE_CLASS_TEXT);
        showForm("Stock movement",box,"Save offline",()->{
            double q=decimal(quantity);if(q<=0)throw new IllegalArgumentException("Enter a quantity greater than zero.");
            JSONObject p=available.get(product.getSelectedItemPosition());long productId=p.optLong("id");
            if(direction.getSelectedItemPosition()==1&&q>availableStock(p))throw new IllegalArgumentException("Not enough locally available stock after pending offline entries.");
            String dir=direction.getSelectedItemPosition()==0?"in":"out";
            String expiry=text(expiryDate);
            if(!expiry.isEmpty()&&!isIsoDate(expiry))throw new IllegalArgumentException("Enter the expiry date as a real YYYY-MM-DD date.");
            JSONObject body=new JSONObject();jsonPut(body,"product_id",productId);jsonPut(body,"direction",dir);jsonPut(body,"quantity",q);
            if(!text(lotCode).isEmpty())jsonPut(body,"lot_code",text(lotCode));
            if(!expiry.isEmpty())jsonPut(body,"expiry_date",expiry);
            jsonPut(body,"reference",text(reference));jsonPut(body,"note",text(note));jsonPut(body,"movement_date",today());
            long id=store.nextLocalId();JSONObject row=new JSONObject();jsonPut(row,"id",id);jsonPut(row,"product_name",p.optString("name"));jsonPut(row,"movement_type","adjustment");jsonPut(row,"quantity",dir.equals("in")?q:-q);jsonPut(row,"reference",text(reference));jsonPut(row,"note",text(note));jsonPut(row,"movement_date",today());
            enqueue("stock","stock",row,body,String.valueOf(id));
        });
    }

    private void enqueue(String type,String dataType,JSONObject row,JSONObject body) {
        enqueue(type,dataType,row,body,null);
    }
    private void enqueue(String type,String dataType,JSONObject row,JSONObject body,String localId) {
        if(!(activity instanceof MainActivity)){
            Toast.makeText(activity,"Secure one-shot location verification is unavailable. This action was not saved.",Toast.LENGTH_LONG).show();
            return;
        }
        Toast.makeText(activity,"Checking one-time location before saving…",Toast.LENGTH_SHORT).show();
        ((MainActivity)activity).captureOfflineBusinessActionLocation(dataType,body,(audit,error)->{
            if(error!=null){
                Toast.makeText(activity,"The optional location check could not be completed: "+error,Toast.LENGTH_LONG).show();
                return;
            }
            try{
                if(audit!=null)jsonPut(body,"_pt_location_audit",audit);
                store.enqueue(type,dataType,localId,body,row);
                Toast.makeText(activity,offlineSavedMessage(dataType),Toast.LENGTH_LONG).show();
                syncAction.run();
                updateStatus();
                render("stock".equals(dataType)?"warehouse":section);
            }catch(Exception saveError){
                Toast.makeText(activity,"Could not safely save this entry: "+saveError.getMessage(),Toast.LENGTH_LONG).show();
            }
        });
    }

    private String offlineSavedMessage(String type){
        switch(type){
            case "customers":return "Customer saved securely. Optional location audit attached when available. It will sync automatically.";
            case "products":return "Product saved securely. Optional location audit attached when available. It will sync automatically.";
            case "expenses":return "Expense saved securely. Optional location audit attached when available. It will sync automatically.";
            case "payments":return "Payment saved securely. Optional location audit attached when available. It will sync automatically.";
            case "invoices":return "Cash memo saved securely. Optional location audit attached when available. It will sync automatically.";
            case "stock":return "Stock movement saved securely. Optional location audit attached when available. It will sync automatically.";
            default:return "Record saved securely. Optional location audit attached when available. It will sync automatically.";
        }
    }
    private void jsonPut(JSONObject object,String key,Object value) {
        try{object.put(key,value);}catch(JSONException e){throw new IllegalStateException("Could not prepare the offline record.",e);}
    }
    private void jsonAdd(JSONArray array,Object value) {
        array.put(value);
    }
    private JSONObject copyObject(JSONObject source) {
        try{return new JSONObject(source.toString());}catch(JSONException e){throw new IllegalStateException("Could not copy the offline record.",e);}
    }
    private String text(EditText field){return field.getText()==null?"":field.getText().toString().trim();}
    private int integer(EditText field){
        String value=text(field);
        if(value.isEmpty())return 0;
        try{
            int parsed=Integer.parseInt(value);
            if(parsed<0||parsed>365)throw new NumberFormatException("out of range");
            return parsed;
        }catch(Exception error){
            throw new IllegalArgumentException("Enter a whole number from 0 to 365.");
        }
    }
    private double decimal(EditText field){
        String v=text(field);
        if(v.isEmpty())return 0;
        try{
            double value=Double.parseDouble(v);
            if(!Double.isFinite(value)||value<0)throw new NumberFormatException("out of range");
            return value;
        }catch(Exception e){
            throw new IllegalArgumentException("Enter a valid number zero or greater.");
        }
    }
    private String today(){SimpleDateFormat f=dateFormat();return f.format(new Date());}
    private String dateAfterDays(int days){Calendar c=Calendar.getInstance(TimeZone.getTimeZone("Asia/Karachi"));c.add(Calendar.DAY_OF_YEAR,days);return dateFormat().format(c.getTime());}
    private SimpleDateFormat dateFormat(){SimpleDateFormat f=new SimpleDateFormat("yyyy-MM-dd",Locale.US);f.setLenient(false);f.setTimeZone(TimeZone.getTimeZone("Asia/Karachi"));return f;}
    private String dateOrToday(String value){
        String candidate=value==null?"":value.trim();
        if(candidate.isEmpty())return today();
        if(!isIsoDate(candidate))throw new IllegalArgumentException("Enter a real date in YYYY-MM-DD format. The date was not changed to today.");
        return candidate;
    }

    private Spinner paymentMethodSpinner(LinearLayout parent) {
        Spinner method=new Spinner(activity);
        String[] methods={"Cash","Bank Transfer","JazzCash","EasyPaisa","Debit / Credit Card","Other Online"};
        method.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,methods));
        parent.addView(method,new LinearLayout.LayoutParams(-1,dp(46)));
        return method;
    }
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private android.graphics.drawable.GradientDrawable round(int color,int radius){android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private android.graphics.drawable.GradientDrawable outlined(int color,int radius,int strokeColor){
        android.graphics.drawable.GradientDrawable d=round(color,radius);d.setStroke(dp(1),strokeColor);return d;
    }
    private android.graphics.drawable.GradientDrawable gradient(int start,int end,int radius,int strokeColor){
        android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,new int[]{start,end});
        d.setCornerRadius(dp(radius));if(strokeColor!=0)d.setStroke(dp(1),strokeColor);return d;
    }
}