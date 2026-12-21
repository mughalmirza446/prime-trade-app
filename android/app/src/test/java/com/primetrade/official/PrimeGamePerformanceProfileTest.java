package com.primetrade.official;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public final class PrimeGamePerformanceProfileTest {
    private static final long MIB = 1024L * 1024L;
    private static final long GIB = 1024L * MIB;

    @Test
    public void classifiesEntryBalancedHighUltraAndMaxDevices() {
        assertEquals(PrimeGamePerformanceProfile.LOW,
                PrimeGamePerformanceProfile.tierFor(GIB, false, 256L * MIB));
        assertEquals(PrimeGamePerformanceProfile.LOW,
                PrimeGamePerformanceProfile.tierFor(2L * GIB, false, 512L * MIB));
        assertEquals(PrimeGamePerformanceProfile.BALANCED,
                PrimeGamePerformanceProfile.tierFor(4L * GIB, false, 512L * MIB));
        assertEquals(PrimeGamePerformanceProfile.HIGH,
                PrimeGamePerformanceProfile.tierFor(6L * GIB, false, 512L * MIB));
        assertEquals(PrimeGamePerformanceProfile.ULTRA,
                PrimeGamePerformanceProfile.tierFor(8L * GIB, false, 512L * MIB));
        assertEquals(PrimeGamePerformanceProfile.MAX,
                PrimeGamePerformanceProfile.tierFor(12L * GIB, false, 768L * MIB));
    }

    @Test
    public void neverAssignsPremiumProfilesWhenMemoryInformationIsMissing() {
        assertEquals(PrimeGamePerformanceProfile.HIGH,
                PrimeGamePerformanceProfile.tierFor(0L, false, 1024L * MIB));
        assertEquals(PrimeGamePerformanceProfile.ULTRA,
                PrimeGamePerformanceProfile.tierFor(10L * GIB, false, 768L * MIB));
    }

    @Test
    public void lowRamFlagAlwaysWinsOverLargeReportedMemory() {
        assertEquals(PrimeGamePerformanceProfile.LOW,
                PrimeGamePerformanceProfile.tierFor(16L * GIB, true, 1024L * MIB));
    }

    @Test
    public void usesFiveAdaptiveAmbientRefreshBudgets() {
        assertEquals(66L, PrimeGamePerformanceProfile.ambientFrameIntervalMsForTier(PrimeGamePerformanceProfile.LOW));
        assertEquals(40L, PrimeGamePerformanceProfile.ambientFrameIntervalMsForTier(PrimeGamePerformanceProfile.BALANCED));
        assertEquals(33L, PrimeGamePerformanceProfile.ambientFrameIntervalMsForTier(PrimeGamePerformanceProfile.HIGH));
        assertEquals(24L, PrimeGamePerformanceProfile.ambientFrameIntervalMsForTier(PrimeGamePerformanceProfile.ULTRA));
        assertEquals(16L, PrimeGamePerformanceProfile.ambientFrameIntervalMsForTier(PrimeGamePerformanceProfile.MAX));
    }

    @Test
    public void exposesAccurateNamesForEveryAdaptiveGraphicsTier() {
        assertEquals("LOW POWER", PrimeGamePerformanceProfile.labelForTier(PrimeGamePerformanceProfile.LOW));
        assertEquals("BALANCED", PrimeGamePerformanceProfile.labelForTier(PrimeGamePerformanceProfile.BALANCED));
        assertEquals("HIGH", PrimeGamePerformanceProfile.labelForTier(PrimeGamePerformanceProfile.HIGH));
        assertEquals("ULTRA", PrimeGamePerformanceProfile.labelForTier(PrimeGamePerformanceProfile.ULTRA));
        assertEquals("MAX", PrimeGamePerformanceProfile.labelForTier(PrimeGamePerformanceProfile.MAX));
    }

    @Test
    public void scalesTouchDepthWithoutChangingGameRules() {
        assertEquals(3.5f, PrimeGamePerformanceProfile.maximumTiltDegreesForTier(PrimeGamePerformanceProfile.LOW), 0.001f);
        assertEquals(8.0f, PrimeGamePerformanceProfile.maximumTiltDegreesForTier(PrimeGamePerformanceProfile.HIGH), 0.001f);
        assertEquals(10.0f, PrimeGamePerformanceProfile.maximumTiltDegreesForTier(PrimeGamePerformanceProfile.ULTRA), 0.001f);
        assertEquals(12.0f, PrimeGamePerformanceProfile.maximumTiltDegreesForTier(PrimeGamePerformanceProfile.MAX), 0.001f);
        assertEquals(7.0f, PrimeGamePerformanceProfile.maximumParallaxDpForTier(PrimeGamePerformanceProfile.MAX), 0.001f);
        assertEquals(16L, PrimeGamePerformanceProfile.animationFrameIntervalMs(null));
        assertEquals(390L, PrimeGamePerformanceProfile.moveAnimationDurationMs(null, 390L));
        assertTrue(PrimeGamePerformanceProfile.allowsAmbient(null));
    }
    @Test
    public void autoGraphicsStepsDownOnlyAfterSustainedSlowFrameWindows() {
        assertEquals(PrimeGamePerformanceProfile.HIGH,
                PrimeGamePerformanceProfile.adaptiveCapFor(PrimeGamePerformanceProfile.HIGH,
                        PrimeGamePerformanceProfile.HIGH, 18, 1, 0));
        assertEquals(PrimeGamePerformanceProfile.BALANCED,
                PrimeGamePerformanceProfile.adaptiveCapFor(PrimeGamePerformanceProfile.HIGH,
                        PrimeGamePerformanceProfile.HIGH, 18, 2, 0));
        assertEquals(PrimeGamePerformanceProfile.LOW,
                PrimeGamePerformanceProfile.adaptiveCapFor(PrimeGamePerformanceProfile.HIGH,
                        PrimeGamePerformanceProfile.BALANCED, 18, 2, 0));
        assertEquals(PrimeGamePerformanceProfile.LOW,
                PrimeGamePerformanceProfile.adaptiveCapFor(PrimeGamePerformanceProfile.HIGH,
                        PrimeGamePerformanceProfile.LOW, 18, 3, 0));
    }

    @Test
    public void autoGraphicsRestoresQualityGraduallyAndNeverExceedsDeviceBudget() {
        assertEquals(PrimeGamePerformanceProfile.BALANCED,
                PrimeGamePerformanceProfile.adaptiveCapFor(PrimeGamePerformanceProfile.HIGH,
                        PrimeGamePerformanceProfile.BALANCED, 58, 0, 3));
        assertEquals(PrimeGamePerformanceProfile.HIGH,
                PrimeGamePerformanceProfile.adaptiveCapFor(PrimeGamePerformanceProfile.HIGH,
                        PrimeGamePerformanceProfile.BALANCED, 58, 0, 4));
        assertEquals(PrimeGamePerformanceProfile.BALANCED,
                PrimeGamePerformanceProfile.adaptiveCapFor(PrimeGamePerformanceProfile.BALANCED,
                        PrimeGamePerformanceProfile.LOW, 58, 0, 4));
    }

    @Test
    public void autoGraphicsKeepsTierStableForBorderlineOrUnverifiedFrames() {
        assertEquals(PrimeGamePerformanceProfile.ULTRA,
                PrimeGamePerformanceProfile.adaptiveCapFor(PrimeGamePerformanceProfile.ULTRA,
                        PrimeGamePerformanceProfile.ULTRA, 38, 0, 0));
        assertEquals(PrimeGamePerformanceProfile.HIGH,
                PrimeGamePerformanceProfile.adaptiveCapFor(PrimeGamePerformanceProfile.HIGH,
                        PrimeGamePerformanceProfile.HIGH, 0, 1, 0));
    }

}
