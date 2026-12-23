package com.primetrade.official;

import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class PrimeNativeChatSearchTest {
    @Test
    public void conversationSearchMatchesEmployeeAndRecentPreview() throws Exception{
        JSONObject conversation=new JSONObject()
                .put("type","direct")
                .put("peer_names","Ayesha Khan")
                .put("last_sender_name","Ayesha")
                .put("last_message","Invoice approved yesterday")
                .put("unread_count",2);

        assertTrue(PrimeNativeChatSearch.matchesConversation(conversation,"AYESHA",false));
        assertTrue(PrimeNativeChatSearch.matchesConversation(conversation,"invoice",false));
        assertTrue(PrimeNativeChatSearch.matchesConversation(conversation,"invoice",true));
        assertFalse(PrimeNativeChatSearch.matchesConversation(conversation,"missing",false));
    }

    @Test
    public void unreadFilterExcludesReadConversations() throws Exception{
        JSONObject conversation=new JSONObject()
                .put("type","group")
                .put("title","Warehouse Team")
                .put("unread_count",0);

        assertTrue(PrimeNativeChatSearch.matchesConversation(conversation,"warehouse",false));
        assertFalse(PrimeNativeChatSearch.matchesConversation(conversation,"warehouse",true));
    }

    @Test
    public void messageSearchMatchesTextSenderAndAttachmentNameCaseInsensitively() throws Exception{
        JSONObject textMessage=new JSONObject()
                .put("body","Payment received in full")
                .put("sender_name","Imran Nadeem");
        JSONObject fileMessage=new JSONObject()
                .put("attachment_type","file")
                .put("file_name","December-Invoice.PDF");

        assertTrue(PrimeNativeChatSearch.matchesMessage(textMessage,"PAYMENT"));
        assertTrue(PrimeNativeChatSearch.matchesMessage(textMessage,"imran"));
        assertTrue(PrimeNativeChatSearch.matchesMessage(fileMessage,"invoice.pdf"));
        assertFalse(PrimeNativeChatSearch.matchesMessage(fileMessage,"contract.docx"));
    }

    @Test
    public void blankSearchMatchesAllNonNullRows() throws Exception{
        assertTrue(PrimeNativeChatSearch.matchesMessage(new JSONObject(),"  "));
        assertFalse(PrimeNativeChatSearch.matchesMessage(null,""));
        assertTrue(PrimeNativeChatSearch.matchesConversation(new JSONObject(),"",false));
    }
}
