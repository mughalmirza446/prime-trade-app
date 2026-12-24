package com.primetrade.official;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.NumberFormat;
import java.util.Locale;

/** Low-overhead native presentation of the shared, permission-scoped Business Health API. */
public final class PrimeBusinessHealthView extends LinearLayout {
    public interface Actions {
        void refresh();
        void openSection(String section);
        void createFollowUp(JSONObject alert);
    }

    private final Context context;
    private final Actions actions;
    private JSONObject snapshot = new JSONObject();
    private String connection = "SAVED SNAPSHOT";
    private boolean warning;

    public PrimeBusinessHealthView(Context context, JSONObject initial, Actions actions) {
        super(context);
        this.context = context;
        this.actions = actions;
        setOrientation(VERTICAL);
        setPadding(dp(13),dp(12),dp(13),dp(12));
        setBackground(surface(0xFF102C3E,0xFF145A59,0xFFD3B475,17));
        setElevation(dp(3));
        setData(initial);
    }

    public void setData(JSONObject data) {
        if(data!=null && data.optBoolean("ok",false)) snapshot=data;
        render();
    }

    public void setConnection(String value,boolean isWarning) {
        connection=value==null?"CONNECTION UNKNOWN":value;
        warning=isWarning;
        render();
    }

    private int dp(float value) {
        return Math.round(value*getResources().getDisplayMetrics().density);
    }

    private GradientDrawable surface(int start,int end,int stroke,int radius) {
        GradientDrawable drawable=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{start,end});
        drawable.setCornerRadius(dp(radius));
        drawable.setStroke(dp(1),stroke);
        return drawable;
    }

    private TextView text(String value,int color,float size,boolean bold) {
        TextView view=new TextView(context);
        view.setText(value);
        view.setTextColor(color);
        view.setTextSize(size);
        view.setIncludeFontPadding(false);
        if(bold)view.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        return view;
    }

    private Button button(String label,boolean primary) {
        Button view=new Button(context);
        view.setText(label);
        view.setAllCaps(false);
        view.setTextSize(9);
        view.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        view.setTextColor(primary?Color.WHITE:0xFF1B4551);
        view.setMinHeight(dp(36));
        view.setMinimumHeight(dp(36));
        view.setPadding(dp(9),0,dp(9),0);
        view.setBackground(surface(primary?0xFF176A70:0xFFF4F8F6,
                primary?0xFF124B5D:0xFFE6F0EC,primary?0xFF6CC8B8:0xFFBED2CA,10));
        return view;
    }

    private String count(JSONObject value,String key) {
        return NumberFormat.getIntegerInstance(Locale.forLanguageTag("en-PK")).format(value.optLong(key,0));
    }

    private String money(double value) {
        return "PKR "+NumberFormat.getNumberInstance(Locale.forLanguageTag("en-PK"))
                .format(Double.isFinite(value)?value:0);
    }

    private String percent(JSONObject value,String key) {
        if(!value.has(key)||value.isNull(key))return "—";
        return String.format(Locale.US,"%.1f%%",value.optDouble(key,0));
    }

    private void addMetric(LinearLayout row,String value,String label) {
        LinearLayout tile=new LinearLayout(context);
        tile.setOrientation(VERTICAL);
        tile.setPadding(dp(8),dp(8),dp(5),dp(8));
        tile.setBackground(surface(0xFF1B4657,0xFF153747,0x5579B9B2,10));
        tile.addView(text(value,Color.WHITE,15,true));
        TextView caption=text(label,0xFFB9D7D8,7,true);
        caption.setLetterSpacing(.06f);
        LinearLayout.LayoutParams captionLp=new LinearLayout.LayoutParams(-1,-2);
        captionLp.topMargin=dp(4);
        tile.addView(caption,captionLp);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
        lp.rightMargin=dp(5);
        row.addView(tile,lp);
    }

    private void addSection(LinearLayout parent,String title,String value,String note) {
        LinearLayout item=new LinearLayout(context);
        item.setOrientation(VERTICAL);
        item.setPadding(dp(9),dp(8),dp(9),dp(8));
        item.setBackground(surface(0xFFFAFCFB,0xFFEAF2EF,0x668FC1B6,10));
        TextView heading=text(title,0xFF22505A,8,true);
        heading.setLetterSpacing(.04f);
        item.addView(heading);
        item.addView(text(value,0xFF173E4A,13,true));
        TextView detail=text(note,0xFF60777C,8,false);
        detail.setMaxLines(2);
        LinearLayout.LayoutParams detailLp=new LinearLayout.LayoutParams(-1,-2);
        detailLp.topMargin=dp(4);
        item.addView(detail,detailLp);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
        lp.rightMargin=dp(5);
        lp.bottomMargin=dp(6);
        parent.addView(item,lp);
    }

    private void render() {
        removeAllViews();
        LinearLayout header=new LinearLayout(context);
        header.setOrientation(HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout copy=new LinearLayout(context);
        copy.setOrientation(VERTICAL);
        TextView kicker=text("PRIME TRADE  ·  LIVE BUSINESS SIGNALS",0xFF9BDCD2,8,true);
        kicker.setLetterSpacing(.09f);
        copy.addView(kicker);
        TextView title=text("Smart Business Health",Color.WHITE,16,true);
        LinearLayout.LayoutParams titleLp=new LinearLayout.LayoutParams(-1,-2);
        titleLp.topMargin=dp(4);
        copy.addView(title,titleLp);
        copy.addView(text("Real percentages, overdue items and safe next actions.",0xFFD6E6E7,8,false));
        header.addView(copy,new LinearLayout.LayoutParams(0,-2,1));
        Button refresh=button("↻",false);
        refresh.setContentDescription("Refresh verified business health data");
        refresh.setOnClickListener(v->{if(actions!=null)actions.refresh();});
        header.addView(refresh,new LinearLayout.LayoutParams(dp(42),dp(38)));
        addView(header);

        TextView state=text(connection,warning?0xFFFFD39A:0xFFB9EBD9,7,true);
        state.setLetterSpacing(.08f);
        LinearLayout.LayoutParams stateLp=new LinearLayout.LayoutParams(-1,-2);
        stateLp.topMargin=dp(8);
        addView(state,stateLp);

        JSONObject summary=snapshot.optJSONObject("summary");
        if(summary==null)summary=new JSONObject();
        LinearLayout metrics=new LinearLayout(context);
        metrics.setOrientation(HORIZONTAL);
        LinearLayout.LayoutParams metricsLp=new LinearLayout.LayoutParams(-1,-2);
        metricsLp.topMargin=dp(10);
        addView(metrics,metricsLp);
        addMetric(metrics,String.valueOf(summary.optInt("actions_required",0)),"ACTION ALERTS");
        addMetric(metrics,String.valueOf(summary.optInt("high_priority",0)),"HIGH PRIORITY");
        addMetric(metrics,String.valueOf(summary.optInt("medium_priority",0)),"MEDIUM PRIORITY");
        JSONObject sections=snapshot.optJSONObject("sections");
        if(sections==null)sections=new JSONObject();

        LinearLayout row1=new LinearLayout(context);
        row1.setOrientation(HORIZONTAL);
        LinearLayout.LayoutParams rowLp=new LinearLayout.LayoutParams(-1,-2);
        rowLp.topMargin=dp(9);
        addView(row1,rowLp);
        JSONObject inventory=sections.optJSONObject("inventory");
        if(inventory!=null){
            addSection(row1,"INVENTORY",count(inventory,"low_stock_count")+" low",
                    count(inventory,"zero_stock_count")+" out of stock · "+percent(inventory,"low_stock_percentage")+" at/below reorder");
        }
        JSONObject receivables=sections.optJSONObject("receivables");
        if(receivables!=null){
            addSection(row1,"CUSTOMER RECEIVABLES",money(receivables.optDouble("outstanding_balance",0)),
                    count(receivables,"overdue_invoice_count")+" overdue invoice(s) · "+percent(receivables,"overdue_percentage"));
        }

        LinearLayout row2=new LinearLayout(context);
        row2.setOrientation(HORIZONTAL);
        addView(row2);
        JSONObject payables=sections.optJSONObject("supplier_payables");
        if(payables!=null){
            addSection(row2,"SUPPLIER PAYABLES",money(payables.optDouble("outstanding_balance",0)),
                    count(payables,"overdue_bill_count")+" overdue bill(s)");
        }
        JSONObject evidence=sections.optJSONObject("evidence");
        if(evidence!=null){
            addSection(row2,"PAYMENT PROOF GAP",percent(evidence,"missing_percentage")+" missing",
                    count(evidence,"missing_proofs")+" of "+count(evidence,"eligible_transactions")+" non-cash records");
        }
        JSONObject team=sections.optJSONObject("team");
        if(team!=null){
            addSection(row2,"TEAM EXECUTION",count(team,"visible_tasks")+" tasks",
                    count(team,"awaiting_review")+" awaiting approval · "+count(team,"overdue_tasks")+" overdue");
        }

        JSONObject daily=sections.optJSONObject("daily");
        if(daily!=null){
            LinearLayout dailyRow=new LinearLayout(context);
            dailyRow.setOrientation(HORIZONTAL);
            LinearLayout.LayoutParams dailyLp=new LinearLayout.LayoutParams(-1,-2);
            dailyLp.topMargin=dp(2);
            addView(dailyRow,dailyLp);
            boolean salesAvailable=daily.optBoolean("sales_available",false);
            boolean collectionsAvailable=daily.optBoolean("collections_available",false);
            String salesGoal=!salesAvailable?"Not in scope":daily.optDouble("sales_target",0)>0?percent(daily,"sales_progress"):"Not set";
            String collectionsGoal=!collectionsAvailable?"Not in scope":daily.optDouble("collections_target",0)>0?percent(daily,"collections_progress"):"Not set";
            String salesNote=salesAvailable?"Sales "+money(daily.optDouble("sales_actual",0))+" / "+money(daily.optDouble("sales_target",0)):"Sales metrics are not permitted for this account";
            String collectionsNote=collectionsAvailable?"Collections "+money(daily.optDouble("collections_actual",0))+" / "+money(daily.optDouble("collections_target",0)):"Collection metrics are not permitted for this account";
            addSection(dailyRow,"DAILY GOALS","Sales "+salesGoal,salesNote+" · "+collectionsNote);
        }

        TextView alertTitle=text("PRIORITY ACTIONS",0xFFB9D7D8,8,true);
        alertTitle.setLetterSpacing(.08f);
        LinearLayout.LayoutParams alertLp=new LinearLayout.LayoutParams(-1,-2);
        alertLp.topMargin=dp(5);
        addView(alertTitle,alertLp);
        JSONArray alerts=snapshot.optJSONArray("alerts");
        if(alerts==null||alerts.length()==0){
            TextView empty=text("No threshold-based action alerts were found in the records available to this account. This does not guarantee every record is error-free.",0xFFD6E6E7,8,false);
            empty.setPadding(dp(3),dp(7),dp(3),dp(4));
            addView(empty);
        }else{
            int count=Math.min(alerts.length(),8);
            for(int i=0;i<count;i++){
                JSONObject alert=alerts.optJSONObject(i);
                if(alert==null)continue;
                LinearLayout item=new LinearLayout(context);
                item.setOrientation(HORIZONTAL);
                item.setGravity(Gravity.CENTER_VERTICAL);
                item.setPadding(dp(8),dp(7),dp(8),dp(7));
                item.setBackground(surface(0xFFFAFCFB,0xFFEAF2EF,0x668FC1B6,10));
                LinearLayout detail=new LinearLayout(context);
                detail.setOrientation(VERTICAL);
                detail.addView(text(alert.optString("title","Business alert"),0xFF1C4551,9,true));
                TextView message=text(alert.optString("message","Review the source records."),0xFF61777C,8,false);
                message.setMaxLines(2);
                LinearLayout.LayoutParams msgLp=new LinearLayout.LayoutParams(-1,-2);
                msgLp.topMargin=dp(3);
                detail.addView(message,msgLp);
                item.addView(detail,new LinearLayout.LayoutParams(0,-2,1));
                Button open=button("OPEN",false);
                String page=alert.optString("section","");
                open.setOnClickListener(v->{if(actions!=null&&!page.isEmpty())actions.openSection(page);});
                LinearLayout actionButtons=new LinearLayout(context);
                actionButtons.setOrientation(VERTICAL);
                actionButtons.setGravity(Gravity.CENTER_HORIZONTAL);
                actionButtons.addView(open,new LinearLayout.LayoutParams(dp(66),dp(32)));
                JSONObject permissions=snapshot.optJSONObject("permissions");
                if(permissions!=null&&permissions.optBoolean("can_create_followup_task",false)){
                    Button create=button("TASK +",true);
                    create.setContentDescription("Create a follow-up task from "+alert.optString("title","business alert"));
                    create.setOnClickListener(v->{if(actions!=null)actions.createFollowUp(alert);});
                    LinearLayout.LayoutParams createLp=new LinearLayout.LayoutParams(dp(66),dp(32));
                    createLp.topMargin=dp(5);
                    actionButtons.addView(create,createLp);
                }
                LinearLayout.LayoutParams actionsLp=new LinearLayout.LayoutParams(dp(72),-2);
                actionsLp.leftMargin=dp(5);
                item.addView(actionButtons,actionsLp);
                LinearLayout.LayoutParams itemLp=new LinearLayout.LayoutParams(-1,-2);
                itemLp.topMargin=dp(6);
                addView(item,itemLp);
            }
        }

        addView(text("READ-ONLY · Pakistan time · No bills, payments, prices, stock or reminders are changed.",0xFFB9D7D8,7,false));
    }
}
