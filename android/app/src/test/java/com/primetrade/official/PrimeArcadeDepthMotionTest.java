package com.primetrade.official;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public final class PrimeArcadeDepthMotionTest {
    @Test public void mapsFingerPositionToPerspectiveTilt() {
        assertEquals(8f, PrimeArcadeDepthMotion.rotationYForX(0f, 100f, 8f), .001f);
        assertEquals(-8f, PrimeArcadeDepthMotion.rotationYForX(100f, 100f, 8f), .001f);
        assertEquals(0f, PrimeArcadeDepthMotion.rotationYForX(50f, 100f, 8f), .001f);
        assertEquals(8f, PrimeArcadeDepthMotion.rotationXForY(0f, 100f, 8f), .001f);
        assertEquals(-8f, PrimeArcadeDepthMotion.rotationXForY(100f, 100f, 8f), .001f);
    }

    @Test public void limitsTiltAndParallaxToTheConfiguredBudget() {
        assertEquals(4f, PrimeArcadeDepthMotion.rotationYForX(1000f, 100f, 4f), .001f);
        assertEquals(-4f, PrimeArcadeDepthMotion.rotationXForY(1000f, 100f, 4f), .001f);
        assertEquals(5f, PrimeArcadeDepthMotion.parallaxForPosition(1000f, 100f, 5f), .001f);
        assertEquals(-5f, PrimeArcadeDepthMotion.parallaxForPosition(-1000f, 100f, 5f), .001f);
    }

    @Test public void handlesInvalidAndZeroSizeViewportsSafely() {
        assertEquals(0f, PrimeArcadeDepthMotion.rotationXForY(10f, 0f, 8f), .001f);
        assertEquals(0f, PrimeArcadeDepthMotion.rotationYForX(Float.NaN, 100f, 8f), .001f);
        assertEquals(0f, PrimeArcadeDepthMotion.parallaxForPosition(10f, Float.NaN, 5f), .001f);
    }
}
