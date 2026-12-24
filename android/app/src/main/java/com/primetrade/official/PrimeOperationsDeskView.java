package com.primetrade.official;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.ArrayAdapter;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** Native task board backed by the Official Operations Desk API. */
public final class PrimeOperationsDeskView extends LinearLayout {
    public interface Actions {
        void refresh();
        void create(JSONObject task);
        void update(long taskId, int version, String action, String note, String assigneeUserId);
    }

    private final Context context;
    private final Actions actions;
    private JSONObject data;
    private boolean loading;
    private String connectionState = "SAVED SNAPSHOT";
    private boolean warning;

    public PrimeOperationsDeskView(Context context, JSONObject initial, Actions actions) {
        super(context);
        this.context = context;
        this.actions = actions;
        this.data = initial == null ? new JSONObject() : initial;
        setOrientation(VERTICAL);
        setPadding(dp(12), dp(12), dp(12), dp(12));
        setBackground(background(0xFF102E42,0xFF174D58,0xFF6BC8B7,18));
        setElevation(dp(3));
        setData(this.data);
    }

    public void setData(JSONObject next) {
        if (next != null && next.optBoolean("ok", false)) data = next;
        loading = false;
        render();
    }

    public void setConnectionState(String value, boolean isWarning) {
        connectionState = value == null ? "CONNECTION STATUS UNKNOWN" : value;
        warning = isWarning;
        renderHeaderState();
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable background(int start, int end, int stroke, int radius) {
        GradientDrawable drawable = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, new int[]{start,end});
        drawable.setCornerRadius(dp(radius));
        drawable.setStroke(dp(1),stroke);
        return drawable;
    }

    private TextView label(String value, int color, float size, boolean bold) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextColor(color);
        view.setTextSize(size);
        if (bold) view.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        view.setIncludeFontPadding(false);
        return view;
    }

    private Button button(String value, boolean primary) {
        Button view = new Button(context);
        view.setText(value);
        view.setTextSize(10);
        view.setAllCaps(false);
        view.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        view.setTextColor(primary?Color.WHITE:0xFF173D4B);
        view.setMinHeight(dp(38));
        view.setMinimumHeight(dp(38));
        view.setPadding(dp(10),0,dp(10),0);
        view.setBackground(background(primary?0xFF176C70:0xFFF0F6F4,
                primary?0xFF124C62:0xFFE0ECE8,primary?0xFF6CC8B8:0xFFBDCFCA,11));
        return view;
    }

    private void renderHeaderState() {
        TextView state = findViewWithTag("ops_state");
        if (state != null) {
            state.setText(connectionState);
            state.setTextColor(warning?0xFFFFD39A:0xFFB9EBD9);
        }
    }

    private void render() {
        removeAllViews();
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(HORIZONTAL);
        header.setGravity(android.view.Gravity.CENTER_VERTICAL);
        LinearLayout copy = new LinearLayout(context);
        copy.setOrientation(VERTICAL);
        TextView kicker = label("PRIME TRADE  ·  SHARED WORKFLOW",0xFF9BDCD2,8,true);
        kicker.setLetterSpacing(.10f);
        copy.addView(kicker);
        TextView title = label("Operations Desk",Color.WHITE,17,true);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(-1,-2);
        titleLp.topMargin=dp(4);
        copy.addView(title,titleLp);
        TextView sub = label("Tasks, deadlines, branch handoff and manager approvals.",0xFFD6E6E7,9,false);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(-1,-2);
        subLp.topMargin=dp(4);
        copy.addView(sub,subLp);
        header.addView(copy,new LinearLayout.LayoutParams(0,-2,1));
        Button refresh = button("↻",false);
        refresh.setContentDescription("Refresh Operations Desk tasks");
        refresh.setOnClickListener(v -> {
            if (actions != null) {
                loading=true;
                setConnectionState("SYNCING OFFICIAL TASKS",false);
                actions.refresh();
            }
        });
        header.addView(refresh,new LinearLayout.LayoutParams(dp(44),dp(40)));
        addView(header);

        TextView state = label(connectionState,warning?0xFFFFD39A:0xFFB9EBD9,8,true);
        state.setTag("ops_state");
        state.setLetterSpacing(.08f);
        LinearLayout.LayoutParams stateLp = new LinearLayout.LayoutParams(-1,-2);
        stateLp.topMargin=dp(9);
        addView(state,stateLp);

        JSONObject summary = data.optJSONObject("summary");
        if (summary == null) summary = new JSONObject();
        LinearLayout metrics = new LinearLayout(context);
        metrics.setOrientation(HORIZONTAL);
        metrics.setPadding(0,dp(11),0,dp(8));
        String[] names={"OPEN","WORKING","REVIEW","OVERDUE"};
        String[] keys={"open","in_progress","awaiting_review","overdue"};
        for (int i=0;i<keys.length;i++) {
            LinearLayout tile = new LinearLayout(context);
            tile.setOrientation(VERTICAL);
            tile.setPadding(dp(8),dp(8),dp(4),dp(8));
            tile.setBackground(background(0xFF1B4657,0xFF153747,0x5579B9B2,11));
            TextView num = label(String.valueOf(summary.optInt(keys[i],0)),Color.WHITE,17,true);
            TextView cap = label(names[i],0xFFB9D7D8,7,true);
            tile.addView(num);
            LinearLayout.LayoutParams capLp=new LinearLayout.LayoutParams(-1,-2);
            capLp.topMargin=dp(4);
            tile.addView(cap,capLp);
            LinearLayout.LayoutParams tileLp=new LinearLayout.LayoutParams(0,-2,1);
            if(i>0)tileLp.leftMargin=dp(6);
            metrics.addView(tile,tileLp);
        }
        addView(metrics);

        boolean canManage=data.optBoolean("can_manage",false);
        if (canManage) {
            Button create = button("＋  Create task & assign",true);
            LinearLayout.LayoutParams createLp=new LinearLayout.LayoutParams(-1,dp(42));
            createLp.topMargin=dp(3);
            create.setOnClickListener(v -> showCreateDialog());
            addView(create,createLp);
        }

        JSONArray tasks=data.optJSONArray("tasks");
        if(tasks==null||tasks.length()==0){
            TextView empty=label("No tasks in this scope yet. Your new assignments will appear here.",0xFFD5E3E4,10,false);
            empty.setGravity(android.view.Gravity.CENTER);
            empty.setPadding(dp(12),dp(22),dp(12),dp(22));
            addView(empty);
            return;
        }
        int visible=Math.min(tasks.length(),24);
        for(int i=0;i<visible;i++){
            JSONObject task=tasks.optJSONObject(i);
            if(task!=null)addTaskCard(task,canManage);
        }
        if(tasks.length()>visible){
            TextView more=label((tasks.length()-visible)+" more tasks are available in the Official work queue.",0xFFB9D7D8,9,false);
            more.setPadding(dp(3),dp(8),dp(3),dp(2));
            addView(more);
        }
    }

    private void addTaskCard(JSONObject task, boolean canManage) {
        LinearLayout card=new LinearLayout(context);
        card.setOrientation(VERTICAL);
        card.setPadding(dp(11),dp(10),dp(11),dp(10));
        card.setBackground(background(0xFFFAFCFB,0xFFE9F2EF,0x668FC1B6,13));
        LinearLayout.LayoutParams cardLp=new LinearLayout.LayoutParams(-1,-2);
        cardLp.topMargin=dp(8);
        addView(card,cardLp);

        TextView name=label(task.optString("title","Untitled task"),0xFF153E4B,12,true);
        name.setMaxLines(2);
        card.addView(name);
        String status=task.optString("status","open").replace('_',' ').toUpperCase(Locale.ROOT);
        String priority=task.optString("priority","normal").toUpperCase(Locale.ROOT);
        TextView statusView=label(status+"  ·  "+priority+" PRIORITY",priority.equals("URGENT")?0xFFB94F3B:0xFF356A70,8,true);
        LinearLayout.LayoutParams statusLp=new LinearLayout.LayoutParams(-1,-2);
        statusLp.topMargin=dp(5);
        card.addView(statusView,statusLp);
        String assigned=task.optString("assigned_to_name","Employee");
        String branch=task.optString("branch_name","Branch");
        String due=formatDue(task.optString("due_at",""));
        TextView meta=label("To: "+assigned+"   ·   "+branch+"   ·   Due: "+due,0xFF61777B,8,false);
        LinearLayout.LayoutParams metaLp=new LinearLayout.LayoutParams(-1,-2);
        metaLp.topMargin=dp(6);
        card.addView(meta,metaLp);
        String description=task.optString("description","");
        if(!description.isEmpty()){
            TextView detail=label(description,0xFF4E676D,9,false);
            detail.setMaxLines(3);
            LinearLayout.LayoutParams detailLp=new LinearLayout.LayoutParams(-1,-2);
            detailLp.topMargin=dp(6);
            card.addView(detail,detailLp);
        }

        long taskId=task.optLong("id",0);
        int version=task.optInt("version",1);
        String currentUser=data.optString("current_user_id","");
        boolean mine=currentUser.equals(task.optString("assigned_to_user_id",""));
        LinearLayout actionsRow=new LinearLayout(context);
        actionsRow.setOrientation(HORIZONTAL);
        actionsRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        actionsRow.setPadding(0,dp(7),0,0);
        boolean hasActions=false;
        if(mine && !canManage){
            if("open".equals(task.optString("status"))){addAction(actionsRow,"Start","start",taskId,version,"", "");hasActions=true;}
            else if("in_progress".equals(task.optString("status"))){
                addAction(actionsRow,"Submit review","submit_for_review",taskId,version,"","");
                addAction(actionsRow,"Blocked","block",taskId,version,"","");
                hasActions=true;
            }else if("blocked".equals(task.optString("status"))){addAction(actionsRow,"Resume","resume",taskId,version,"","");hasActions=true;}
        }
        if(canManage){
            String taskStatus=task.optString("status");
            if("awaiting_review".equals(taskStatus)){
                addAction(actionsRow,"Approve","approve",taskId,version,"","");
                addAction(actionsRow,"Return","reject",taskId,version,"","");
                hasActions=true;
            }else if("completed".equals(taskStatus)||"cancelled".equals(taskStatus)){
                addAction(actionsRow,"Reopen","reopen",taskId,version,"","");
                hasActions=true;
            }else{
                addAction(actionsRow,"Cancel","cancel",taskId,version,"","");
                hasActions=true;
            }
            addAction(actionsRow,"Reassign","reassign",taskId,version,"","");
            hasActions=true;
        }
        if(hasActions)card.addView(actionsRow);

        Button history=button("View activity history",false);
        history.setOnClickListener(v->showHistory(taskId,task.optString("title","Task")));
        LinearLayout.LayoutParams historyLp=new LinearLayout.LayoutParams(-1,dp(34));
        historyLp.topMargin=dp(7);
        card.addView(history,historyLp);
    }

    private void addAction(LinearLayout row,String text,String action,long id,int version,String note,String assignee) {
        Button button=button(text,action.equals("approve")||action.equals("start")||action.equals("submit_for_review")||action.equals("resume"));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(34),1);
        lp.rightMargin=dp(4);
        button.setOnClickListener(v->{
            if("reassign".equals(action))showReassignDialog(id,version);
            else showActionNote(id,version,action);
        });
        row.addView(button,lp);
    }

    private void showActionNote(long id,int version,String action) {
        EditText note=new EditText(context);
        note.setHint(action.equals("reject")?"Describe the correction required":"Optional task note");
        note.setMinLines(action.equals("reject")?2:1);
        new AlertDialog.Builder(context)
            .setTitle(action.replace('_',' ').toUpperCase(Locale.ROOT))
            .setView(note)
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Continue",(dialog,which)->{
                String value=note.getText()==null?"":note.getText().toString().trim();
                if("reject".equals(action)&&value.isEmpty()){
                    Toast.makeText(context,"A correction note is required.",Toast.LENGTH_SHORT).show();
                    return;
                }
                if(actions!=null)actions.update(id,version,action,value,"");
            }).show();
    }

    private void showReassignDialog(long id,int version) {
        JSONArray assignees=data.optJSONArray("assignees");
        if(assignees==null||assignees.length()==0){Toast.makeText(context,"No eligible employees found.",Toast.LENGTH_SHORT).show();return;}
        ArrayList<String> labels=new ArrayList<>();
        ArrayList<String> ids=new ArrayList<>();
        for(int i=0;i<assignees.length();i++){
            JSONObject item=assignees.optJSONObject(i);if(item==null)continue;
            labels.add(item.optString("display_name",item.optString("staff_code","Employee"))+" · "+item.optString("role",""));
            ids.add(item.optString("user_id",""));
        }
        Spinner spinner=new Spinner(context);
        spinner.setAdapter(new ArrayAdapter<>(context,android.R.layout.simple_spinner_dropdown_item,labels));
        new AlertDialog.Builder(context).setTitle("Reassign task")
            .setView(spinner).setNegativeButton("Cancel",null)
            .setPositiveButton("Reassign",(dialog,which)->{
                int at=spinner.getSelectedItemPosition();
                if(at>=0&&at<ids.size()&&actions!=null)actions.update(id,version,"reassign","",ids.get(at));
            }).show();
    }

    private void showHistory(long taskId,String taskTitle) {
        JSONArray events=data.optJSONArray("history");
        StringBuilder text=new StringBuilder();
        if(events!=null){
            for(int i=0;i<events.length();i++){
                JSONObject event=events.optJSONObject(i);
                if(event==null||event.optLong("task_id")!=taskId)continue;
                if(text.length()>0)text.append("\n\n");
                text.append(event.optString("actor_name","Employee"))
                    .append(" · ").append(event.optString("action","updated").replace('_',' '))
                    .append("\n").append(formatDue(event.optString("created_at","")));
                String note=event.optString("note","");
                if(!note.isEmpty())text.append("\n").append(note);
            }
        }
        if(text.length()==0)text.append("No activity history is available in this saved snapshot.");
        ScrollView scroll=new ScrollView(context);
        TextView content=label(text.toString(),0xFF244953,11,false);
        content.setPadding(dp(12),dp(12),dp(12),dp(12));
        scroll.addView(content);
        new AlertDialog.Builder(context).setTitle(taskTitle+" · history").setView(scroll).setPositiveButton("Close",null).show();
    }

    private void showCreateDialog() {
        JSONArray assignees=data.optJSONArray("assignees");
        JSONArray branches=data.optJSONArray("branches");
        if(assignees==null||assignees.length()==0){Toast.makeText(context,"No eligible employees are available for assignment.",Toast.LENGTH_LONG).show();return;}
        EditText title=new EditText(context);title.setSingleLine(true);title.setHint("Task title *");
        EditText description=new EditText(context);description.setHint("Instructions / expected result");description.setMinLines(2);
        Spinner assigneeSpinner=new Spinner(context);
        ArrayList<String> employeeLabels=new ArrayList<>(),employeeIds=new ArrayList<>();
        ArrayList<JSONObject> employeeRows=new ArrayList<>();
        for(int i=0;i<assignees.length();i++){
            JSONObject person=assignees.optJSONObject(i);if(person!=null)employeeRows.add(person);
        }
        Spinner branchSpinner=new Spinner(context);
        ArrayList<String> branchLabels=new ArrayList<>();ArrayList<Integer> branchIds=new ArrayList<>();
        if(branches!=null){
            for(int i=0;i<branches.length();i++){
                JSONObject b=branches.optJSONObject(i);if(b==null)continue;
                branchLabels.add(b.optString("branch_name","Branch"));
                branchIds.add(b.optInt("id",0));
            }
        }
        branchSpinner.setAdapter(new ArrayAdapter<>(context,android.R.layout.simple_spinner_dropdown_item,branchLabels));
        Runnable filterEmployees=()->{
            employeeLabels.clear();employeeIds.clear();
            int branchAt=branchSpinner.getSelectedItemPosition();
            int selectedBranch=branchAt>=0&&branchAt<branchIds.size()?branchIds.get(branchAt):0;
            for(JSONObject person:employeeRows){
                if(selectedBranch>0&&person.optInt("branch_id",0)!=selectedBranch)continue;
                employeeLabels.add(person.optString("display_name",person.optString("staff_code","Employee"))+" · "+person.optString("role",""));
                employeeIds.add(person.optString("user_id",""));
            }
            assigneeSpinner.setAdapter(new ArrayAdapter<>(context,android.R.layout.simple_spinner_dropdown_item,employeeLabels));
            if(employeeIds.isEmpty())Toast.makeText(context,"No active employee found in this branch.",Toast.LENGTH_SHORT).show();
        };
        filterEmployees.run();
        branchSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(android.widget.AdapterView<?> parent,View view,int position,long id){filterEmployees.run();}
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent){}
        });
        Spinner priority=new Spinner(context);
        String[] priorityValues={"normal","low","high","urgent"};
        priority.setAdapter(new ArrayAdapter<>(context,android.R.layout.simple_spinner_dropdown_item,priorityValues));
        Spinner category=new Spinner(context);
        String[] categoryValues={"general","sales","customer_service","warehouse","purchasing","finance","delivery","quality","maintenance"};
        category.setAdapter(new ArrayAdapter<>(context,android.R.layout.simple_spinner_dropdown_item,categoryValues));
        final String[] dueAt={""};
        Button dueButton=button("Choose optional due date",false);
        dueButton.setOnClickListener(v->{
            Calendar cal=Calendar.getInstance(TimeZone.getTimeZone("Asia/Karachi"));
            new DatePickerDialog(context,(picker,year,month,day)->{
                dueAt[0]=String.format(Locale.US,"%04d-%02d-%02dT17:00:00+05:00",year,month+1,day);
                dueButton.setText(String.format(Locale.US,"Due %04d-%02d-%02d · 5:00 PM PKT",year,month+1,day));
            },cal.get(Calendar.YEAR),cal.get(Calendar.MONTH),cal.get(Calendar.DAY_OF_MONTH)).show();
        });
        LinearLayout form=new LinearLayout(context);form.setOrientation(VERTICAL);form.setPadding(dp(5),dp(2),dp(5),dp(2));
        form.addView(title);form.addView(description);
        if(branchLabels.size()>1){form.addView(label("Branch",0xFF244953,10,true));form.addView(branchSpinner);}
        form.addView(label("Assign to",0xFF244953,10,true));form.addView(assigneeSpinner);
        form.addView(label("Priority",0xFF244953,10,true));form.addView(priority);
        form.addView(label("Category",0xFF244953,10,true));form.addView(category);
        form.addView(dueButton);
        ScrollView scroller=new ScrollView(context);scroller.addView(form);
        new AlertDialog.Builder(context).setTitle("Create & assign a task").setView(scroller)
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Assign",(dialog,which)->{
                String titleText=title.getText()==null?"":title.getText().toString().trim();
                int assigneeIndex=assigneeSpinner.getSelectedItemPosition();
                if(titleText.length()<2||assigneeIndex<0||assigneeIndex>=employeeIds.size()){
                    Toast.makeText(context,"Enter a task title and choose an employee.",Toast.LENGTH_LONG).show();return;
                }
                int branchIndex=branchSpinner.getSelectedItemPosition();
                int branchId=branchIndex>=0&&branchIndex<branchIds.size()?branchIds.get(branchIndex):0;
                JSONObject body=new JSONObject();
                try{
                    body.put("title",titleText);
                    body.put("description",description.getText()==null?"":description.getText().toString().trim());
                    body.put("assigned_to_user_id",employeeIds.get(assigneeIndex));
                    body.put("branch_id",branchId);
                    body.put("priority",String.valueOf(priority.getSelectedItem()));
                    body.put("category",String.valueOf(category.getSelectedItem()));
                    body.put("due_at",dueAt[0].isEmpty()?JSONObject.NULL:dueAt[0]);
                }catch(Exception ignored){}
                if(actions!=null)actions.create(body);
            }).show();
    }

    private String formatDue(String value) {
        if(value==null||value.isEmpty())return "—";
        try{
            SimpleDateFormat in=new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss",Locale.US);
            in.setTimeZone(TimeZone.getTimeZone("UTC"));
            Date parsed;
            try{parsed=new Date(Date.parse(value));}catch(Exception ignored){parsed=in.parse(value);}
            if(parsed==null)return value;
            SimpleDateFormat out=new SimpleDateFormat("dd MMM, hh:mm a",Locale.US);
            out.setTimeZone(TimeZone.getTimeZone("Asia/Karachi"));
            return out.format(parsed)+" PKT";
        }catch(Exception error){return value;}
    }
}
