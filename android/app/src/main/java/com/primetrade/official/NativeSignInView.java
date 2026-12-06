package com.primetrade.official;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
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
    }

    private static final int NAVY=0xFF0B1F34, GOLD=0xFFD9B36D, MUTED=0xFF748494, BG=0xFFF4F6F8;
    private final Listener listener;
    private final EditText email, code, displayName, phone;
    private final TextView title, subtitle, status, pendingNote;
    private final LinearLayout emailBlock, codeBlock, applicationBlock, pendingBlock;
    private final Button primary, secondary;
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

        LinearLayout card=new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18),dp(19),dp(18),dp(18));
        card.setBackground(panel());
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
        card.addView(pendingBlock);

        primary=new Button(context);
        primary.setAllCaps(false);
        primary.setText("Send secure code");
        primary.setTextColor(NAVY);
        primary.setTextSize(14);
        primary.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        primary.setBackground(round(GOLD,13));
        primary.setElevation(dp(2));
        LinearLayout.LayoutParams primaryLp=new LinearLayout.LayoutParams(-1,dp(50));
        primaryLp.topMargin=dp(18);
        card.addView(primary,primaryLp);

        secondary=new Button(context);
        secondary.setAllCaps(false);
        secondary.setText("Use a different email");
        secondary.setTextSize(12);
        secondary.setTextColor(NAVY);
        GradientDrawable secondaryBackground=round(0xFFF7F9FB,12);
        secondaryBackground.setStroke(dp(1),0xFFDDE5EC);
        secondary.setBackground(secondaryBackground);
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
        String applicationStatus=data.optString("application_status","draft");
        JSONObject profile=data.optJSONObject("profile");
        if(profile==null)profile=new JSONObject();
        activeEmail=profile.optString("email",activeEmail);
        emailBlock.setVisibility(GONE);
        codeBlock.setVisibility(GONE);
        secondary.setVisibility(VISIBLE);
        if("pending".equalsIgnoreCase(applicationStatus)||"approved".equalsIgnoreCase(applicationStatus)){
            mode=3;
            applicationBlock.setVisibility(GONE);
            primary.setVisibility(GONE);
            pendingBlock.setVisibility(VISIBLE);
            pendingNote.setText("Your PRIME TRADE employee request is "+("approved".equalsIgnoreCase(applicationStatus)?"approved. Please sign in again to open your workspace.":"awaiting Owner approval.")+"\n\nAccount: "+activeEmail+"\nApplication ID: "+profile.optString("application_code",profile.optString("staff_code","Pending"))+"\n\nNo business data is available until the Owner grants access.");
            title.setText("Access approval");
            subtitle.setText("Your email was verified successfully.");
            setBusy(false,"");
        }else{
            mode=2;
            primary.setVisibility(VISIBLE);
            applicationBlock.setVisibility(VISIBLE);
            pendingBlock.setVisibility(GONE);
            displayName.setText(profile.optString("display_name",""));
            phone.setText(profile.optString("phone",""));
            title.setText("Employee profile");
            subtitle.setText("Complete your profile. Your request goes to the PRIME TRADE Owner; no workspace access is granted automatically.");
            primary.setText("Submit for Owner approval");
            setBusy(false,"Your verified email is ready. Complete the employee profile below.");
        }
    }

    public void onApplicationSubmitted(JSONObject data) {
        mode=3;
        applicationBlock.setVisibility(GONE);
        primary.setVisibility(GONE);
        pendingBlock.setVisibility(VISIBLE);
        String codeValue=data.optString("application_code","");
        pendingNote.setText("Your PRIME TRADE employee profile has been submitted. Business access remains locked until the Owner approves it.\n\nAccount: "+activeEmail+"\nApplication ID: "+codeValue);
        title.setText("Request submitted");
        subtitle.setText("You can close this screen. Owner approval is required before using business records.");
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
        label.setTextColor(0xFF647789);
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
        field.setHintTextColor(0xFF8996A3);
        field.setPadding(dp(13),0,dp(13),0);
        field.setBackground(round(Color.WHITE,12));
        if(android.os.Build.VERSION.SDK_INT>=21){
            GradientDrawable bg=round(Color.WHITE,12);
            bg.setStroke(dp(1),0xFFDCE4EC);
            field.setBackground(bg);
        }
    }

    private GradientDrawable panel(){
        GradientDrawable bg=round(Color.WHITE,20);
        bg.setStroke(dp(1),0xFFE1E7ED);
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
