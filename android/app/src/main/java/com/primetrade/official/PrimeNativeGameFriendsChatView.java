package com.primetrade.official;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Locale;
import java.util.UUID;

/**
 * Game Zone Friends Chat is a separate social domain from the employee Messenger.
 * It exposes only private player tags, accepted friends, requests and participant-only DMs.
 */
final class PrimeNativeGameFriendsChatView extends LinearLayout {
    private static final String API = "/api/game-zone-social-chat";

    private final Context context;
    private final NativeWorkspaceView.RemoteAction remote;
    private final LinearLayout content;
    private final Handler handler = new Handler(android.os.Looper.getMainLooper());
    private final Runnable poll = new Runnable() {
        @Override public void run() {
            if (!attached || selectedConversation.isEmpty()) return;
            loadMessages(true);
            handler.postDelayed(this, 18000L);
        }
    };

    private JSONObject bootstrap = new JSONObject();
    private JSONArray friends = new JSONArray();
    private JSONArray incoming = new JSONArray();
    private JSONArray outgoing = new JSONArray();
    private JSONArray conversations = new JSONArray();
    private String selectedTab = "friends";
    private String selectedConversation = "";
    private JSONObject selectedPeer = new JSONObject();
    private EditText messageInput;
    private TextView status;
    private boolean attached;

    PrimeNativeGameFriendsChatView(Context context, NativeWorkspaceView.RemoteAction remote) {
        super(context);
        if (remote == null) throw new IllegalArgumentException("The secure Game Zone social service is unavailable.");
        this.context = context;
        this.remote = remote;
        setOrientation(VERTICAL);
        setPadding(dp(3), dp(3), dp(3), dp(12));

        LinearLayout hero = new LinearLayout(context);
        hero.setOrientation(VERTICAL);
        hero.setPadding(dp(16), dp(15), dp(16), dp(15));
        hero.setBackground(rounded(0xFF0B273A, 17, 0xFF4C9A91));
        TextView kicker = text("PRIME TRADE  /  GAME ZONE SOCIAL", 8, 0xFF9ADFD0, true);
        kicker.setLetterSpacing(.13f);
        hero.addView(kicker);
        TextView title = text("FRIENDS CHAT", 22, Color.WHITE, true);
        LayoutParams titleLp = new LayoutParams(-1, -2);
        titleLp.topMargin = dp(5);
        hero.addView(title, titleLp);
        TextView subtitle = text("Gaming friends only · Private one-to-one messages · No business directory access", 9, 0xFFD2E5E8, false);
        LayoutParams subLp = new LayoutParams(-1, -2);
        subLp.topMargin = dp(5);
        hero.addView(subtitle, subLp);
        addView(hero, new LayoutParams(-1, -2));

        LinearLayout tagCard = panel();
        tagCard.setOrientation(VERTICAL);
        TextView tagCaption = text("YOUR PRIVATE GAMING PLAYER TAG", 8, 0xFF668292, true);
        tagCard.addView(tagCaption);
        TextView tag = text("Loading your Player Tag…", 17, 0xFF143B54, true);
        tag.setLetterSpacing(.12f);
        tag.setTag("player_tag");
        LayoutParams tagLp = new LayoutParams(-1, -2);
        tagLp.topMargin = dp(5);
        tagCard.addView(tag, tagLp);
        LinearLayout tagActions = new LinearLayout(context);
        tagActions.setOrientation(HORIZONTAL);
        Button copy = button("COPY TAG", true);
        Button find = button("FIND A FRIEND", false);
        tagActions.addView(copy, new LayoutParams(0, dp(42), 1));
        LayoutParams findLp = new LayoutParams(0, dp(42), 1);
        findLp.leftMargin = dp(7);
        tagActions.addView(find, findLp);
        LayoutParams actionsLp = new LayoutParams(-1, -2);
        actionsLp.topMargin = dp(10);
        tagCard.addView(tagActions, actionsLp);
        copy.setOnClickListener(v -> copyPlayerTag(tag.getText().toString()));
        find.setOnClickListener(v -> findFriendDialog());
        LayoutParams tagCardLp = new LayoutParams(-1, -2);
        tagCardLp.topMargin = dp(10);
        addView(tagCard, tagCardLp);

        LinearLayout privacyRow = new LinearLayout(context);
        privacyRow.setGravity(Gravity.CENTER_VERTICAL);
        privacyRow.setPadding(dp(11), dp(9), dp(11), dp(9));
        privacyRow.setBackground(rounded(0xFFE8F3F2, 11, 0xFFC9DEDA));
        TextView privacyText = text("DISCOVERY OFF BY DEFAULT", 8, 0xFF386E69, true);
        privacyRow.addView(privacyText, new LayoutParams(0, -2, 1));
        Button privacy = button("PRIVACY", false);
        privacyRow.addView(privacy, new LayoutParams(dp(94), dp(37)));
        LayoutParams privacyLp = new LayoutParams(-1, -2);
        privacyLp.topMargin = dp(8);
        addView(privacyRow, privacyLp);
        privacy.setOnClickListener(v -> privacyDialog());
        Button refreshFriends = button("REFRESH FRIENDS & REQUESTS", false);
        LayoutParams refreshFriendsLp = new LayoutParams(-1, dp(37));
        refreshFriendsLp.topMargin = dp(7);
        addView(refreshFriends, refreshFriendsLp);
        refreshFriends.setOnClickListener(v -> loadBootstrap());

        status = text("Connecting to the secure Game Zone Friends service…", 9, 0xFF617989, false);
        status.setPadding(dp(4), dp(8), dp(4), dp(6));
        addView(status);

        LinearLayout tabs = new LinearLayout(context);
        tabs.setOrientation(HORIZONTAL);
        tabs.setPadding(dp(4), dp(4), dp(4), dp(4));
        tabs.setBackground(rounded(0xFFEAF0F4, 12, 0xFFD7E2E9));
        Button friendsTab = button("FRIENDS", true);
        Button requestsTab = button("REQUESTS", false);
        Button chatsTab = button("CHATS", false);
        tabs.addView(friendsTab, new LayoutParams(0, dp(41), 1));
        LayoutParams requestLp = new LayoutParams(0, dp(41), 1);
        requestLp.leftMargin = dp(5);
        tabs.addView(requestsTab, requestLp);
        LayoutParams chatsLp = new LayoutParams(0, dp(41), 1);
        chatsLp.leftMargin = dp(5);
        tabs.addView(chatsTab, chatsLp);
        LayoutParams tabsLp = new LayoutParams(-1, -2);
        tabsLp.topMargin = dp(8);
        addView(tabs, tabsLp);
        friendsTab.setOnClickListener(v -> showTab("friends"));
        requestsTab.setOnClickListener(v -> showTab("requests"));
        chatsTab.setOnClickListener(v -> showTab("chats"));

        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(false);
        scroll.setVerticalScrollBarEnabled(true);
        content = new LinearLayout(context);
        content.setOrientation(VERTICAL);
        content.setPadding(0, dp(8), 0, dp(8));
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        LayoutParams scrollLp = new LayoutParams(-1, 0, 1);
        scrollLp.topMargin = dp(3);
        addView(scroll, scrollLp);

        loadBootstrap();
    }

    private void loadBootstrap() {
        remote.request(API + "?action=bootstrap", "GET", null, (data, error) -> {
            if (error != null || data == null) {
                setStatus("Friends Chat could not load · " + shortText(error), true);
                return;
            }
            bootstrap = data;
            friends = array(data, "friends");
            incoming = array(data, "incoming_requests");
            outgoing = array(data, "outgoing_requests");
            conversations = array(data, "conversations");
            JSONObject profile = data.optJSONObject("profile");
            TextView tag = findTagView();
            if (tag != null && profile != null) tag.setText(profile.optString("player_tag", "PTG-••••••••"));
            JSONObject p = profile == null ? new JSONObject() : profile;
            setStatus("PRIVATE PLAYER ID · " + (p.optBoolean("discoverable", false) ? "DISCOVERABLE" : "HIDDEN")
                    + " · " + (p.optBoolean("allow_friend_requests", false) ? "REQUESTS ON" : "REQUESTS OFF"), false);
            renderTab();
        });
    }

    private TextView findTagView() {
        LinearLayout root = (LinearLayout) getChildAt(1);
        if (root == null) return null;
        for (int i = 0; i < root.getChildCount(); i++) {
            View child = root.getChildAt(i);
            if (child instanceof TextView && "player_tag".equals(child.getTag())) return (TextView) child;
        }
        return null;
    }

    private void showTab(String tab) {
        selectedTab = tab;
        selectedConversation = "";
        renderTab();
    }

    private void renderTab() {
        content.removeAllViews();
        if (!selectedConversation.isEmpty()) {
            renderConversation();
            return;
        }
        if ("requests".equals(selectedTab)) renderRequests();
        else if ("chats".equals(selectedTab)) renderConversations();
        else renderFriends();
    }

    private void renderFriends() {
        content.addView(text("ACCEPTED GAMING FRIENDS", 9, 0xFF236C68, true));
        if (friends.length() == 0) {
            empty("No gaming friends yet. Share your Player Tag or send a request using a friend's exact tag.");
        }
        for (int i = 0; i < friends.length(); i++) {
            JSONObject friend = friends.optJSONObject(i);
            if (friend == null) continue;
            final String tag = friend.optString("player_tag", "");
            LinearLayout row = personCard(friend.optString("display_name", "Player"), tag);
            LinearLayout actions = new LinearLayout(context);
            actions.setOrientation(HORIZONTAL);
            Button chat = button("CHAT", true);
            Button more = button("⋯", false);
            actions.addView(chat, new LayoutParams(0, dp(39), 1));
            LayoutParams moreLp = new LayoutParams(dp(52), dp(39));
            moreLp.leftMargin = dp(5);
            actions.addView(more, moreLp);
            LayoutParams actionLp = new LayoutParams(-1, -2);
            actionLp.topMargin = dp(7);
            row.addView(actions, actionLp);
            chat.setOnClickListener(v -> openChatForTag(tag));
            more.setOnClickListener(v -> friendActions(tag, friend.optString("display_name", "Player")));
            content.addView(row, new LayoutParams(-1, -2));
        }
        Button blocked = button("MANAGE BLOCKED PLAYERS", false);
        LayoutParams blockedLp = new LayoutParams(-1, dp(42));
        blockedLp.topMargin = dp(8);
        content.addView(blocked, blockedLp);
        blocked.setOnClickListener(v -> showBlocked());
    }

    private void renderRequests() {
        content.addView(text("INCOMING FRIEND REQUESTS", 9, 0xFF236C68, true));
        if (incoming.length() == 0) empty("There are no incoming friend requests.");
        for (int i = 0; i < incoming.length(); i++) {
            JSONObject request = incoming.optJSONObject(i);
            if (request == null) continue;
            final String id = request.optString("request_id", "");
            LinearLayout card = personCard(request.optString("display_name", "Player"), request.optString("player_tag", ""));
            LinearLayout actions = new LinearLayout(context);
            actions.setOrientation(HORIZONTAL);
            Button accept = button("ACCEPT", true);
            Button decline = button("DECLINE", false);
            actions.addView(accept, new LayoutParams(0, dp(39), 1));
            LayoutParams declineLp = new LayoutParams(0, dp(39), 1);
            declineLp.leftMargin = dp(6);
            actions.addView(decline, declineLp);
            LayoutParams lp = new LayoutParams(-1, -2);
            lp.topMargin = dp(7);
            card.addView(actions, lp);
            content.addView(card, new LayoutParams(-1, -2));
            accept.setOnClickListener(v -> respondRequest(id, "accept"));
            decline.setOnClickListener(v -> respondRequest(id, "decline"));
        }
        TextView outgoingTitle = text("OUTGOING REQUESTS", 9, 0xFF236C68, true);
        LayoutParams titleLp = new LayoutParams(-1, -2);
        titleLp.topMargin = dp(14);
        content.addView(outgoingTitle, titleLp);
        if (outgoing.length() == 0) empty("You have not sent any pending friend requests.");
        for (int i = 0; i < outgoing.length(); i++) {
            JSONObject request = outgoing.optJSONObject(i);
            if (request == null) continue;
            final String id = request.optString("request_id", "");
            LinearLayout card = personCard(request.optString("display_name", "Player"), request.optString("player_tag", ""));
            Button cancel = button("CANCEL REQUEST", false);
            LayoutParams lp = new LayoutParams(-1, dp(38));
            lp.topMargin = dp(6);
            card.addView(cancel, lp);
            content.addView(card, new LayoutParams(-1, -2));
            cancel.setOnClickListener(v -> post("cancel_request", json("request_id", id), "Request cancelled.", this::loadBootstrap));
        }
    }

    private void renderConversations() {
        content.addView(text("YOUR PRIVATE FRIEND CHATS", 9, 0xFF236C68, true));
        if (conversations.length() == 0) empty("Private chats appear here after a friend request has been accepted.");
        for (int i = 0; i < conversations.length(); i++) {
            JSONObject conversation = conversations.optJSONObject(i);
            if (conversation == null) continue;
            String tag = conversation.optString("player_tag", "");
            LinearLayout card = personCard(conversation.optString("display_name", "Player"), tag);
            String preview = conversation.optString("last_message", "");
            TextView last = text(preview.isEmpty() ? "Start your private conversation" : preview, 9, 0xFF627989, false);
            last.setMaxLines(2);
            LayoutParams lastLp = new LayoutParams(-1, -2);
            lastLp.topMargin = dp(4);
            card.addView(last, lastLp);
            if (conversation.optInt("unread_count", 0) > 0) {
                TextView unread = text("UNREAD · " + conversation.optInt("unread_count"), 8, 0xFF177B63, true);
                LayoutParams unreadLp = new LayoutParams(-1, -2);
                unreadLp.topMargin = dp(5);
                card.addView(unread, unreadLp);
            }
            card.setOnClickListener(v -> openConversation(conversation, true));
            content.addView(card, new LayoutParams(-1, -2));
        }
    }

    private void renderConversation() {
        TextView back = text("‹  BACK TO FRIEND CHATS", 9, 0xFF187269, true);
        back.setPadding(dp(5), dp(4), dp(5), dp(8));
        back.setOnClickListener(v -> { selectedConversation = ""; renderTab(); });
        content.addView(back);
        content.addView(text(selectedPeer.optString("display_name", "Gaming Friend") + "  ·  " +
                selectedPeer.optString("player_tag", ""), 11, 0xFF173F57, true));
        LinearLayout bubbles = new LinearLayout(context);
        bubbles.setOrientation(VERTICAL);
        JSONArray rows = lastMessages();
        for (int i = 0; i < rows.length(); i++) {
            JSONObject message = rows.optJSONObject(i);
            if (message == null) continue;
            boolean mine = message.optBoolean("is_mine");
            LinearLayout bubble = new LinearLayout(context);
            bubble.setOrientation(VERTICAL);
            bubble.setPadding(dp(10), dp(8), dp(10), dp(8));
            bubble.setBackground(rounded(mine ? 0xFFDDF2E8 : 0xFFEAF0F4, 12, mine ? 0xFFB9DACB : 0xFFD5E1E9));
            TextView body = text(message.optString("body", ""), 11, 0xFF1D3D52, false);
            bubble.addView(body);
            LinearLayout.LayoutParams bubbleLp = new LinearLayout.LayoutParams(-2, -2);
            bubbleLp.width = (int) (getResources().getDisplayMetrics().widthPixels * .74f);
            bubbleLp.gravity = mine ? Gravity.END : Gravity.START;
            bubbleLp.topMargin = dp(5);
            bubbles.addView(bubble, bubbleLp);
        }
        LinearLayout.LayoutParams bubbleListLp = new LayoutParams(-1, -2);
        bubbleListLp.topMargin = dp(8);
        content.addView(bubbles, bubbleListLp);

        messageInput = new EditText(context);
        messageInput.setSingleLine(false);
        messageInput.setMinLines(1);
        messageInput.setMaxLines(4);
        messageInput.setTextSize(12);
        messageInput.setHint("Write a private message…");
        messageInput.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(4000)});
        messageInput.setBackground(rounded(0xFFF7FAFB, 10, 0xFFD6E2E9));
        LayoutParams inputLp = new LayoutParams(-1, -2);
        inputLp.topMargin = dp(10);
        content.addView(messageInput, inputLp);
        Button send = button("SEND MESSAGE", true);
        LayoutParams sendLp = new LayoutParams(-1, dp(43));
        sendLp.topMargin = dp(7);
        content.addView(send, sendLp);
        send.setOnClickListener(v -> sendMessage());
        Button report = button("REPORT OR BLOCK THIS PLAYER", false);
        LayoutParams reportLp = new LayoutParams(-1, dp(39));
        reportLp.topMargin = dp(7);
        content.addView(report, reportLp);
        report.setOnClickListener(v -> friendActions(selectedPeer.optString("player_tag", ""),
                selectedPeer.optString("display_name", "Gaming Friend")));
    }

    private JSONArray loadedMessages = new JSONArray();
    private JSONArray lastMessages() { return loadedMessages; }

    private void openChatForTag(String tag) {
        for (int i = 0; i < conversations.length(); i++) {
            JSONObject item = conversations.optJSONObject(i);
            if (item != null && tag.equals(item.optString("player_tag", ""))) {
                openConversation(item, true);
                return;
            }
        }
        Toast.makeText(context, "Refresh your chats if this friend's conversation is not listed yet.", Toast.LENGTH_LONG).show();
        showTab("chats");
    }

    private void openConversation(JSONObject conversation, boolean load) {
        selectedConversation = conversation.optString("conversation_id", "");
        selectedPeer = new JSONObject();
        try {
            selectedPeer.put("player_tag", conversation.optString("player_tag", ""));
            selectedPeer.put("display_name", conversation.optString("display_name", "Gaming Friend"));
        } catch (JSONException ignored) { }
        loadedMessages = new JSONArray();
        selectedTab = "chats";
        renderTab();
        if (load) loadMessages(true);
        handler.removeCallbacks(poll);
        handler.postDelayed(poll, 18000L);
    }

    private void loadMessages(boolean rebuild) {
        if (selectedConversation.isEmpty()) return;
        remote.request(API + "?action=messages&conversation_id=" + android.net.Uri.encode(selectedConversation),
                "GET", null, (data, error) -> {
            if (!attached && !isShown()) return;
            if (error != null || data == null) {
                setStatus("Private messages could not refresh · " + shortText(error), true);
                return;
            }
            loadedMessages = array(data, "messages");
            if (rebuild && !selectedConversation.isEmpty()) renderConversation();
            post("mark_read", json("conversation_id", selectedConversation), null, null);
        });
    }

    private void sendMessage() {
        if (selectedConversation.isEmpty() || messageInput == null) return;
        String message = messageInput.getText().toString().trim();
        if (message.isEmpty()) return;
        JSONObject body = new JSONObject();
        try {
            body.put("conversation_id", selectedConversation);
            body.put("body", message);
            body.put("client_message_id", UUID.randomUUID().toString().replace("-", ""));
        } catch (JSONException ignored) { }
        messageInput.setEnabled(false);
        Button source = (Button) content.getChildAt(content.getChildCount() - 2);
        source.setEnabled(false);
        remote.request(API, "POST", withAction("send_message", body), (data, error) -> {
            messageInput = null;
            if (error != null || data == null) {
                setStatus("Message was not sent · " + shortText(error), true);
                renderTab();
                return;
            }
            loadMessages(true);
            refreshBootstrapWithoutLeavingChat();
        });
    }

    private void refreshBootstrapWithoutLeavingChat() {
        remote.request(API + "?action=bootstrap", "GET", null, (data, error) -> {
            if (error != null || data == null) return;
            bootstrap = data;
            friends = array(data, "friends");
            incoming = array(data, "incoming_requests");
            outgoing = array(data, "outgoing_requests");
            conversations = array(data, "conversations");
        });
    }

    private void findFriendDialog() {
        EditText tag = new EditText(context);
        tag.setSingleLine(true);
        tag.setHint("PTG-XXXXXXXX");
        tag.setTextSize(15);
        tag.setLetterSpacing(.12f);
        new AlertDialog.Builder(context)
                .setTitle("FIND A GAME ZONE FRIEND")
                .setMessage("Enter the exact Gaming Player Tag shared by your friend. No email or employee directory is searched.")
                .setView(tag)
                .setNegativeButton("CANCEL", null)
                .setPositiveButton("SEARCH", (dialog, which) -> lookupPlayer(tag.getText().toString().trim().toUpperCase(Locale.ROOT)))
                .show();
    }

    private void lookupPlayer(String tag) {
        if (!tag.matches("PTG-[A-HJ-NP-Z2-9]{8}")) {
            Toast.makeText(context, "Enter a complete PTG Player Tag.", Toast.LENGTH_LONG).show();
            return;
        }
        remote.request(API + "?action=lookup&player_tag=" + android.net.Uri.encode(tag), "GET", null, (data, error) -> {
            if (error != null || data == null) {
                Toast.makeText(context, "This player is unavailable for friend requests.", Toast.LENGTH_LONG).show();
                return;
            }
            JSONObject peer = data.optJSONObject("player");
            if (peer == null) return;
            if (data.optBoolean("already_friends")) {
                Toast.makeText(context, "You are already connected as gaming friends.", Toast.LENGTH_LONG).show();
                return;
            }
            new AlertDialog.Builder(context)
                    .setTitle(peer.optString("display_name", "Gaming Player"))
                    .setMessage(peer.optString("player_tag", "") + "\nSend a private gaming friend request?")
                    .setNegativeButton("CANCEL", null)
                    .setPositiveButton("SEND REQUEST", (d, w) ->
                            post("send_request", json("player_tag", tag), "Friend request sent.", this::loadBootstrap))
                    .show();
        });
    }

    private void privacyDialog() {
        JSONObject p = bootstrap.optJSONObject("profile");
        if (p == null) p = new JSONObject();
        CheckBox discoverable = new CheckBox(context);
        discoverable.setText("Allow exact Player Tag lookup");
        discoverable.setChecked(p.optBoolean("discoverable", false));
        CheckBox requests = new CheckBox(context);
        requests.setText("Allow incoming friend requests");
        requests.setChecked(p.optBoolean("allow_friend_requests", false));
        CheckBox presence = new CheckBox(context);
        presence.setText("Allow optional online presence in future social screens");
        presence.setChecked(p.optBoolean("presence_opt_in", false));
        LinearLayout form = new LinearLayout(context);
        form.setOrientation(VERTICAL);
        form.setPadding(dp(16), dp(8), dp(16), dp(4));
        form.addView(discoverable);
        form.addView(requests);
        form.addView(presence);
        TextView note = text("All three options start OFF. Your employee profile, email, branch and business role are never shown in Gaming Friends search.", 9, 0xFF607787, false);
        note.setPadding(0, dp(8), 0, 0);
        form.addView(note);
        new AlertDialog.Builder(context)
                .setTitle("FRIENDS PRIVACY")
                .setView(form)
                .setNegativeButton("CANCEL", null)
                .setPositiveButton("SAVE PRIVACY", (dialog, which) -> {
                    JSONObject body = new JSONObject();
                    try {
                        body.put("discoverable", discoverable.isChecked());
                        body.put("allow_friend_requests", requests.isChecked());
                        body.put("presence_opt_in", presence.isChecked());
                    } catch (JSONException ignored) { }
                    post("update_privacy", body, "Your Friends Chat privacy settings were saved.", this::loadBootstrap);
                })
                .show();
    }

    private void showBlocked() {
        remote.request(API + "?action=blocked", "GET", null, (data, error) -> {
            if (error != null || data == null) {
                Toast.makeText(context, "Blocked players could not load.", Toast.LENGTH_LONG).show();
                return;
            }
            JSONArray blocked = array(data, "blocked_players");
            if (blocked.length() == 0) {
                new AlertDialog.Builder(context).setTitle("BLOCKED PLAYERS").setMessage("You have not blocked any player.")
                        .setPositiveButton("CLOSE", null).show();
                return;
            }
            String[] labels = new String[blocked.length()];
            for (int i = 0; i < blocked.length(); i++) {
                JSONObject p = blocked.optJSONObject(i);
                labels[i] = (p == null ? "Player" : p.optString("display_name", "Player")) +
                        " · " + (p == null ? "" : p.optString("player_tag", ""));
            }
            new AlertDialog.Builder(context).setTitle("SELECT A PLAYER TO UNBLOCK").setItems(labels, (dialog, which) -> {
                JSONObject p = blocked.optJSONObject(which);
                if (p != null) post("unblock", json("player_tag", p.optString("player_tag", "")),
                        "The player was unblocked.", this::loadBootstrap);
            }).setNegativeButton("CLOSE", null).show();
        });
    }

    private void friendActions(String tag, String name) {
        String[] actions = {"Open private chat", "Remove friend", "Block player", "Report player"};
        new AlertDialog.Builder(context).setTitle(name).setItems(actions, (dialog, which) -> {
            if (which == 0) openChatForTag(tag);
            if (which == 1) confirmAction("Remove this friend?", "Their access to this private chat will end.", "remove_friend", tag);
            if (which == 2) confirmAction("Block this player?", "Friendship and private chat access will be closed. They cannot send you new requests.", "block", tag);
            if (which == 3) reportDialog(tag);
        }).setNegativeButton("CLOSE", null).show();
    }

    private void confirmAction(String title, String message, String action, String tag) {
        new AlertDialog.Builder(context).setTitle(title).setMessage(message)
                .setNegativeButton("CANCEL", null)
                .setPositiveButton("CONFIRM", (dialog, which) -> post(action, json("player_tag", tag),
                        "Your privacy action was saved.", this::loadBootstrap)).show();
    }

    private void reportDialog(String tag) {
        String[] choices = {"Harassment", "Spam", "Impersonation", "Inappropriate content", "Other"};
        String[] codes = {"harassment", "spam", "impersonation", "inappropriate", "other"};
        new AlertDialog.Builder(context).setTitle("REPORT GAMING PLAYER").setItems(choices, (dialog, which) ->
                post("report", json("player_tag", tag, "reason_code", codes[which]),
                        "Your report has been sent for review.", this::loadBootstrap)).setNegativeButton("CANCEL", null).show();
    }

    private void respondRequest(String id, String choice) {
        String result = "accept".equals(choice) ? "accepted" : "declined";
        post("respond_request", json("request_id", id, "choice", choice),
                "Friend request " + result + ".", this::loadBootstrap);
    }

    private void post(String action, JSONObject fields, String success, Runnable after) {
        remote.request(API, "POST", withAction(action, fields), (data, error) -> {
            if (error != null || data == null) {
                setStatus("Friends Chat action failed · " + shortText(error), true);
                return;
            }
            if (success != null) setStatus(success, false);
            if (after != null) after.run();
        });
    }

    private JSONObject withAction(String action, JSONObject source) {
        JSONObject result = source == null ? new JSONObject() : source;
        try { result.put("action", action); } catch (JSONException ignored) { }
        return result;
    }

    private JSONObject json(String... values) {
        JSONObject result = new JSONObject();
        try {
            for (int i = 0; i + 1 < values.length; i += 2) result.put(values[i], values[i + 1]);
        } catch (JSONException ignored) { }
        return result;
    }

    private JSONArray array(JSONObject object, String key) {
        JSONArray result = object == null ? null : object.optJSONArray(key);
        return result == null ? new JSONArray() : result;
    }

    private LinearLayout personCard(String name, String tag) {
        LinearLayout card = panel();
        TextView title = text(name, 12, 0xFF183F55, true);
        card.addView(title);
        TextView identifier = text(tag, 8, 0xFF6E8794, true);
        identifier.setLetterSpacing(.08f);
        LayoutParams lp = new LayoutParams(-1, -2);
        lp.topMargin = dp(3);
        card.addView(identifier, lp);
        return card;
    }

    private LinearLayout panel() {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(VERTICAL);
        card.setPadding(dp(12), dp(11), dp(12), dp(12));
        card.setBackground(rounded(Color.WHITE, 13, 0xFFDCE6EB));
        LayoutParams lp = new LayoutParams(-1, -2);
        lp.bottomMargin = dp(8);
        card.setLayoutParams(lp);
        return card;
    }

    private void empty(String message) {
        TextView view = text(message, 10, 0xFF78909C, false);
        view.setPadding(dp(12), dp(19), dp(12), dp(19));
        view.setGravity(Gravity.CENTER);
        view.setBackground(rounded(0xFFF4F8FA, 12, 0xFFDCE7EC));
        LayoutParams lp = new LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        content.addView(view, lp);
    }

    private void copyPlayerTag(String value) {
        if (value == null || !value.startsWith("PTG-")) return;
        ClipboardManager manager = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (manager != null) {
            manager.setPrimaryClip(ClipData.newPlainText("PRIME TRADE Gaming Player Tag", value));
            Toast.makeText(context, "Your private Player Tag was copied.", Toast.LENGTH_SHORT).show();
        }
    }

    private void setStatus(String message, boolean error) {
        if (status == null) return;
        status.setText(message == null ? "" : message);
        status.setTextColor(error ? 0xFFB24F46 : 0xFF617989);
    }

    private TextView text(String value, float size, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(value == null ? "" : value);
        view.setTextColor(color);
        view.setTextSize(size);
        if (bold) view.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    private Button button(String title, boolean primary) {
        Button view = new Button(context);
        view.setText(title);
        view.setTextSize(8);
        view.setAllCaps(false);
        view.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        view.setTextColor(primary ? 0xFF12364B : 0xFF315B6B);
        view.setBackground(rounded(primary ? 0xFFFFD98E : 0xFFEAF2F6, 10,
                primary ? 0xFFE7C17D : 0xFFD4E2E9));
        return view;
    }

    private GradientDrawable rounded(int color, int radius, int border) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        if (border != 0) drawable.setStroke(dp(1), border);
        return drawable;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private String shortText(String value) {
        String text = String.valueOf(value == null ? "" : value).replace('\n', ' ').trim();
        return text.length() > 100 ? text.substring(0, 100) + "…" : text;
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        if (!selectedConversation.isEmpty()) handler.postDelayed(poll, 18000L);
    }

    @Override protected void onDetachedFromWindow() {
        attached = false;
        handler.removeCallbacks(poll);
        super.onDetachedFromWindow();
    }
}
