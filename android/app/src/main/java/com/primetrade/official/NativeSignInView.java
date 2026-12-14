package com.primetrade.official;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

public final class NativeSignInView extends ScrollView {
    public interface Listener {
        void startLogin(String email);
        void verifyCode(String email, String code);
        void submitApplication(String displayName, String phone);
        void changeEmail();
        void openGameZone(JSONObject accessData);
    }

    private static final int NAVY=0xFF112B3D, GOLD=0xFFD6AA61, MUTED=0xFF6F7F90, BG=0xFFF3F6FA;
    private final Listener listener;
    private final EditText email, code, displayName, phone;
    private final TextView title, subtitle, status, pendingNote;
    private final LinearLayout emailBlock, codeBlock, applicationBlock, pendingBlock;
    private final Button primary, secondary, gameZoneButton;
    private JSONObject pendingAccessData;
    private int mode=0; // 0 email, 1 OTP, 2 employee profile, 3 awaiting approval
    private String activeEmail="";

    public NativeSignInView(Context context, Listener listener) {
        super(context);
        this.listener=listener;
        setFillViewport(true);
        setBackgroundColor(BG);

        LinearLayout page=new LinearLayout(context);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setGravity(Gravity.CENTER_HORIZONTAL);
        page.setPadding(dp(22),dp(22),dp(22),dp(26));
        addView(page,new LayoutParams(-1,-2));

        ImageView logo=new ImageView(context);
        logo.setImageResource(R.drawable.prime_trade_original_logo);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setContentDescription("PRIME TRADE official logo");
        page.addView(logo,new LinearLayout.LayoutParams(dp(106),dp(106)));

        TextView brand=new TextView(context);
        brand.setText("PRIME TRADE");
        brand.setTextColor(NAVY);
        brand.setTextSize(22);
        brand.setLetterSpacing(.12f);
        brand.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
        brand.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams brandLp=new LinearLayout.LayoutParams(-1,-2);
        brandLp.topMargin=dp(10);
        page.addView(brand,brandLp);

        TextView tag=new TextView(context);
        tag.setText("OFFICIAL NATIVE ANDROID APP");
        tag.setTextColor(0xFF8B7146);
        tag.setTextSize(9);
        tag.setLetterSpacing(.15f);
        tag.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        tag.setGravity(Gravity.CENTER);
        page.addView(tag);

        LinearLayout securityPanel=new LinearLayout(context);
        securityPanel.setOrientation(LinearLayout.VERTICAL);
        securityPanel.setPadding(dp(14),dp(13),dp(14),dp(13));
        GradientDrawable securityBackground=new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,new int[]{0xFF09263B,0xFF155A58});
        securityBackground.setCornerRadius(dp(20));
        securityBackground.setStroke(dp(1),0x77D8B777);
        securityPanel.setBackground(securityBackground);
        securityPanel.setElevation(dp(5));

        LinearLayout securityTop=new LinearLayout(context);
        securityTop.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout securityEmblem=new FrameLayout(context);
        GradientDrawable emblemBackground=new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,new int[]{0xFF3A8E88,0xFF173D55});
        emblemBackground.setCornerRadius(dp(19));
        emblemBackground.setStroke(dp(1),0x99E6CB91);
        securityEmblem.setBackground(emblemBackground);
        TextView shield=new TextView(context);
        shield.setText("⬡");
        shield.setTextColor(0xFFFFE3AC);
        shield.setTextSize(46);
        shield.setGravity(Gravity.CENTER);
        shield.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        securityEmblem.addView(shield,new FrameLayout.LayoutParams(-1,-1));
        TextView shieldCheck=new TextView(context);
        shieldCheck.setText("✓");
        shieldCheck.setTextColor(Color.WHITE);
        shieldCheck.setTextSize(10);
        shieldCheck.setGravity(Gravity.CENTER);
        shieldCheck.setBackground(round(0xFF2E9A72,12));
        FrameLayout.LayoutParams checkLp=new FrameLayout.LayoutParams(dp(21),dp(21),Gravity.RIGHT|Gravity.BOTTOM);
        checkLp.rightMargin=dp(1);
        checkLp.bottomMargin=dp(1);
        securityEmblem.addView(shieldCheck,checkLp);
        securityTop.addView(securityEmblem,new LinearLayout.LayoutParams(dp(65),dp(65)));

        LinearLayout securityCopy=new LinearLayout(context);
        securityCopy.setOrientation(LinearLayout.VERTICAL);
        securityCopy.setPadding(dp(12),0,0,0);
        TextView securityKicker=new TextView(context);
        securityKicker.setText("PRIME TRADE · TRUST LAYER");
        securityKicker.setTextColor(0xFFE9D09E);
        securityKicker.setTextSize(8);
        securityKicker.setLetterSpacing(.13f);
        securityKicker.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        securityCopy.addView(securityKicker);
        TextView securityTitle=new TextView(context);
        securityTitle.setText("Secure access, every time.");
        securityTitle.setTextColor(Color.WHITE);
        securityTitle.setTextSize(13);
        securityTitle.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        LinearLayout.LayoutParams securityTitleLp=new LinearLayout.LayoutParams(-1,-2);
        securityTitleLp.topMargin=dp(5);
        securityCopy.addView(securityTitle,securityTitleLp);
        TextView securitySubtitle=new TextView(context);
        securitySubtitle.setText("Verified identity · device lock · private session");
        securitySubtitle.setTextColor(0xFFD2E3DF);
        securitySubtitle.setTextSize(9);
        securitySubtitle.setLineSpacing(dp(2),1f);
        LinearLayout.LayoutParams securitySubtitleLp=new LinearLayout.LayoutParams(-1,-2);
        securitySubtitleLp.topMargin=dp(4);
        securityCopy.addView(securitySubtitle,securitySubtitleLp);
        securityTop.addView(securityCopy,new LinearLayout.LayoutParams(0,-2,1));
        securityPanel.addView(securityTop);

        LinearLayout securityBadges=new LinearLayout(context);
        securityBadges.setGravity(Gravity.CENTER_VERTICAL);
        securityBadges.setPadding(0,dp(10),0,0);
        String[] securityBadgeLabels={"ONE-TIME CODE","DEVICE PASSKEY","PRIVATE SESSION"};
        for(String badgeLabel:securityBadgeLabels){
            TextView badge=new TextView(context);
            badge.setText(badgeLabel);
            badge.setTextColor(0xFFE7F0E8);
            badge.setTextSize(7);
            badge.setGravity(Gravity.CENTER);
            badge.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
            badge.setLetterSpacing(.04f);
            badge.setPadding(dp(5),dp(6),dp(5),dp(6));
            GradientDrawable badgeBackground=round(0x25FFFFFF,10);
            badgeBackground.setStroke(dp(1),0x44E8D6AD);
            badge.setBackground(badgeBackground);
            LinearLayout.LayoutParams badgeLp=new LinearLayout.LayoutParams(0,-2,1);
            badgeLp.leftMargin=dp(3);
            badgeLp.rightMargin=dp(3);
            securityBadges.addView(badge,badgeLp);
        }
        securityPanel.addView(securityBadges);
        LinearLayout.LayoutParams securityPanelLp=new LinearLayout.LayoutParams(-1,-2);
        securityPanelLp.topMargin=dp(15);
        page.addView(securityPanel,securityPanelLp);

        LinearLayout card=new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(20),dp(21),dp(20),dp(20));
        card.setBackground(panel());
        card.setElevation(dp(7));
        card.setElevation(dp(5));
        LinearLayout.LayoutParams cardLp=new LinearLayout.LayoutParams(-1,-2);
        cardLp.topMargin=dp(24);
        page.addView(card,cardLp);

        title=new TextView(context);
        title.setText("Secure sign in");
        title.setTextColor(NAVY);
        title.setTextSize(20);
        title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        card.addView(title);

        subtitle=new TextView(context);
        subtitle.setText("Sign in with your verified email. PRIME TRADE will send a one-time security code.");
        subtitle.setTextColor(MUTED);
        subtitle.setTextSize(12);
        subtitle.setLineSpacing(dp(3),1f);
        LinearLayout.LayoutParams subLp=new LinearLayout.LayoutParams(-1,-2);
        subLp.topMargin=dp(7);
        subLp.bottomMargin=dp(16);
        card.addView(subtitle,subLp);

        emailBlock=new LinearLayout(context);
        emailBlock.setOrientation(LinearLayout.VERTICAL);
        card.addView(emailBlock);
        label(emailBlock,"BUSINESS EMAIL");
        email=new EditText(context);
        email.setSingleLine(true);
        email.setTextSize(15);
        email.setHint("name@example.com");
        email.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        if(android.os.Build.VERSION.SDK_INT>=26)email.setAutofillHints("username");
        styleField(email);
        emailBlock.addView(email,new LinearLayout.LayoutParams(-1,dp(50)));

        codeBlock=new LinearLayout(context);
        codeBlock.setOrientation(LinearLayout.VERTICAL);
        codeBlock.setVisibility(GONE);
        label(codeBlock,"6-DIGIT VERIFICATION CODE");
        code=new EditText(context);
        code.setSingleLine(true);
        code.setTextSize(18);
        code.setGravity(Gravity.CENTER);
        code.setLetterSpacing(.22f);
        code.setHint("••••••");
        code.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        if(android.os.Build.VERSION.SDK_INT>=26)code.setAutofillHints("oneTimeCode");
        styleField(code);
        codeBlock.addView(code,new LinearLayout.LayoutParams(-1,dp(52)));
        card.addView(codeBlock);

        applicationBlock=new LinearLayout(context);
        applicationBlock.setOrientation(LinearLayout.VERTICAL);
        applicationBlock.setVisibility(GONE);
        label(applicationBlock,"YOUR FULL NAME");
        displayName=new EditText(context);
        displayName.setSingleLine(true);
        displayName.setTextSize(14);
        displayName.setHint("Enter your real name");
        displayName.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        styleField(displayName);
        applicationBlock.addView(displayName,new LinearLayout.LayoutParams(-1,dp(48)));
        label(applicationBlock,"PHONE NUMBER (OPTIONAL)");
        phone=new EditText(context);
        phone.setSingleLine(true);
        phone.setTextSize(14);
        phone.setHint("+92 ...");
        phone.setInputType(InputType.TYPE_CLASS_PHONE);
        styleField(phone);
        applicationBlock.addView(phone,new LinearLayout.LayoutParams(-1,dp(48)));
        card.addView(applicationBlock);

        pendingBlock=new LinearLayout(context);
        pendingBlock.setOrientation(LinearLayout.VERTICAL);
        pendingBlock.setVisibility(GONE);
        pendingNote=new TextView(context);
        pendingNote.setTextColor(0xFF795D25);
        pendingNote.setTextSize(13);
        pendingNote.setLineSpacing(dp(4),1f);
        pendingNote.setPadding(dp(13),dp(13),dp(13),dp(13));
        pendingNote.setBackground(round(0xFFFFF6E4,13));
        pendingBlock.addView(pendingNote);
        gameZoneButton=new Button(context);
        gameZoneButton.setAllCaps(false);
        gameZoneButton.setText("🎮  Open Game Zone");
        gameZoneButton.setTextColor(Color.WHITE);
        gameZoneButton.setTextSize(14);
        gameZoneButton.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        gameZoneButton.setBackground(round(0xFF176C62,13));
        LinearLayout.LayoutParams gameButtonLp=new LinearLayout.LayoutParams(-1,dp(48));
        gameButtonLp.topMargin=dp(10);
        pendingBlock.addView(gameZoneButton,gameButtonLp);
        gameZoneButton.setVisibility(GONE);
        gameZoneButton.setOnClickListener(v->{
            if(pendingAccessData!=null)listener.openGameZone(pendingAccessData);
        });
        card.addView(pendingBlock);

        primary=new Button(context);
        primary.setAllCaps(false);
        primary.setText("Send secure code");
        primary.setTextColor(Color.WHITE);
        primary.setTextSize(14);
        primary.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        primary.setBackground(round(NAVY,13));
        LinearLayout.LayoutParams primaryLp=new LinearLayout.LayoutParams(-1,dp(50));
        primaryLp.topMargin=dp(18);
        card.addView(primary,primaryLp);

        secondary=new Button(context);
        secondary.setAllCaps(false);
        secondary.setText("Use a different email");
        secondary.setTextSize(12);
        secondary.setTextColor(NAVY);
        secondary.setBackground(round(0xFFEAF0F4,12));
        LinearLayout.LayoutParams secondaryLp=new LinearLayout.LayoutParams(-1,dp(44));
        secondaryLp.topMargin=dp(8);
        card.addView(secondary,secondaryLp);
        secondary.setVisibility(GONE);

        status=new TextView(context);
        status.setText("Secure sign-in service is connecting…");
        status.setTextColor(MUTED);
        status.setTextSize(11);
        status.setGravity(Gravity.CENTER);
        status.setLineSpacing(dp(3),1f);
        LinearLayout.LayoutParams statusLp=new LinearLayout.LayoutParams(-1,-2);
        statusLp.topMargin=dp(15);
        card.addView(status,statusLp);

        TextView foot=new TextView(context);
        foot.setText("Business records are protected by your PRIME TRADE account permissions. Fingerprint / device lock is handled by Android and stays on your phone.");
        foot.setTextColor(MUTED);
        foot.setTextSize(10);
        foot.setGravity(Gravity.CENTER);
        foot.setLineSpacing(dp(3),1f);
        LinearLayout.LayoutParams footLp=new LinearLayout.LayoutParams(-1,-2);
        footLp.topMargin=dp(18);
        page.addView(foot,footLp);

        TextView version=new TextView(context);
        version.setText("PRIME TRADE · SECURE MOBILE WORKSPACE");
        version.setTextColor(0xFF9AA6AF);
        version.setTextSize(8);
        version.setLetterSpacing(.1f);
        version.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams versionLp=new LinearLayout.LayoutParams(-1,-2);
        versionLp.topMargin=dp(18);
        page.addView(version,versionLp);

        primary.setOnClickListener(v->submitCurrent());
        secondary.setOnClickListener(v->{showEmailMode();listener.changeEmail();});
    }

    private void submitCurrent() {
        if(mode==0){
            String value=email.getText().toString().trim();
            if(!value.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")){
                setError("Enter a valid email address.");
                return;
            }
            activeEmail=value;
            setBusy(true,"Sending a one-time security code…");
            listener.startLogin(value);
        }else if(mode==1){
            String value=code.getText().toString().trim();
            if(!value.matches("^\\d{6}$")){
                setError("Enter the 6-digit code sent to your email.");
                return;
            }
            setBusy(true,"Verifying your account securely…");
            listener.verifyCode(activeEmail,value);
        }else if(mode==2){
            String name=displayName.getText().toString().trim();
            if(name.length()<2){setError("Enter your real name to submit the employee access request.");return;}
            setBusy(true,"Submitting your employee profile…");
            listener.submitApplication(name,phone.getText().toString().trim());
        }
    }

    public void onBridgeReady() {
        if(mode==0)setStatus("Enter your verified email to continue.",false);
    }

    public void onCodeSent() {
        mode=1;
        codeBlock.setVisibility(VISIBLE);
        email.setEnabled(false);
        primary.setText("Verify & continue");
        secondary.setVisibility(VISIBLE);
        setBusy(false,"A secure one-time code was sent to "+activeEmail+".");
        code.requestFocus();
    }

    public void onPendingAccess(JSONObject data) {
        pendingAccessData=data==null?new JSONObject():data;
        String applicationStatus=pendingAccessData.optString("application_status","draft");
        JSONObject profile=pendingAccessData.optJSONObject("profile");
        if(profile==null)profile=new JSONObject();
        activeEmail=profile.optString("email",activeEmail);
        boolean gameAllowed=pendingAccessData.optBoolean("game_access",profile.optBoolean("game_access",false));
        boolean gameBlocked=pendingAccessData.optBoolean("game_access_blocked",profile.optBoolean("game_access_blocked",false));
        boolean businessConfirmed=profile.optBoolean("permissions_owner_confirmed",false)
                ||"owner".equalsIgnoreCase(profile.optString("role",""));
        boolean rejected="rejected".equalsIgnoreCase(applicationStatus);
        emailBlock.setVisibility(GONE);
        codeBlock.setVisibility(GONE);
        secondary.setVisibility(VISIBLE);
        gameZoneButton.setVisibility(gameAllowed&&!gameBlocked?VISIBLE:GONE);
        if("pending".equalsIgnoreCase(applicationStatus)
                ||("approved".equalsIgnoreCase(applicationStatus)&&!businessConfirmed)
                ||rejected){
            mode=3;
            applicationBlock.setVisibility(GONE);
            primary.setVisibility(GONE);
            pendingBlock.setVisibility(VISIBLE);
            String message;
            if(gameBlocked){
                message="The Owner has paused Game Zone access for this account. Contact the Owner to request restoration.";
                if(!pendingAccessData.isNull("game_access_blocked_until"))
                    message+="\n\nTemporary pause ends: "+pendingAccessData.optString("game_access_blocked_until");
            }else if(gameAllowed){
                message="Game Zone is ready now. You can play while the Owner separately reviews your employee rank, branch and business modules. Business records remain unavailable until approval.";
            }else{
                message="Your verified account is waiting for Owner review. Game Zone access is currently paused for this account.";
            }
            pendingNote.setText(message+"\n\nAccount: "+activeEmail+"\nApplication ID: "+profile.optString("application_code",profile.optString("app_id","Pending")));
            title.setText(gameAllowed&&!gameBlocked?"Game Zone is ready":"Access approval");
            subtitle.setText(gameAllowed&&!gameBlocked?"Business access remains Owner-controlled.":"Your email was verified successfully.");
            setBusy(false,"");
        }else{
            mode=2;
            primary.setVisibility(VISIBLE);
            applicationBlock.setVisibility(VISIBLE);
            pendingBlock.setVisibility(gameAllowed&&!gameBlocked?VISIBLE:GONE);
            if(gameAllowed&&!gameBlocked)pendingNote.setText("You can open Game Zone now. Your employee profile and business modules remain subject to Owner approval.");
            displayName.setText(profile.optString("display_name",""));
            phone.setText(profile.optString("phone",""));
            title.setText("Employee profile");
            subtitle.setText("Complete your employee details if you want an employee rank. Game Zone is available immediately; business access still requires Owner approval.");
            primary.setText("Submit for Owner approval");
            setBusy(false,"Your verified email is ready. Game Zone is available while you complete your employee profile.");
        }
    }

    public void onApplicationSubmitted(JSONObject data) {
        mode=3;
        applicationBlock.setVisibility(GONE);
        primary.setVisibility(GONE);
        pendingBlock.setVisibility(VISIBLE);
        boolean gameAllowed=pendingAccessData!=null;
        if(gameAllowed){
            JSONObject p=pendingAccessData.optJSONObject("profile");
            gameAllowed=pendingAccessData.optBoolean("game_access",p!=null&&p.optBoolean("game_access",false));
        }
        gameZoneButton.setVisibility(gameAllowed?VISIBLE:GONE);
        String codeValue=data.optString("application_code","");
        pendingNote.setText("Your PRIME TRADE employee profile has been submitted. Game Zone remains available now; business access stays locked until the Owner approves your employee rank.\n\nAccount: "+activeEmail+"\nApplication ID: "+codeValue);
        title.setText("Request submitted");
        subtitle.setText("Play Game Zone while the Owner reviews your business access.");
        secondary.setVisibility(VISIBLE);
        setBusy(false,"Request submitted successfully.");
    }

    public void setAuthError(String message) {
        setBusy(false,message==null||message.isEmpty()?"Sign-in could not be completed. Please try again.":message);
        status.setTextColor(0xFFAD5149);
    }

    public void setBusy(boolean busy,String message) {
        primary.setEnabled(!busy);
        secondary.setEnabled(!busy);
        if(message!=null)setStatus(message,false);
    }

    public void setStatus(String message,boolean error) {
        status.setText(message==null?"":message);
        status.setTextColor(error?0xFFAD5149:MUTED);
    }

    public void showEmailMode() {
        mode=0;
        activeEmail="";
        pendingAccessData=null;
        gameZoneButton.setVisibility(GONE);
        title.setText("Secure sign in");
        subtitle.setText("Sign in with your verified email. PRIME TRADE will send a one-time security code.");
        emailBlock.setVisibility(VISIBLE);
        codeBlock.setVisibility(GONE);
        applicationBlock.setVisibility(GONE);
        pendingBlock.setVisibility(GONE);
        email.setEnabled(true);
        email.setText("");
        code.setText("");
        primary.setVisibility(VISIBLE);
        primary.setText("Send secure code");
        secondary.setVisibility(GONE);
        setBusy(false,"Enter your verified email to continue.");
        status.setTextColor(MUTED);
    }

    private void setError(String message) {setStatus(message,true);}

    private void label(LinearLayout parent,String value) {
        TextView label=new TextView(getContext());
        label.setText(value);
        label.setTextColor(0xFF637987);
        label.setTextSize(9);
        label.setLetterSpacing(.1f);
        label.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin=dp(10);
        lp.bottomMargin=dp(5);
        parent.addView(label,lp);
    }

    private void styleField(EditText field) {
        field.setTextColor(NAVY);
        field.setHintTextColor(0xFF9BA9B2);
        field.setPadding(dp(13),0,dp(13),0);
        field.setBackground(round(Color.WHITE,12));
        if(android.os.Build.VERSION.SDK_INT>=21){
            GradientDrawable bg=round(Color.WHITE,12);
            bg.setStroke(dp(1),0xFFDCE4EA);
            field.setBackground(bg);
        }
    }

    private GradientDrawable panel(){
        GradientDrawable bg=round(Color.WHITE,23);
        bg.setStroke(dp(1),0xFFDCE5EB);
        return bg;
    }

    private GradientDrawable round(int color,int radius){
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(radius));
        return bg;
    }

    private int dp(float value){return Math.round(value*getResources().getDisplayMetrics().density);}
}
