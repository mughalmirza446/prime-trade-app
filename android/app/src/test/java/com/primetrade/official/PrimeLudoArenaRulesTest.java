package com.primetrade.official;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class PrimeLudoArenaRulesTest {
    @Test
    public void supportsTwoThreeAndFourPlayerTablesOnly(){
        assertTrue(PrimeLudoArenaRules.supportsPlayerCount(2));
        assertTrue(PrimeLudoArenaRules.supportsPlayerCount(3));
        assertTrue(PrimeLudoArenaRules.supportsPlayerCount(4));
        assertFalse(PrimeLudoArenaRules.supportsPlayerCount(1));
        assertFalse(PrimeLudoArenaRules.supportsPlayerCount(5));
    }

    @Test
    public void calculatesSeatsRemainingForEveryArenaSize(){
        assertEquals(1,PrimeLudoArenaRules.seatsRemaining(1,2));
        assertEquals(1,PrimeLudoArenaRules.seatsRemaining(2,3));
        assertEquals(1,PrimeLudoArenaRules.seatsRemaining(3,4));
        assertEquals(0,PrimeLudoArenaRules.seatsRemaining(4,4));
    }

    @Test
    public void onlyTheHostCanStartAfterTheSelectedTableIsFull(){
        assertFalse(PrimeLudoArenaRules.canHostStart(false,true,0,1,2));
        assertTrue(PrimeLudoArenaRules.canHostStart(false,true,0,2,2));
        assertTrue(PrimeLudoArenaRules.canHostStart(false,true,0,3,3));
        assertTrue(PrimeLudoArenaRules.canHostStart(false,true,0,4,4));
        assertFalse(PrimeLudoArenaRules.canHostStart(false,true,1,2,2));
        assertFalse(PrimeLudoArenaRules.canHostStart(false,false,0,2,2));
        assertFalse(PrimeLudoArenaRules.canHostStart(true,true,0,2,2));
    }
}
