package com.primetrade.official;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public final class PrimeGamePerformanceProfileTest {
    private static final long MIB = 1024L * 1024L;
    private static final long GIB = 1024L * MIB;

    @Test
    public void classifiesEntryAndPremiumMemoryDevices() {
        assertEquals(PrimeGamePerformanceProfile.LOW,
                PrimeGamePerformanceProfile.tierFor(GIB, false, 256L * MIB));
        assertEquals(PrimeGamePerformanceProfile.LOW,
                PrimeGamePerformanceProfile.tierFor(2L * GIB, false, 256L * MIB));
        assertEquals(PrimeGamePerformanceProfile.BALANCED,
                PrimeGamePerformanceProfile.tierFor(4L * GIB, false, 256L * MIB));
        assertEquals(PrimeGamePerformanceProfile.HIGH,
                PrimeGamePerformanceProfile.tierFor(8L * GIB, false, 512L * MIB));
    }

    @Test
    public void usesAdaptiveAmbientRefreshBudgets() {
        assertEquals(66L, PrimeGamePerformanceProfile.ambientFrameIntervalMsForTier(PrimeGamePerformanceProfile.LOW));
        assertEquals(33L, PrimeGamePerformanceProfile.ambientFrameIntervalMsForTier(PrimeGamePerformanceProfile.BALANCED));
        assertEquals(16L, PrimeGamePerformanceProfile.ambientFrameIntervalMsForTier(PrimeGamePerformanceProfile.HIGH));
    }

    @Test
    public void mapsPremiumAnimationToTheActualDisplayRefreshRate() {
        assertEquals(33L, PrimeGamePerformanceProfile.animationFrameIntervalMsForTier(
                PrimeGamePerformanceProfile.LOW, 120f));
        assertEquals(16L, PrimeGamePerformanceProfile.animationFrameIntervalMsForTier(
                PrimeGamePerformanceProfile.BALANCED, 120f));
        assertEquals(16L, PrimeGamePerformanceProfile.animationFrameIntervalMsForTier(
                PrimeGamePerformanceProfile.HIGH, 60f));
        assertEquals(11L, PrimeGamePerformanceProfile.animationFrameIntervalMsForTier(
                PrimeGamePerformanceProfile.HIGH, 90f));
        assertEquals(8L, PrimeGamePerformanceProfile.animationFrameIntervalMsForTier(
                PrimeGamePerformanceProfile.HIGH, 120f));
        assertEquals(8L, PrimeGamePerformanceProfile.animationFrameIntervalMsForTier(
                PrimeGamePerformanceProfile.HIGH, 144f));
        assertEquals(16L, PrimeGamePerformanceProfile.animationFrameIntervalMsForTier(
                PrimeGamePerformanceProfile.HIGH, Float.NaN));
    }

    @Test
    public void scalesArcadeSceneDetailWithTheDeviceTier() {
        assertEquals(12, PrimeArcadeCanvas.backdropStarCountForTier(PrimeGamePerformanceProfile.LOW));
        assertEquals(32, PrimeArcadeCanvas.backdropStarCountForTier(PrimeGamePerformanceProfile.BALANCED));
        assertEquals(64, PrimeArcadeCanvas.backdropStarCountForTier(PrimeGamePerformanceProfile.HIGH));
        assertEquals(5, PrimeArcadeCanvas.perspectiveVerticalLineCountForTier(PrimeGamePerformanceProfile.LOW));
        assertEquals(12, PrimeArcadeCanvas.perspectiveVerticalLineCountForTier(PrimeGamePerformanceProfile.HIGH));
        assertEquals(3, PrimeArcadeCanvas.perspectiveHorizontalLineCountForTier(PrimeGamePerformanceProfile.LOW));
        assertEquals(8, PrimeArcadeCanvas.perspectiveHorizontalLineCountForTier(PrimeGamePerformanceProfile.HIGH));
        assertEquals(8, PrimeArcadeCanvas.inlayGrainCountForTier(PrimeGamePerformanceProfile.HIGH));
    }

    @Test
    public void detectsLowRamFlagAndLargePremiumDevices() {
        assertEquals(PrimeGamePerformanceProfile.LOW,
                PrimeGamePerformanceProfile.tierFor(8L * GIB, true, 512L * MIB));
        assertEquals(PrimeGamePerformanceProfile.HIGH,
                PrimeGamePerformanceProfile.tierFor(6L * GIB, false, 512L * MIB));
    }

    @Test
    public void keepsMoveAnimationResponsiveAcrossDeviceTiers() {
        long[] ram = {GIB, 2L * GIB, 4L * GIB, 8L * GIB};
        for (long bytes : ram) {
            int tier = PrimeGamePerformanceProfile.tierFor(bytes, false, 512L * MIB);
            assertTrue(tier >= PrimeGamePerformanceProfile.LOW);
            assertTrue(PrimeGamePerformanceProfile.allowsAmbient(null));
            long expectedAmbient = tier == PrimeGamePerformanceProfile.LOW ? 66L
                    : tier == PrimeGamePerformanceProfile.BALANCED ? 33L : 16L;
            long expectedAnimation = tier == PrimeGamePerformanceProfile.LOW ? 33L : 16L;
            assertEquals(expectedAmbient, PrimeGamePerformanceProfile.ambientFrameIntervalMsForTier(tier));
            assertEquals(expectedAnimation,
                    PrimeGamePerformanceProfile.animationFrameIntervalMsForTier(tier, 60f));
            assertEquals(16L, PrimeGamePerformanceProfile.animationFrameIntervalMs(null));
            assertEquals(390L, PrimeGamePerformanceProfile.moveAnimationDurationMs(null, 390L));
        }
    }
}
