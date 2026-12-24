package com.primetrade.official;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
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
    private static final long REFRESH_MS=15000L;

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
    private JSONObject currentReadAt=new JSONObject();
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
    private long replyToId=0L;
    private String replyPreview="";
    private Button unreadFilterButton;
    private LinearLayout conversationRows;
    private TextView conversationNoMatches;
    private String conversationSearchText="";
    private boolean unreadOnlyFilter=false;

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
    private void configureMessengerScrollBar(ScrollView scroll){
        if(scroll==null)return;
        scroll.setVerticalScrollBarEnabled(true);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setScrollbarFadingEnabled(false);
        scroll.setScrollBarStyle(View.SCROLLBARS_INSIDE_INSET);
        scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        // Messenger lives inside the workspace's outer ScrollView. Keep swipe gestures
        // with the inner conversation/message list so the outer page cannot steal them.
        scroll.setOnTouchListener((view,event)->{
            int action=event.getActionMasked();
            if(action==android.view.MotionEvent.ACTION_DOWN
                    ||action==android.view.MotionEvent.ACTION_MOVE){
                if(scroll.getParent()!=null)scroll.getParent().requestDisallowInterceptTouchEvent(true);
            }else if(action==android.view.MotionEvent.ACTION_UP
                    ||action==android.view.MotionEvent.ACTION_CANCEL){
                if(scroll.getParent()!=null)scroll.getParent().requestDisallowInterceptTouchEvent(false);
            }
            return false;
        });
        if(android.os.Build.VERSION.SDK_INT>=29){
            GradientDrawable thumb=new GradientDrawable();
            thumb.setColor(TEAL);
            thumb.setCornerRadius(dp(4));
            scroll.setVerticalScrollbarThumbDrawable(thumb);
            GradientDrawable track=new GradientDrawable();
            track.setColor(0x1F18776F);
            track.setCornerRadius(dp(4));
            scroll.setVerticalScrollbarTrackDrawable(track);
            scroll.setScrollBarSize(dp(4));
        }
    }

    private GradientDrawable surface(int color,int stroke){
        GradientDrawable d=new GradientDrawable();
        d.setColor(color);d.setCornerRadius(dp(16));
        if(stroke!=0)d.setStroke(dp(1),stroke);
        return d;
    }
    private GradientDrawable avatarSurface(int color){
        GradientDrawable d=new GradientDrawable();
        d.setColor(color);
        d.setShape(GradientDrawable.OVAL);
        d.setStroke(dp(1),0x44FFFFFF);
        return d;
    }
    private GradientDrawable messageBubbleSurface(boolean mine){
        int[] colors=mine?new int[]{0xFFE9F8EC,0xFFD8F0E0}:new int[]{0xFFFFFFFF,0xFFF7FAF8};
        GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,colors);
        float round=dp(18),tail=dp(6);
        d.setCornerRadii(mine
                ?new float[]{round,round,round,round,tail,tail,round,round}
                :new float[]{round,round,round,round,round,round,tail,tail});
        d.setStroke(dp(1),mine?0xFFC9E6D2:0xFFE2EAE6);
        return d;
    }
    private GradientDrawable composerSurface(){
        GradientDrawable d=new GradientDrawable();
        d.setColor(Color.WHITE);d.setCornerRadius(dp(28));d.setStroke(dp(1),0xFFDCE8E1);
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
    private int readCountForMessage(JSONObject message){
        if(message==null||!message.optBoolean("is_mine"))return 0;
        String created=message.optString("created_at","");
        if(created.length()<19||participants==null)return 0;
        long sentAt=parseChatTimestamp(created);
        if(sentAt<=0)return 0;
        int seen=0;
        for(int i=0;i<participants.length();i++){
            JSONObject participant=participants.optJSONObject(i);
            if(participant==null||participant.optBoolean("is_me"))continue;
            String userId=participant.optString("user_id","");
            if(userId.isEmpty())continue;
            long readAt=parseChatTimestamp(currentReadAt.optString(userId,""));
            if(readAt>0&&readAt>=sentAt)seen++;
        }
        return seen;
    }
    private long parseChatTimestamp(String value){
        if(value==null||value.length()<19)return 0L;
        try{
            java.text.SimpleDateFormat parse=new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss",java.util.Locale.US);
            parse.setLenient(false);
            parse.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
            java.util.Date parsed=parse.parse(value.substring(0,19));
            return parsed==null?0L:parsed.getTime();
        }catch(Exception ignored){return 0L;}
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
        PrimeNativeChatMedia.stopAudioPlayback();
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
        PrimeNativeChatMedia.stopAudioPlayback();
        showConversation=false;currentConversationId="";composer=null;
        hasMoreMessages=false;loadingOlderMessages=false;preserveScrollOnRender=false;
        unreadFilterButton=null;conversationRows=null;conversationNoMatches=null;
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

        LinearLayout searchRow=row();
        searchRow.setPadding(dp(1),dp(2),dp(1),dp(7));
        EditText searchField=new EditText(context);
        searchField.setSingleLine(true);
        searchField.setTextSize(11);
        searchField.setTextColor(NAVY);
        searchField.setHintTextColor(MUTED);
        searchField.setHint("Search employee, group or recent message…");
        searchField.setPadding(dp(13),dp(5),dp(13),dp(5));
        searchField.setBackground(surface(Color.WHITE,BORDER));
        searchField.setText(conversationSearchText);
        searchRow.addView(searchField,new LinearLayout.LayoutParams(0,dp(44),1));
        unreadFilterButton=button(unreadOnlyFilter?"Show all":"Unread only",unreadOnlyFilter);
        LinearLayout.LayoutParams unreadLp=lp(104,44);
        unreadLp.leftMargin=dp(7);
        searchRow.addView(unreadFilterButton,unreadLp);
        addView(searchRow,lp(-1,-2));

        status=label("",10,0xFF9A7040,false);
        addView(status,lp(-1,-2));

        ScrollView listScroll=new ScrollView(context);
        listScroll.setFillViewport(true);
        configureMessengerScrollBar(listScroll);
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
                tile.setTag(c);
                LinearLayout.LayoutParams tileLp=lp(-1,-2);tileLp.bottomMargin=dp(8);list.addView(tile,tileLp);
                TextView avatar=label("group".equals(type)?"✦":initials(name),13,Color.WHITE,true);
                avatar.setGravity(Gravity.CENTER);avatar.setBackground(avatarSurface("group".equals(type)?0xFF94703C:0xFF1B6F68));avatar.setElevation(dp(2));
                tile.addView(avatar,lp(46,46));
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

        conversationRows=list;
        TextView noMatches=label("No conversations match this search.",10,MUTED,false);
        noMatches.setGravity(Gravity.CENTER);
        noMatches.setPadding(dp(12),dp(18),dp(12),dp(18));
        noMatches.setVisibility(View.GONE);
        list.addView(noMatches,lp(-1,-2));
        conversationNoMatches=noMatches;
        searchField.addTextChangedListener(new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){
                conversationSearchText=s==null?"":s.toString();
                applyConversationFilter();
            }
            @Override public void afterTextChanged(Editable s){}
        });
        unreadFilterButton.setOnClickListener(v->{
            unreadOnlyFilter=!unreadOnlyFilter;
            applyConversationFilter();
        });
        applyConversationFilter();

        newChat.setOnClickListener(v->loadDirectory(false,""));
        newGroup.setOnClickListener(v->loadDirectory(true,""));
    }

    private void applyConversationFilter(){
        if(conversationRows==null)return;
        int visible=0,totalUnread=0;
        for(int i=0;i<conversations.length();i++){
            JSONObject c=conversations.optJSONObject(i);
            if(c!=null)totalUnread+=Math.max(0,c.optInt("unread_count",0));
        }
        for(int i=0;i<conversationRows.getChildCount();i++){
            View child=conversationRows.getChildAt(i);
            Object tag=child.getTag();
            if(!(tag instanceof JSONObject))continue;
            JSONObject conversation=(JSONObject)tag;
            boolean match=PrimeNativeChatSearch.matchesConversation(
                    conversation.optString("title",""),
                    conversation.optString("peer_names",""),
                    conversation.optString("last_sender_name",""),
                    conversation.optString("last_message",""),
                    conversation.optString("type",""),
                    conversation.optInt("unread_count",0),
                    conversationSearchText,unreadOnlyFilter);
            child.setVisibility(match?View.VISIBLE:View.GONE);
            if(match)visible++;
        }
        if(conversationNoMatches!=null){
            boolean noRows=conversations.length()>0&&visible==0;
            conversationNoMatches.setVisibility(noRows?View.VISIBLE:View.GONE);
            if(noRows)conversationNoMatches.setText(unreadOnlyFilter
                    ?"No unread conversations right now."
                    :"No conversations match this search. Try another name or keyword.");
        }
        if(unreadFilterButton!=null){
            unreadFilterButton.setText(unreadOnlyFilter?"Show all":"Unread only");
            unreadFilterButton.setTextColor(unreadOnlyFilter?Color.WHITE:NAVY);
            unreadFilterButton.setBackground(surface(unreadOnlyFilter?TEAL:Color.WHITE,
                    unreadOnlyFilter?TEAL:BORDER));
        }
        if(status!=null){
            String suffix=totalUnread==1?" unread message":" unread messages";
            status.setText(conversations.length()+" conversation(s) · "+totalUnread+suffix
                    +(visible<conversations.length()?" · "+visible+" shown":""));
        }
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
            currentReadAt=conversation==null?new JSONObject():conversation.optJSONObject("read_at");
            if(currentReadAt==null)currentReadAt=new JSONObject();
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

    private void showMessageSearchDialog(){
        LinearLayout root=column();
        root.setPadding(dp(8),dp(4),dp(8),dp(4));
        EditText query=new EditText(context);
        query.setSingleLine(true);
        query.setTextSize(12);
        query.setHint("Search text, sender or attachment name…");
        query.setPadding(dp(12),dp(7),dp(12),dp(7));
        query.setBackground(surface(Color.WHITE,BORDER));
        root.addView(query,lp(-1,46));
        TextView hint=label("Searches the "+messages.length()+" messages currently loaded on this phone.",9,MUTED,false);
        hint.setPadding(dp(2),dp(6),dp(2),dp(6));
        root.addView(hint,lp(-1,-2));
        ScrollView resultsScroll=new ScrollView(context);
        configureMessengerScrollBar(resultsScroll);
        LinearLayout results=column();
        results.setPadding(0,dp(3),0,dp(8));
        resultsScroll.addView(results);
        root.addView(resultsScroll,lp(-1,dp(270)));

        AlertDialog dialog=new AlertDialog.Builder(context)
                .setTitle("Find a message")
                .setView(root)
                .setNegativeButton("Close",null)
                .create();
        Runnable refreshResults=()->{
            results.removeAllViews();
            String value=query.getText()==null?"":query.getText().toString().trim();
            if(value.isEmpty()){
                TextView empty=label("Enter a word, employee name or file name to search.",10,MUTED,false);
                empty.setPadding(dp(8),dp(16),dp(8),dp(16));
                results.addView(empty,lp(-1,-2));
                return;
            }
            int matches=0;
            for(int i=messages.length()-1;i>=0;i--){
                JSONObject message=messages.optJSONObject(i);
                if(message==null||!PrimeNativeChatSearch.matchesMessage(
                        message.optString("body",""),
                        message.optString("sender_name",""),
                        message.optString("file_name",""),
                        message.optString("attachment_type",""),
                        message.optString("reply_preview",""),value))continue;
                matches++;
                if(matches>30)continue;
                long messageId=message.optLong("id",0L);
                String sender=message.optString("sender_name",
                        message.optBoolean("is_mine")?"You":"Employee");
                String body=message.optString("body","");
                if("audio".equals(message.optString("attachment_type","")))body="🎙 Voice note";
                else if("file".equals(message.optString("attachment_type","")))
                    body="📎 "+message.optString("file_name","Attachment");
                if(body.trim().isEmpty())body="Message";
                if(body.length()>110)body=body.substring(0,107)+"…";
                Button result=button(sender+"  ·  "+time(message.optString("created_at",""))+"\n"+body,false);
                result.setGravity(Gravity.LEFT|Gravity.CENTER_VERTICAL);
                result.setTextSize(9);
                result.setMaxLines(2);
                LinearLayout.LayoutParams resultLp=lp(-1,54);
                resultLp.bottomMargin=dp(5);
                results.addView(result,resultLp);
                result.setOnClickListener(v->{
                    dialog.dismiss();
                    scrollToMessage(messageId);
                });
            }
            if(matches==0){
                TextView empty=label(hasMoreMessages
                        ?"No match in the loaded messages. Load earlier messages in the chat, then search again."
                        :"No messages match this search.",10,MUTED,false);
                empty.setPadding(dp(8),dp(16),dp(8),dp(16));
                results.addView(empty,lp(-1,-2));
            }else{
                hint.setText("Found "+matches+" match(es) in the loaded history."
                        +(matches>30?" Showing the newest 30.":"")
                        +(hasMoreMessages?" Load earlier messages to extend the search.":""));
            }
        };
        query.addTextChangedListener(new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){refreshResults.run();}
            @Override public void afterTextChanged(Editable s){}
        });
        dialog.show();
        refreshResults.run();
    }

    private void scrollToMessage(long messageId){
        if(messageId<=0||messageScroll==null||messageList==null)return;
        View target=messageList.findViewWithTag("pt-chat-message-"+messageId);
        if(target==null||!(target.getParent() instanceof View)){
            say("That message is no longer in the visible chat history.");
            return;
        }
        View row=(View)target.getParent();
        int scrollY=Math.max(0,row.getTop()+target.getTop()-dp(42));
        messageScroll.post(()->messageScroll.smoothScrollTo(0,scrollY));
    }

    private void renderConversation(){
        String draft=composer==null?"":composer.getText().toString();
        boolean restoreComposerFocus=composer!=null&&composer.hasFocus();
        int draftCursor=composer==null?0:composer.getSelectionStart();
        showConversation=true;removeAllViews();
        LinearLayout header=row();header.setPadding(dp(8),dp(8),dp(8),dp(8));
        header.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xFF0B2937,0xFF145A56,0xFF173C3A}));
        Button back=button("‹ Chats",false);back.setTextColor(Color.WHITE);
        back.setBackground(surface(0xFF245564,0x557FE0D1));header.addView(back,lp(78,42));
        LinearLayout titleBox=column();titleBox.setPadding(dp(9),0,dp(3),0);
        TextView name=label(currentTitle,14,Color.WHITE,true);name.setMaxLines(1);name.setEllipsize(TextUtils.TruncateAt.END);
        StringBuilder sub=new StringBuilder();
        for(int i=0;i<participants.length();i++){JSONObject p=participants.optJSONObject(i);if(p!=null){if(sub.length()>0)sub.append(" · ");sub.append(p.optString("display_name","Employee"));}}
        titleBox.addView(name);titleBox.addView(label(sub.toString(),9,0xFFD0E3DC,false));
        header.addView(titleBox,new LinearLayout.LayoutParams(0,-2,1));
        Button findMessages=button("Find",false);
        findMessages.setTextSize(9);
        findMessages.setContentDescription("Search currently loaded chat messages");
        header.addView(findMessages,lp(48,40));
        findMessages.setOnClickListener(v->showMessageSearchDialog());
        JSONObject me=null;boolean admin=false;
        for(int i=0;i<participants.length();i++){JSONObject p=participants.optJSONObject(i);if(p!=null&&p.optBoolean("is_me"))admin=p.optBoolean("is_admin");}
        if("group".equals(currentType)&&admin){
            Button add=button("+",false);add.setTextColor(Color.WHITE);add.setBackground(surface(0xFF245564,0x557FE0D1));header.addView(add,lp(42,42));add.setOnClickListener(v->loadDirectory(true,currentConversationId));
        }
        if("group".equals(currentType)){
            Button leave=button("Leave",false);leave.setTextColor(Color.WHITE);leave.setBackground(surface(0xFF245564,0x557FE0D1));header.addView(leave,lp(60,42));
            leave.setOnClickListener(v->new AlertDialog.Builder(context).setTitle("Leave group?")
                    .setMessage("You will no longer receive this group's messages.")
                    .setNegativeButton("Cancel",null).setPositiveButton("Leave",(d,w)->{
                        JSONObject body=payload("leave_group");try{body.put("conversation_id",currentConversationId);}catch(Exception ignored){}
                        call("/api/chat","POST",body,(data,error)->{if(error!=null)say(error);else{currentConversationId="";showList();loadConversations();}});
                    }).show());
        }
        addView(header,lp(-1,-2));
        status=label("",9,0xFF9A7040,false);addView(status,lp(-1,26));
        Button older=button("↑  LOAD EARLIER MESSAGES",false);
        older.setVisibility(hasMoreMessages?View.VISIBLE:View.GONE);
        older.setEnabled(!loadingOlderMessages);
        older.setOnClickListener(v->loadOlderMessages());
        addView(older,lp(-1,38));

        messageScroll=new ScrollView(context);messageScroll.setFillViewport(true);
        configureMessengerScrollBar(messageScroll);
        messageScroll.setBackgroundColor(0xFFEDF3EE);messageScroll.setClipToPadding(false);
        messageList=column();messageList.setPadding(dp(10),dp(12),dp(10),dp(16));
        messageList.setBackgroundColor(0xFFEDF3EE);messageScroll.addView(messageList);
        messageScroll.setOnScrollChangeListener((View v,int scrollX,int scrollY,int oldScrollX,int oldScrollY)->{
            if(scrollY<=dp(10)&&oldScrollY>scrollY&&hasMoreMessages&&!loadingOlderMessages){
                messageScroll.post(this::loadOlderMessages);
            }
        });
        for(int i=0;i<messages.length();i++){
            JSONObject m=messages.optJSONObject(i);if(m==null)continue;
            boolean mine=m.optBoolean("is_mine");LinearLayout bubble=column();
            bubble.setPadding(dp(11),dp(8),dp(11),dp(7));
            bubble.setBackground(messageBubbleSurface(mine));bubble.setElevation(dp(2));bubble.setClipToOutline(true);
            String attachmentType=m.optString("attachment_type","");
            bubble.setTag("pt-chat-message-"+m.optLong("id",0L));
            if("group".equals(currentType)&&!mine)bubble.addView(label(m.optString("sender_name","Employee"),9,TEAL,true));
            boolean deleted=!m.isNull("deleted_at")&&!TextUtils.isEmpty(m.optString("deleted_at",""));
            if(!deleted&&m.optLong("reply_to",0)>0){
                TextView quoted=label("↪ "+m.optString("reply_preview","Replied message"),9,TEAL,true);
                quoted.setMaxLines(2);quoted.setPadding(dp(2),dp(1),dp(2),dp(3));bubble.addView(quoted);
            }
            if(deleted){
                TextView deletedText=label("This message was deleted",11,MUTED,false);
                deletedText.setPadding(dp(2),dp(5),dp(2),dp(5));
                deletedText.setContentDescription("Message content and attachments deleted for everyone");
                bubble.addView(deletedText,lp(-1,-2));
            }else if("file".equals(attachmentType)){
                Button file=button("📎 "+m.optString("file_name","Attachment")+" · Preview",false);
                file.setGravity(Gravity.LEFT|Gravity.CENTER_VERTICAL);
                bubble.addView(file,lp(-1,44));
                TextView fileHint=label("Private preview · no Gallery or Downloads copy",8,MUTED,false);
                bubble.addView(fileHint,lp(-1,20));
                long fileId=m.optLong("id",0);
                file.setOnClickListener(v->PrimeNativeChatMedia.openAttachment(context,currentConversationId,fileId,
                        m.optString("file_name","attachment"),m.optString("file_content_type","application/octet-stream")));
            }else if("audio".equals(attachmentType)){
                long voiceId=m.optLong("id",0);
                bubble.addView(PrimeNativeChatMedia.createVoicePlayerView(context,currentConversationId,voiceId,
                        Math.max(1,m.optInt("audio_duration_seconds",0))),lp(-1,-2));
            }else{
                TextView text=label(m.optString("body",""),12,mine?0xFF174B4A:0xFF2D4950,false);
                text.setGravity(Gravity.TOP);text.setMaxWidth(dp(310));text.setMaxLines(16);text.setLineSpacing(dp(2),1.02f);
                if(m.optString("body","").isEmpty()&& !m.isNull("deleted_at"))text.setText("Message deleted");
                bubble.addView(text);
            }
            int seenBy=mine&&!deleted?readCountForMessage(m):0;
            String receipt=seenBy<=0?"":(currentType.equals("group")?" · Seen by "+seenBy:" · Seen");
            TextView stamp=label(time(m.optString("created_at",""))+(mine?" · You":"")+
                    (m.optString("edited_at","").isEmpty()?"":" · edited")+receipt,8,
                    seenBy>0?TEAL:0xFF7D9189,false);
            stamp.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);bubble.addView(stamp);
            JSONObject reactions=deleted?null:m.optJSONObject("reactions");
            if(reactions!=null&&reactions.length()>0){
                LinearLayout reactionRow=row();
                java.util.Iterator<String> keys=reactions.keys();
                while(keys.hasNext()){
                    String emoji=keys.next();JSONArray users=reactions.optJSONArray(emoji);
                    int count=users==null?0:users.length();
                    if(count>0){
                        Button reaction=button(emoji+" "+count,false);
                        reaction.setMinHeight(dp(29));reaction.setTextSize(9);
                        reaction.setOnClickListener(v->reactToMessage(m.optLong("id",0),emoji));
                        reactionRow.addView(reaction,lp(-2,30));
                    }
                }
                if(reactionRow.getChildCount()>0){reactionRow.setPadding(0,dp(3),0,0);bubble.addView(reactionRow);}
            }
            bubble.setOnLongClickListener(v->{showMessageActions(m);return true;});
            LinearLayout line=row();line.setGravity(mine?Gravity.RIGHT:Gravity.LEFT);
            line.setPadding(dp(3),0,dp(3),0);
            LinearLayout.LayoutParams bubbleLp=new LinearLayout.LayoutParams(-2,-2);
            bubbleLp.setMargins(dp(mine?42:3),dp(3),dp(mine?3:42),dp(3));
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
        if(replyToId>0){
            LinearLayout replyBar=row();replyBar.setPadding(dp(10),dp(4),dp(8),dp(4));
            replyBar.setBackground(surface(0xFFEAF3F0,BORDER));
            TextView replyLabel=label("↪ Replying to: "+replyPreview,9,TEAL,true);
            replyLabel.setMaxLines(2);replyBar.addView(replyLabel,new LinearLayout.LayoutParams(0,-2,1));
            Button cancelReply=button("×",false);replyBar.addView(cancelReply,lp(38,32));
            cancelReply.setOnClickListener(v->{replyToId=0L;replyPreview="";renderConversation();});
            addView(replyBar,lp(-1,-2));
        }
        LinearLayout compose=row();compose.setPadding(dp(7),dp(8),dp(7),dp(8));compose.setBackground(surface(0xFFF0F5F1,0xFFDCE8E1));
        Button attach=button("＋",false);attach.setTextColor(TEAL);attach.setBackground(avatarSurface(0xFFE3F0E9));LinearLayout.LayoutParams attachLp=lp(44,44);attachLp.rightMargin=dp(5);compose.addView(attach,attachLp);
        attach.setOnClickListener(v->{
            attach.setEnabled(false);
            PrimeNativeChatMedia.pickAndUpload(context,currentConversationId,(message,error)->post(()->{
                attach.setEnabled(true);
                if(error!=null){say(error);return;}
                say("Attachment sent securely.");
                loadMessages(true,()->loadConversations());
            }));
        });
        Button voice=button("🎙",false);voice.setContentDescription("Record and send voice message");voice.setTextColor(TEAL);voice.setBackground(avatarSurface(0xFFE3F0E9));
        LinearLayout.LayoutParams voiceLp=lp(44,44);voiceLp.rightMargin=dp(4);compose.addView(voice,voiceLp);
        voice.setOnClickListener(v->{
            voice.setEnabled(false);
            PrimeNativeChatVoice.request(context,currentConversationId,(message,error)->post(()->{
                voice.setEnabled(true);
                if(error!=null){if(!"Voice recording cancelled.".equals(error))say(error);return;}
                say("Voice note sent securely.");
                loadMessages(true,()->loadConversations());
            }));
        });
        Button emoji=button("☺",false);
        emoji.setContentDescription("Open emoji and quick sticker picker");
        emoji.setTextColor(TEAL);
        emoji.setBackground(avatarSurface(0xFFE3F0E9));
        LinearLayout.LayoutParams emojiLp=lp(42,44);emojiLp.rightMargin=dp(4);compose.addView(emoji,emojiLp);
        emoji.setOnClickListener(v->showEmojiStickerPicker());
        composer=new EditText(context);composer.setHint("Type your message…");composer.setTextSize(12);
        composer.setTextColor(NAVY);composer.setHintTextColor(MUTED);
        composer.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        composer.setMinLines(1);composer.setMaxLines(4);
        composer.setBackground(composerSurface());composer.setPadding(dp(14),dp(8),dp(14),dp(8));
        composer.setText(draft);
        compose.addView(composer,new LinearLayout.LayoutParams(0,dp(50),1));
        Button send=button("➤",true);send.setBackground(avatarSurface(TEAL));send.setMinWidth(dp(46));LinearLayout.LayoutParams sendLp=lp(46,46);sendLp.leftMargin=dp(5);compose.addView(send,sendLp);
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

    private void setReplyTarget(JSONObject message){
        replyToId=message.optLong("id",0L);
        String attachment=message.optString("attachment_type","");
        replyPreview="file".equals(attachment)?"📎 "+message.optString("file_name","Attachment"):
                "audio".equals(attachment)?"🎙 Voice note":message.optString("body","").replace("\n"," ");
        if(replyPreview.length()>100)replyPreview=replyPreview.substring(0,100)+"…";
        renderConversation();
        if(composer!=null)composer.requestFocus();
    }

    private void reactToMessage(long messageId,String emoji){
        if(messageId<=0)return;
        JSONObject body=payload("react_message");
        try{body.put("conversation_id",currentConversationId);body.put("message_id",messageId);body.put("emoji",emoji);}
        catch(Exception ignored){}
        call("/api/chat","POST",body,(data,error)->{
            if(error!=null)say(error);else loadMessages(false,()->{});
        });
    }

    private void showMessageActions(JSONObject message){
        long messageId=message.optLong("id",0L);
        if(messageId<=0||!message.isNull("deleted_at")&&message.optString("deleted_at","").length()>0){
            // Deleted messages are intentionally not editable or reactable.
            return;
        }
        boolean mine=message.optBoolean("is_mine");
        boolean groupAdmin=false;
        for(int i=0;i<participants.length();i++){
            JSONObject participant=participants.optJSONObject(i);
            if(participant!=null&&participant.optBoolean("is_me"))groupAdmin=participant.optBoolean("is_admin");
        }
        java.util.ArrayList<String> labels=new java.util.ArrayList<>();
        java.util.ArrayList<String> actions=new java.util.ArrayList<>();
        labels.add("↪ Reply");actions.add("reply");
        labels.add("😊 React");actions.add("react");
        if(mine&&TextUtils.isEmpty(message.optString("attachment_type",""))){
            labels.add("✎ Edit message");actions.add("edit");
        }
        if(mine||("group".equals(currentType)&&groupAdmin)){
            labels.add("⌫ Delete message");actions.add("delete");
        }
        String[] options=labels.toArray(new String[0]);
        new AlertDialog.Builder(context).setTitle("Message actions").setItems(options,(dialog,which)->{
            String selected=actions.get(which);
            if("reply".equals(selected)){setReplyTarget(message);return;}
            if("react".equals(selected)){showReactionPicker(messageId);return;}
            if("edit".equals(selected)){editMessage(message);return;}
            if("delete".equals(selected)){confirmDeleteMessage(messageId);return;}
        }).show();
    }

    private void showReactionPicker(long messageId){
        String[] emojis={"👍","❤️","😂","🎉","🔥","😮","🙏","😢","👏","✅"};
        new AlertDialog.Builder(context).setTitle("Choose a reaction")
                .setItems(emojis,(dialog,which)->reactToMessage(messageId,emojis[which])).show();
    }

    private void showEmojiStickerPicker(){
        final String[] items={
                "😀  Smile","😂  Laugh","😊  Happy","😍  Love","😎  Cool","🤔  Thinking",
                "😢  Sad","😮  Surprised","🙏  Thank you","👍  Agree","❤️  Heart","🔥  Excellent",
                "🎉  Congratulations!","👏  Great work!","✅  Done","🤝  Deal","🚀  Let's go!",
                "💪  Keep going!","🤗  Stay positive!","🫡  Respect","☕  Tea break","🌙  Good night"
        };
        new AlertDialog.Builder(context).setTitle("EMOJI & QUICK STICKERS")
                .setItems(items,(dialog,which)->{
                    if(composer==null||which<0||which>=items.length)return;
                    String value=items[which];
                    int split=value.indexOf("  ");
                    String insert=split>0?value.substring(0,split):value;
                    if(which>=12&&split>0)insert=insert+" "+value.substring(split+2).trim();
                    Editable target=composer.getText();
                    int cursor=composer.getSelectionStart();
                    if(cursor<0||cursor>target.length())cursor=target.length();
                    target.insert(cursor,insert);
                    composer.requestFocus();
                }).show();
    }

    private void editMessage(JSONObject message){
        EditText input=new EditText(context);
        input.setText(message.optString("body",""));
        input.setMinLines(2);input.setMaxLines(5);
        input.setPadding(dp(12),dp(9),dp(12),dp(9));
        new AlertDialog.Builder(context).setTitle("Edit your message").setView(input)
                .setNegativeButton("Cancel",null).setPositiveButton("Save",(dialog,which)->{
                    String value=input.getText()==null?"":input.getText().toString().trim();
                    if(value.isEmpty()||value.length()>4000){say("Message must contain 1–4,000 characters.");return;}
                    JSONObject body=payload("edit_message");
                    try{body.put("conversation_id",currentConversationId);body.put("message_id",message.optLong("id",0));body.put("body",value);}
                    catch(Exception ignored){}
                    call("/api/chat","POST",body,(data,error)->{
                        if(error!=null)say(error);else{say("Message updated.");loadMessages(false,()->{});}
                    });
                }).show();
    }

    private void confirmDeleteMessage(long messageId){
        new AlertDialog.Builder(context).setTitle("Delete this message?")
                .setMessage("The message text and its attached voice/file will be removed for everyone. Only a deletion notice will remain in the chat.")
                .setNegativeButton("Cancel",null).setPositiveButton("Delete",(dialog,which)->{
                    JSONObject body=payload("delete_message");
                    try{body.put("conversation_id",currentConversationId);body.put("message_id",messageId);}
                    catch(Exception ignored){}
                    call("/api/chat","POST",body,(data,error)->{
                        if(error!=null)say(error);else{
                            PrimeNativeChatMedia.stopAudioPlayback();
                            say("Message and attachment deleted for everyone.");
                            loadMessages(false,()->loadConversations());
                        }
                    });
                }).show();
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
            if(replyToId>0)body.put("reply_to",replyToId);
        }catch(Exception ignored){}
        call("/api/chat","POST",body,(data,error)->{
            sending=false;
            if(error!=null){say(error);return;}
            if(composer!=null)composer.setText("");
            replyToId=0L;replyPreview="";
            loadMessages(true,()->loadConversations());
        });
    }
}
