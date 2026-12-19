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
        assertEquals(40L, PrimeGamePerformanceProfile.ambientFrameIntervalMsForTier(PrimeGamePerformanceProfile.BALANCED));
        assertEquals(33L, PrimeGamePerformanceProfile.ambientFrameIntervalMsForTier(PrimeGamePerformanceProfile.HIGH));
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
                    : tier == PrimeGamePerformanceProfile.BALANCED ? 40L : 33L;
            assertEquals(expectedAmbient, PrimeGamePerformanceProfile.ambientFrameIntervalMsForTier(tier));
            assertEquals(16L, PrimeGamePerformanceProfile.animationFrameIntervalMs(null));
            assertEquals(390L, PrimeGamePerformanceProfile.moveAnimationDurationMs(null, 390L));
        }
    }
}
