package com.primetrade.official;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PrimeDailyGoalMathTest {
    @Test public void zeroOrInvalidTargetDoesNotInventProgress() {
        assertEquals(0, PrimeDailyGoalMath.percentage(80, 0));
        assertEquals(0d, PrimeDailyGoalMath.remaining(80, 0), .0001);
        assertFalse(PrimeDailyGoalMath.achieved(80, 0));
    }

    @Test public void progressIsRoundedAndClamped() {
        assertEquals(50, PrimeDailyGoalMath.percentage(50, 100));
        assertEquals(100, PrimeDailyGoalMath.percentage(150, 100));
        assertEquals(0, PrimeDailyGoalMath.percentage(-10, 100));
    }

    @Test public void remainingNeverBecomesNegative() {
        assertEquals(35d, PrimeDailyGoalMath.remaining(65, 100), .0001);
        assertEquals(0d, PrimeDailyGoalMath.remaining(110, 100), .0001);
    }

    @Test public void targetCompletionRequiresPositiveTarget() {
        assertTrue(PrimeDailyGoalMath.achieved(100, 100));
        assertTrue(PrimeDailyGoalMath.achieved(120, 100));
        assertFalse(PrimeDailyGoalMath.achieved(99.99, 100));
        assertFalse(PrimeDailyGoalMath.achieved(0, 0));
    }
}
