package com.primetrade.official;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class PrimeNativeChatSearchTest {
    @Test
    public void conversationSearchMatchesEmployeeAndRecentPreview(){
        assertTrue(PrimeNativeChatSearch.matchesConversation(
                "","Ayesha Khan","Ayesha","Invoice approved yesterday","direct",2,"AYESHA",false));
        assertTrue(PrimeNativeChatSearch.matchesConversation(
                "","Ayesha Khan","Ayesha","Invoice approved yesterday","direct",2,"invoice",false));
        assertTrue(PrimeNativeChatSearch.matchesConversation(
                "","Ayesha Khan","Ayesha","Invoice approved yesterday","direct",2,"invoice",true));
        assertFalse(PrimeNativeChatSearch.matchesConversation(
                "","Ayesha Khan","Ayesha","Invoice approved yesterday","direct",2,"missing",false));
    }

    @Test
    public void unreadFilterExcludesReadConversations(){
        assertTrue(PrimeNativeChatSearch.matchesConversation(
                "Warehouse Team","","","Latest stock count","group",1,"warehouse",true));
        assertFalse(PrimeNativeChatSearch.matchesConversation(
                "Warehouse Team","","","Latest stock count","group",0,"warehouse",true));
        assertTrue(PrimeNativeChatSearch.matchesConversation(
                "Warehouse Team","","","Latest stock count","group",0,"warehouse",false));
    }

    @Test
    public void messageSearchMatchesTextSenderAndAttachmentNameCaseInsensitively(){
        assertTrue(PrimeNativeChatSearch.matchesMessage(
                "Payment received in full","Imran Nadeem","","","", "PAYMENT"));
        assertTrue(PrimeNativeChatSearch.matchesMessage(
                "Payment received in full","Imran Nadeem","","","", "imran"));
        assertTrue(PrimeNativeChatSearch.matchesMessage(
                "","Employee","December-Invoice.PDF","file","", "invoice.pdf"));
        assertFalse(PrimeNativeChatSearch.matchesMessage(
                "","Employee","December-Invoice.PDF","file","", "contract.docx"));
    }

    @Test
    public void blankSearchMatchesAllRowsWithoutCallingAndroidJson(){
        assertTrue(PrimeNativeChatSearch.matchesMessage("","","","","","  "));
        assertTrue(PrimeNativeChatSearch.matchesConversation("","","","","",0,"",false));
    }
}
