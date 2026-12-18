package com.primetrade.official;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public final class PrimeFriendlyArenaStateTest {
    @Test public void waitingRoomCannotBeExitedWithoutCancellation() {
        assertTrue(PrimeFriendlyArenaView.shouldProtectExit("waiting", false));
    }

    @Test public void activeMatchCannotBeExitedWithoutCancellation() {
        assertTrue(PrimeFriendlyArenaView.shouldProtectExit("active", false));
    }

    @Test public void recoveryInProgressProtectsUnknownServerState() {
        assertTrue(PrimeFriendlyArenaView.shouldProtectExit("", true));
    }

    @Test public void completedOrCancelledMatchCanBeExited() {
        assertFalse(PrimeFriendlyArenaView.shouldProtectExit("completed", false));
        assertFalse(PrimeFriendlyArenaView.shouldProtectExit("cancelled", false));
    }

    @Test public void idleArenaCanBeExited() {
        assertFalse(PrimeFriendlyArenaView.shouldProtectExit("", false));
    }

    @Test public void waitingQuickMatchRetriesWhenOnlineAndThrottleHasElapsed() {
        assertTrue(PrimeFriendlyArenaView.shouldRetryMatchmaking(
                true, true, true, false, false, 12000L, 5000L));
    }

    @Test public void matchmakingRetryIsBlockedWhenOfflineOrBusy() {
        assertFalse(PrimeFriendlyArenaView.shouldRetryMatchmaking(
                true, true, false, false, false, 12000L, 1000L));
        assertFalse(PrimeFriendlyArenaView.shouldRetryMatchmaking(
                true, true, true, true, false, 12000L, 1000L));
        assertFalse(PrimeFriendlyArenaView.shouldRetryMatchmaking(
                true, true, true, false, true, 12000L, 1000L));
    }

    @Test public void matchmakingRetryIsThrottled() {
        assertFalse(PrimeFriendlyArenaView.shouldRetryMatchmaking(
                true, true, true, false, false, 6000L, 1000L));
    }

    @Test public void activeMatchNeverRunsQueueRetry() {
        assertFalse(PrimeFriendlyArenaView.shouldRetryMatchmaking(
                false, true, true, false, false, 12000L, 1000L));
    }
}
