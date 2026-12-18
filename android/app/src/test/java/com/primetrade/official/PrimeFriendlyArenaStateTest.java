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
}
