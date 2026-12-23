package com.primetrade.official;

import org.json.JSONObject;

import java.text.Normalizer;
import java.util.Locale;

/** Small, local-only search helpers for the native employee Messenger. */
final class PrimeNativeChatSearch {
    private PrimeNativeChatSearch() {}

    static boolean matchesConversation(JSONObject conversation,String query,boolean unreadOnly){
        if(conversation==null)return false;
        if(unreadOnly&&conversation.optInt("unread_count",0)<=0)return false;
        return contains(query,
                conversation.optString("title",""),
                conversation.optString("peer_names",""),
                conversation.optString("last_sender_name",""),
                conversation.optString("last_message",""),
                conversation.optString("type",""));
    }

    static boolean matchesMessage(JSONObject message,String query){
        if(message==null)return false;
        return contains(query,
                message.optString("body",""),
                message.optString("sender_name",""),
                message.optString("file_name",""),
                message.optString("attachment_type",""),
                message.optString("reply_preview",""));
    }

    private static boolean contains(String query,String... values){
        String needle=normalize(query);
        if(needle.isEmpty())return true;
        for(String value:values){
            if(normalize(value).contains(needle))return true;
        }
        return false;
    }

    private static String normalize(String value){
        if(value==null)return "";
        return Normalizer.normalize(value,Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT).trim();
    }
}
