package com.primetrade.official;

import java.text.Normalizer;
import java.util.Locale;

/** Local-only, platform-independent search helpers for the native employee Messenger. */
final class PrimeNativeChatSearch {
    private PrimeNativeChatSearch() {}

    static boolean matchesConversation(String title,String peerNames,String lastSender,
            String lastMessage,String type,int unreadCount,String query,boolean unreadOnly){
        if(unreadOnly&&unreadCount<=0)return false;
        return contains(query,title,peerNames,lastSender,lastMessage,type);
    }

    static boolean matchesMessage(String body,String senderName,String fileName,
            String attachmentType,String replyPreview,String query){
        return contains(query,body,senderName,fileName,attachmentType,replyPreview);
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
