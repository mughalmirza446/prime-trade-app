package com.primetrade.official;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class PrimeCoreRuntimeUnitTest {
    @Test
    public void lowTierIsRecommendedForSmallCpuOrLowMemory() {
        assertEquals("LOW",PrimeCoreRuntimeUnit.recommendedTier(2,8192L,4096L));
        assertEquals("LOW",PrimeCoreRuntimeUnit.recommendedTier(8,8192L,300L));
        assertEquals("LOW",PrimeCoreRuntimeUnit.recommendedTier(8,2048L,2048L));
    }

    @Test
    public void balancedTierCoversMidRangeDevices() {
        assertEquals("BALANCED",PrimeCoreRuntimeUnit.recommendedTier(4,6144L,2048L));
        assertEquals("BALANCED",PrimeCoreRuntimeUnit.recommendedTier(6,6144L,800L));
    }

    @Test
    public void highAndUltraRequireBothCpuAndMemoryHeadroom() {
        assertEquals("HIGH",PrimeCoreRuntimeUnit.recommendedTier(6,6144L,1200L));
        assertEquals("ULTRA",PrimeCoreRuntimeUnit.recommendedTier(8,8192L,2048L));
        assertEquals("HIGH",PrimeCoreRuntimeUnit.recommendedTier(6,8192L,3000L));
    }
}
