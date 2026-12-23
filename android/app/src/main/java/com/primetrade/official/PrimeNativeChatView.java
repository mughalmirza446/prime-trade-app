package com.primetrade.official;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Native PRIME TRADE employee messenger.
 *
 * Uses the authenticated Official app session for every request. The server
 * remains the authority for workspace membership and conversation privacy.
 */
public final class PrimeNativeChatView extends LinearLayout {
    private static final int NAVY=0xFF0C2937;
    private static final int TEAL=0xFF18776F;
    private static final int MUTED=0xFF6B8088;
    private static final int BORDER=0xFFDCE7E5;
    private static final int PAPER=0xFFF7FAF9;
    private static final int GOLD=0xFFD9B878;
    private static final long REFRESH_MS=30000L;

    private final Context context;
    private final NativeWorkspaceView.RemoteAction remote;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable refreshRunnable=()->{
        if(!isAttachedToWindow())return;
        refresh(false);
        handler.postDelayed(this.refreshRunnable,REFRESH_MS);
    };

    private JSONArray conversations=new JSONArray();
    private JSONArray directory=new JSONArray();
    private JSONArray messages=new JSONArray();
    private JSONArray participants=new JSONArray();
    private String currentConversationId="";
    private String currentType="direct";
    private String currentTitle="";
    private boolean refreshing=false;
    private boolean sending=false;
    private EditText composer;
    private TextView status;
    private ScrollView messageScroll;
    private LinearLayout messageList;
    private boolean showConversation=false;
    private boolean hasMoreMessages=false;
    private boolean loadingOlderMessages=false;
    private boolean preserveScrollOnRender=false;
    private int previousScrollY=0;
    private int previousContentHeight=0;

    public PrimeNativeChatView(Context context,NativeWorkspaceView.RemoteAction remote){
        super(context);
        this.context=context;
        this.remote=remote;
        setOrientation(VERTICAL);
        setPadding(dp(2),dp(3),dp(2),dp(8));
        setFocusableInTouchMode(true);
        showList();
        loadConversations();
    }

    private int dp(float value){
        return (int)(value*getResources().getDisplayMetrics().density+0.5f);
    }
    private GradientDrawable surface(int color,int stroke){
        GradientDrawable d=new GradientDrawable();
        d.setColor(color);d.setCornerRadius(dp(16));
        if(stroke!=0)d.setStroke(dp(1),stroke);
        return d;
    }
    private TextView label(String value,int size,int color,boolean bold){
        TextView t=new TextView(context);
        t.setText(value);t.setTextSize(size);t.setTextColor(color);
        if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }
    private Button button(String text,boolean primary){
        Button b=new Button(context);
        b.setText(text);b.setAllCaps(false);b.setTextSize(11);
        b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        b.setTextColor(primary?Color.WHITE:NAVY);
        b.setBackground(surface(primary?TEAL:Color.WHITE,primary?TEAL:BORDER));
        b.setMinHeight(dp(42));b.setPadding(dp(10),0,dp(10),0);
        return b;
    }
    private LinearLayout row(){
        LinearLayout box=new LinearLayout(context);
        box.setOrientation(HORIZONTAL);box.setGravity(Gravity.CENTER_VERTICAL);
        return box;
    }
    private LinearLayout column(){
        LinearLayout box=new LinearLayout(context);
        box.setOrientation(VERTICAL);
        return box;
    }
    private LinearLayout.LayoutParams lp(int width,int height){
        return new LinearLayout.LayoutParams(width<0?width:dp(width),height<0?height:dp(height));
    }
    private void call(String path,String method,JSONObject body,NativeWorkspaceView.RemoteCallback callback){
        if(remote==null){if(callback!=null)callback.complete(null,"Connect to PRIME TRADE to use Messages.");return;}
        remote.request(path,method,body,(data,error)->post(()->{
            if(callback!=null)callback.complete(data,error);
        }));
    }
    private JSONObject payload(String action){
        JSONObject out=new JSONObject();
        try{out.put("action",action);}catch(Exception ignored){}
        return out;
    }
    private String initials(String name){
        String[] parts=String.valueOf(name==null?"PT":name).trim().split("\\s+");
        String out="";
        for(String p:parts){if(!p.isEmpty()&&out.length()<2)out+=p.substring(0,1);}
        return out.isEmpty()?"PT":out.toUpperCase(java.util.Locale.ROOT);
    }
    private String time(String iso){
        if(iso==null||iso.trim().isEmpty())return "";
        try{
            java.text.SimpleDateFormat parse=new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss",java.util.Locale.US);
            parse.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
            java.util.Date d=parse.parse(iso.substring(0,Math.min(19,iso.length())));
            if(d==null)return "";
            java.text.SimpleDateFormat out=new java.text.SimpleDateFormat("hh:mm a",new java.util.Locale("en","PK"));
            out.setTimeZone(java.util.TimeZone.getTimeZone("Asia/Karachi"));
            return out.format(d);
        }catch(Exception ignored){return "";}
    }
    private void say(String text){
        if(status!=null)status.setText(text==null?"":text);
        if(text!=null&&!text.isEmpty())Toast.makeText(context,text,Toast.LENGTH_SHORT).show();
    }

    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();
        handler.removeCallbacks(refreshRunnable);
        handler.postDelayed(refreshRunnable,REFRESH_MS);
        refresh(false);
    }
    @Override protected void onDetachedFromWindow(){
        handler.removeCallbacks(refreshRunnable);
        super.onDetachedFromWindow();
    }

    private void refresh(boolean showLoading){
        if(refreshing)return;
        refreshing=true;
        loadConversations(()->{
            if(showConversation&&!TextUtils.isEmpty(currentConversationId)){
                captureChatScrollPosition();
                loadMessages(false,()->{});
            }
            refreshing=false;
        },error->{refreshing=false;if(status!=null)status.setText(error);});
    }

    private void loadConversations(){
        loadConversations(()->{},error->{if(status!=null)status.setText(error);});
    }
    private void loadConversations(Runnable done,java.util.function.Consumer<String> failed){
        call("/api/chat?action=conversations","GET",null,(data,error)->{
            if(error!=null||data==null){if(failed!=null)failed.accept(error==null?"Could not load chats.":error);return;}
            conversations=data.optJSONArray("conversations");
            if(conversations==null)conversations=new JSONArray();
            if(done!=null)done.run();
            if(!showConversation)showList();
        });
    }

    private void showList(){
        showConversation=false;currentConversationId="";composer=null;
        hasMoreMessages=false;loadingOlderMessages=false;preserveScrollOnRender=false;
        removeAllViews();
        LinearLayout head=column();
        head.setPadding(dp(14),dp(14),dp(14),dp(12));
        head.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xFF102F40,0xFF176D68}));
        TextView kicker=label("PRIME TRADE  ·  PRIVATE MESSENGER",9,0xFFD8C49B,true);
        TextView title=label("Messages",21,Color.WHITE,true);
        TextView sub=label("Private employee chats and team groups",10,0xFFD3E2E2,false);
        head.addView(kicker);head.addView(title,lp(-1,32));head.addView(sub);
        addView(head,lp(-1,-2));

        LinearLayout controls=row();controls.setPadding(dp(1),dp(10),dp(1),dp(7));
        Button newChat=button("＋ New chat",true);
        Button newGroup=button("✦ New group",false);
        LinearLayout.LayoutParams actionLp=new LinearLayout.LayoutParams(0,dp(43),1);
        actionLp.rightMargin=dp(6);
        controls.addView(newChat,actionLp);
        LinearLayout.LayoutParams groupLp=new LinearLayout.LayoutParams(0,dp(43),1);
        groupLp.leftMargin=dp(6);
        controls.addView(newGroup,groupLp);
        addView(controls,lp(-1,-2));

        status=label("",10,0xFF9A7040,false);
        addView(status,lp(-1,-2));

        ScrollView listScroll=new ScrollView(context);
        listScroll.setFillViewport(true);
        LinearLayout list=column();
        list.setPadding(dp(2),dp(6),dp(2),dp(18));
        listScroll.addView(list);
        if(conversations.length()==0){
            LinearLayout empty=column();empty.setGravity(Gravity.CENTER);empty.setPadding(dp(16),dp(40),dp(16),dp(40));
            TextView icon=label("✉",32,TEAL,true);icon.setGravity(Gravity.CENTER);
            TextView emptyTitle=label("No conversations yet",16,NAVY,true);emptyTitle.setGravity(Gravity.CENTER);
            TextView emptySub=label("Start a private chat with an active PRIME TRADE employee, or create a team group.",11,MUTED,false);emptySub.setGravity(Gravity.CENTER);
            empty.addView(icon,lp(-1,48));empty.addView(emptyTitle,lp(-1,36));empty.addView(emptySub,lp(-1,-2));list.addView(empty,lp(-1,-2));
        }else{
            TextView section=label("RECENT CONVERSATIONS",9,MUTED,true);
            section.setPadding(dp(7),dp(5),dp(7),dp(7));list.addView(section);
            for(int i=0;i<conversations.length();i++){
                JSONObject c=conversations.optJSONObject(i);if(c==null)continue;
                String id=c.optString("id","");if(id.isEmpty())continue;String type=c.optString("type","direct");
                String name="group".equals(type)?c.optString("title","PRIME TRADE Group"):c.optString("peer_names","PRIME TRADE Employee");
                String preview=c.optString("last_message","Start a conversation");
                if(!c.optString("last_sender_name","").isEmpty())preview=c.optString("last_sender_name")+": "+preview;
                int unread=c.optInt("unread_count",0);
                LinearLayout tile=row();tile.setPadding(dp(11),dp(11),dp(11),dp(11));tile.setBackground(surface(Color.WHITE,BORDER));
                LinearLayout.LayoutParams tileLp=lp(-1,-2);tileLp.bottomMargin=dp(8);list.addView(tile,tileLp);
                TextView avatar=label("group".equals(type)?"✦":initials(name),13,Color.WHITE,true);
                avatar.setGravity(Gravity.CENTER);avatar.setBackground(surface("group".equals(type)?0xFF94703C:0xFF1B6F68,0));
                tile.addView(avatar,lp(43,43));
                LinearLayout copy=column();copy.setPadding(dp(10),0,dp(4),0);
                LinearLayout.LayoutParams copyLp=new LinearLayout.LayoutParams(0,-2,1);tile.addView(copy,copyLp);
                copy.addView(label(name,12,NAVY,true));
                TextView desc=label(preview,10,MUTED,false);desc.setMaxLines(1);desc.setEllipsize(TextUtils.TruncateAt.END);
                copy.addView(desc,lp(-1,22));
                if(unread>0){TextView badge=label(unread>99?"99+":String.valueOf(unread),10,Color.WHITE,true);badge.setGravity(Gravity.CENTER);badge.setBackground(surface(TEAL,0));tile.addView(badge,lp(30,26));}
                tile.setOnClickListener(v->openConversation(id));
            }
        }
        LinearLayout.LayoutParams scrollLp=new LinearLayout.LayoutParams(-1,dp(350));
        scrollLp.topMargin=dp(2);addView(listScroll,scrollLp);

        newChat.setOnClickListener(v->loadDirectory(false,""));
        newGroup.setOnClickListener(v->loadDirectory(true,""));
    }

    private void loadDirectory(boolean group,String conversationId){
        say("Loading active PRIME TRADE employees…");
        call("/api/chat?action=directory","GET",null,(data,error)->{
            if(error!=null||data==null){say(error==null?"Employee directory unavailable.":error);return;}
            directory=data.optJSONArray("employees");if(directory==null)directory=new JSONArray();
            if(group)showGroupDialog(false,conversationId);
            else showDirectoryDialog();
        });
    }
    private void showDirectoryDialog(){
        if(directory.length()==0){say("No active employees are available.");return;}
        String[] labels=new String[directory.length()];
        for(int i=0;i<directory.length();i++){
            JSONObject p=directory.optJSONObject(i);
            labels[i]=p==null?"Employee":p.optString("display_name","Employee")+" · "+p.optString("position",p.optString("role",""));
        }
        new AlertDialog.Builder(context).setTitle("Start a private chat")
                .setItems(labels,(dialog,which)->{
                    JSONObject person=directory.optJSONObject(which);
                    if(person!=null)createDirect(person.optString("user_id",""));
                }).setNegativeButton("Cancel",null).show();
    }

    private void createDirect(String userId){
        JSONObject body=payload("create_direct");
        try{body.put("user_id",userId);}catch(Exception ignored){}
        call("/api/chat","POST",body,(data,error)->{
            if(error!=null||data==null){say(error==null?"Could not create private chat.":error);return;}
            loadConversations(()->openConversation(data.optString("conversation_id","")),this::say);
        });
    }

    private void showGroupDialog(boolean addMembers,String conversationId){
        Set<String> already=new HashSet<>();
        if(addMembers){
            for(int i=0;i<participants.length();i++){
                JSONObject p=participants.optJSONObject(i);if(p!=null)already.add(p.optString("user_id",""));
            }
        }
        java.util.ArrayList<JSONObject> choices=new java.util.ArrayList<>();
        for(int i=0;i<directory.length();i++){
            JSONObject p=directory.optJSONObject(i);if(p==null)continue;
            if(!already.contains(p.optString("user_id","")))choices.add(p);
        }
        if(choices.isEmpty()){say("No more active employees can be added.");return;}
        LinearLayout form=column();form.setPadding(dp(10),dp(6),dp(10),dp(4));
        EditText groupName=null;
        if(!addMembers){
            groupName=new EditText(context);groupName.setSingleLine(true);groupName.setHint("Group name");groupName.setText("PRIME TRADE Team");
            form.addView(groupName,lp(-1,48));
        }
        ScrollView scroll=new ScrollView(context);LinearLayout list=column();
        CheckBox[] checks=new CheckBox[choices.size()];
        for(int i=0;i<choices.size();i++){
            JSONObject p=choices.get(i);
            CheckBox check=new CheckBox(context);
            check.setText(p.optString("display_name","Employee")+" · "+p.optString("position",p.optString("role","")));
            check.setTextSize(11);check.setTextColor(NAVY);check.setButtonTintList(android.content.res.ColorStateList.valueOf(TEAL));
            checks[i]=check;list.addView(check,lp(-1,44));
        }
        scroll.addView(list);form.addView(scroll,lp(-1,Math.min(dp(300),dp(choices.size()*45))));
        EditText finalGroupName=groupName;
        new AlertDialog.Builder(context).setTitle(addMembers?"Add group members":"Create PRIME TRADE group")
                .setView(form).setNegativeButton("Cancel",null)
                .setPositiveButton(addMembers?"Add members":"Create group",(dialog,which)->{
                    JSONArray ids=new JSONArray();int count=0;
                    for(int i=0;i<checks.length;i++)if(checks[i].isChecked()){
                        ids.put(choices.get(i).optString("user_id",""));count++;
                    }
                    if(count==0){say("Select at least one employee.");return;}
                    JSONObject body=payload(addMembers?"add_members":"create_group");
                    try{
                        body.put("member_ids",ids);
                        if(addMembers)body.put("conversation_id",conversationId);
                        else body.put("title",finalGroupName==null?"PRIME TRADE Team":finalGroupName.getText().toString().trim());
                    }catch(Exception ignored){}
                    call("/api/chat","POST",body,(data,error)->{
                        if(error!=null||data==null){say(error==null?"Group action failed.":error);return;}
                        if(addMembers){say("Group members added.");loadMessages(false,()->{});}
                        else loadConversations(()->openConversation(data.optString("conversation_id","")),this::say);
                    });
                }).show();
    }

    private void openConversation(String id){
        if(TextUtils.isEmpty(id))return;
        currentConversationId=id;showConversation=true;
        loadMessages(true,()->{});
    }
    private void loadMessages(boolean markRead,Runnable done){
        if(TextUtils.isEmpty(currentConversationId))return;
        String path="/api/chat?action=messages&conversation_id="+currentConversationId;
        call(path,"GET",null,(data,error)->{
            if(error!=null||data==null){preserveScrollOnRender=false;say(error==null?"Could not load messages.":error);return;}
            JSONObject conversation=data.optJSONObject("conversation");
            currentType=conversation==null?"direct":conversation.optString("type","direct");
            currentTitle=conversation==null?"PRIME TRADE conversation":
                    ("group".equals(currentType)?conversation.optString("title","PRIME TRADE Group"):
                            peerName(conversations,currentConversationId));
            messages=data.optJSONArray("messages");if(messages==null)messages=new JSONArray();
            hasMoreMessages=data.optBoolean("has_more",false);
            participants=data.optJSONArray("participants");if(participants==null)participants=new JSONArray();
            renderConversation();
            if(markRead){
                JSONObject body=payload("mark_read");
                try{body.put("conversation_id",currentConversationId);}catch(Exception ignored){}
                call("/api/chat","POST",body,(ignored,readError)->{});
            }
            if(done!=null)done.run();
        });
    }
    private String peerName(JSONArray rows,String id){
        for(int i=0;i<rows.length();i++){
            JSONObject c=rows.optJSONObject(i);
            if(c!=null&&id.equals(c.optString("id","")))return c.optString("peer_names","PRIME TRADE Employee");
        }
        return "PRIME TRADE Employee";
    }

    private void captureChatScrollPosition(){
        if(messageScroll==null||messageList==null||!showConversation)return;
        previousScrollY=messageScroll.getScrollY();
        previousContentHeight=messageList.getHeight();
        preserveScrollOnRender=true;
    }

    private void loadOlderMessages(){
        if(loadingOlderMessages||!hasMoreMessages||TextUtils.isEmpty(currentConversationId)||messages.length()==0)return;
        JSONObject first=messages.optJSONObject(0);
        long beforeId=first==null?0:first.optLong("id",0);
        if(beforeId<=0){say("Earlier messages could not be identified safely.");return;}
        loadingOlderMessages=true;
        captureChatScrollPosition();
        String path="/api/chat?action=messages&conversation_id="+currentConversationId+"&before_id="+beforeId;
        call(path,"GET",null,(data,error)->{
            loadingOlderMessages=false;
            if(error!=null||data==null){preserveScrollOnRender=false;say(error==null?"Earlier messages could not be loaded.":error);return;}
            JSONArray older=data.optJSONArray("messages");
            JSONArray merged=new JSONArray();
            if(older!=null)for(int i=0;i<older.length();i++)merged.put(older.optJSONObject(i));
            for(int i=0;i<messages.length();i++)merged.put(messages.optJSONObject(i));
            messages=merged;
            hasMoreMessages=data.optBoolean("has_more",false);
            renderConversation();
        });
    }

    private void renderConversation(){
        String draft=composer==null?"":composer.getText().toString();
        boolean restoreComposerFocus=composer!=null&&composer.hasFocus();
        int draftCursor=composer==null?0:composer.getSelectionStart();
        showConversation=true;removeAllViews();
        LinearLayout header=row();header.setPadding(dp(7),dp(8),dp(7),dp(8));header.setBackground(surface(0xFFF8FBFA,BORDER));
        Button back=button("‹ Chats",false);header.addView(back,lp(78,42));
        LinearLayout titleBox=column();titleBox.setPadding(dp(9),0,dp(3),0);
        TextView name=label(currentTitle,13,NAVY,true);name.setMaxLines(1);name.setEllipsize(TextUtils.TruncateAt.END);
        StringBuilder sub=new StringBuilder();
        for(int i=0;i<participants.length();i++){JSONObject p=participants.optJSONObject(i);if(p!=null){if(sub.length()>0)sub.append(" · ");sub.append(p.optString("display_name","Employee"));}}
        titleBox.addView(name);titleBox.addView(label(sub.toString(),8,MUTED,false));
        header.addView(titleBox,new LinearLayout.LayoutParams(0,-2,1));
        JSONObject me=null;boolean admin=false;
        for(int i=0;i<participants.length();i++){JSONObject p=participants.optJSONObject(i);if(p!=null&&p.optBoolean("is_me"))admin=p.optBoolean("is_admin");}
        if("group".equals(currentType)&&admin){
            Button add=button("+",false);header.addView(add,lp(42,42));add.setOnClickListener(v->loadDirectory(true,currentConversationId));
        }
        if("group".equals(currentType)){
            Button leave=button("Leave",false);header.addView(leave,lp(60,42));
            leave.setOnClickListener(v->new AlertDialog.Builder(context).setTitle("Leave group?")
                    .setMessage("You will no longer receive this group's messages.")
                    .setNegativeButton("Cancel",null).setPositiveButton("Leave",(d,w)->{
                        JSONObject body=payload("leave_group");try{body.put("conversation_id",currentConversationId);}catch(Exception ignored){}
                        call("/api/chat","POST",body,(data,error)->{if(error!=null)say(error);else{currentConversationId="";showList();loadConversations();}});
                    }).show());
        }
        addView(header,lp(-1,-2));
        status=label("",9,0xFF9A7040,false);addView(status,lp(-1,26));
        Button older=button("Load earlier messages",false);
        older.setVisibility(hasMoreMessages?View.VISIBLE:View.GONE);
        older.setEnabled(!loadingOlderMessages);
        older.setOnClickListener(v->loadOlderMessages());
        addView(older,lp(-1,38));

        messageScroll=new ScrollView(context);messageScroll.setFillViewport(true);
        messageList=column();messageList.setPadding(dp(6),dp(10),dp(6),dp(14));messageScroll.addView(messageList);
        for(int i=0;i<messages.length();i++){
            JSONObject m=messages.optJSONObject(i);if(m==null)continue;
            boolean mine=m.optBoolean("is_mine");LinearLayout bubble=column();
            bubble.setPadding(dp(11),dp(8),dp(11),dp(7));
            bubble.setBackground(surface(mine?0xFFE5F4ED:Color.WHITE,mine?0xFFC5E1D7:BORDER));
            TextView text=label(m.optString("body",""),12,mine?0xFF174B4A:0xFF2D4950,false);
            text.setGravity(Gravity.TOP);text.setMaxWidth(dp(290));text.setMaxLines(14);
            if(m.optString("body","").isEmpty()&& !m.isNull("deleted_at"))text.setText("Message deleted");
            if("group".equals(currentType)&&!mine)bubble.addView(label(m.optString("sender_name","Employee"),9,TEAL,true));
            bubble.addView(text);
            bubble.addView(label(time(m.optString("created_at",""))+(mine?" · You":""),8,MUTED,false));
            LinearLayout line=row();line.setGravity(mine?Gravity.RIGHT:Gravity.LEFT);
            LinearLayout.LayoutParams bubbleLp=new LinearLayout.LayoutParams(-2,-2);
            bubbleLp.setMargins(dp(mine?36:0),dp(3),dp(mine?0:36),dp(3));
            line.addView(bubble,bubbleLp);messageList.addView(line,lp(-1,-2));
        }
        LinearLayout.LayoutParams scrollLp=new LinearLayout.LayoutParams(-1,dp(330));scrollLp.topMargin=dp(5);
        addView(messageScroll,scrollLp);
        final boolean preserve=preserveScrollOnRender;
        final int restoreY=previousScrollY,restoreHeight=previousContentHeight;
        preserveScrollOnRender=false;
        if(preserve){
            messageScroll.post(()->{
                int newHeight=messageList.getHeight();
                messageScroll.scrollTo(0,Math.max(0,restoreY+newHeight-restoreHeight));
            });
        }else{
            messageScroll.post(()->messageScroll.fullScroll(View.FOCUS_DOWN));
        }
        LinearLayout compose=row();compose.setPadding(dp(3),dp(8),dp(3),dp(6));
        composer=new EditText(context);composer.setHint("Type your message…");composer.setTextSize(12);
        composer.setTextColor(NAVY);composer.setHintTextColor(MUTED);
        composer.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        composer.setMinLines(1);composer.setMaxLines(4);
        composer.setBackground(surface(Color.WHITE,BORDER));composer.setPadding(dp(12),dp(8),dp(12),dp(8));
        composer.setText(draft);
        compose.addView(composer,new LinearLayout.LayoutParams(0,dp(50),1));
        Button send=button("➤",true);LinearLayout.LayoutParams sendLp=lp(54,48);sendLp.leftMargin=dp(7);compose.addView(send,sendLp);
        send.setOnClickListener(v->sendMessage());
        addView(compose,lp(-1,-2));
        TextView privacy=label("Private to current chat members · HTTPS · Not end-to-end encrypted",8,MUTED,false);
        privacy.setPadding(dp(6),dp(4),dp(6),dp(2));
        addView(privacy,lp(-1,-2));
        if(restoreComposerFocus){
            final EditText restoreField=composer;
            final int safeCursor=Math.max(0,Math.min(draftCursor,restoreField.length()));
            restoreField.post(()->{restoreField.requestFocus();restoreField.setSelection(safeCursor);});
        }
        back.setOnClickListener(v->{currentConversationId="";showList();loadConversations();});
    }

    private void sendMessage(){
        if(sending||TextUtils.isEmpty(currentConversationId)||composer==null)return;
        String text=composer.getText().toString().trim();
        if(text.isEmpty())return;
        if(text.length()>4000){say("Message must be under 4,000 characters.");return;}
        sending=true;
        JSONObject body=payload("send_message");
        try{
            body.put("conversation_id",currentConversationId);
            body.put("body",text);
            body.put("client_message_id",UUID.randomUUID().toString().replace("-",""));
        }catch(Exception ignored){}
        call("/api/chat","POST",body,(data,error)->{
            sending=false;
            if(error!=null){say(error);return;}
            if(composer!=null)composer.setText("");
            loadMessages(true,()->loadConversations());
        });
    }
}
