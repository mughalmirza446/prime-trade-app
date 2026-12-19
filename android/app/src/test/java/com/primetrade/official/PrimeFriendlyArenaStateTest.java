package com.primetrade.official;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public final class PrimeFriendlyArenaStateTest {
    @Test public void sharedInviteLinkPrefillsTheOfficialWebArena() {
        assertEquals("https://prime-trade-v14.hatchable.site/games.html?invite=AB12CD&game=chess",
                PrimeFriendlyArenaView.buildInvitationUrl("ab12cd", "chess"));
        assertEquals("https://prime-trade-v14.hatchable.site/games.html?invite=XY78ZW&game=checkers",
                PrimeFriendlyArenaView.buildInvitationUrl("xy-78zw", "checkers"));
    }

    @Test public void invalidInviteCodesAreRejectedAndUnknownGamesAreSafe() {
        assertEquals("", PrimeFriendlyArenaView.buildInvitationUrl("ABC12", "chess"));
        assertEquals("https://prime-trade-v14.hatchable.site/games.html?invite=ABC123&game=chess",
                PrimeFriendlyArenaView.buildInvitationUrl("ABC123", "not-a-live-game"));
    }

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

    @Test public void activeArenaBlocksNavigationAwayFromMatchScreen() {
        assertTrue(PrimeFriendlyArenaView.shouldBlockArenaNavigation("game_online", "game", true));
        assertFalse(PrimeFriendlyArenaView.shouldBlockArenaNavigation("game_online", "game_online", true));
        assertFalse(PrimeFriendlyArenaView.shouldBlockArenaNavigation("game_online", "game", false));
    }

    @Test public void activeArenaReusesSameBoardInsteadOfRecreatingIt() {
        assertTrue(PrimeFriendlyArenaView.shouldReuseArenaView("game_online", "game_online", true));
        assertFalse(PrimeFriendlyArenaView.shouldReuseArenaView("game_online", "game_online", false));
        assertFalse(PrimeFriendlyArenaView.shouldReuseArenaView("game", "game_online", true));
    }

    @Test public void activePollingUsesStableIntervalAndBacksOffOnFailure() {
        assertTrue(PrimeFriendlyArenaView.nextPollIntervalMs(0L) >= 1400L);
        assertTrue(PrimeFriendlyArenaView.nextPollIntervalMs(5000L) >= 1400L);
        assertTrue(PrimeFriendlyArenaView.nextPollBackoffMs(1600L) >= 2500L);
        assertTrue(PrimeFriendlyArenaView.nextPollBackoffMs(9000L) <= 12000L);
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

    @Test public void quickAndRankedMatchesExplainWhenAiJoins() {
        assertEquals("PRIME TRADE AI READY · Your Quick Match is ready.",
                PrimeFriendlyArenaView.matchmakingReadyMessage("quick", true));
        assertEquals("PRIME TRADE AI READY · Your Ranked Match is ready.",
                PrimeFriendlyArenaView.matchmakingReadyMessage("ranked", true));
        assertEquals("OPPONENT FOUND · Quick Match is ready.",
                PrimeFriendlyArenaView.matchmakingReadyMessage("quick", false));
    }

    @Test public void waitingMessagePromisesHumanFirstAndBoundedAiFallback() {
        String message = PrimeFriendlyArenaView.matchmakingWaitingMessage();
        assertTrue(message.contains("Live players are checked first"));
        assertTrue(message.contains("10 seconds"));
        assertTrue(message.contains("PRIME TRADE AI joins automatically"));
    }
}
