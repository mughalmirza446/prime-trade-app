package com.primetrade.official;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PrimeSportsAimTest {
    @Test
    public void straightPotUsesCorrectGhostBallContactPoint() {
        PrimeSportsGamesView.AimSolution aim =
                PrimeSportsGamesView.calculateAimGeometry(100f, 100f,
                        300f, 100f, 500f, 100f, 11f);

        assertNotNull(aim);
        assertEquals(278f, aim.ghostX, 0.01f);
        assertEquals(100f, aim.ghostY, 0.01f);
        assertEquals(178f, aim.cueDistance, 0.01f);
        assertEquals(200f, aim.objectDistance, 0.01f);
        assertEquals(0f, aim.cutAngleDegrees, 0.01f);
        assertEquals(0f, aim.angle, 0.001f);
        assertTrue(aim.approachForward);
    }

    @Test
    public void angledPotKeepsTheGhostBallExactlyTwoRadiiBehindTarget() {
        PrimeSportsGamesView.AimSolution aim =
                PrimeSportsGamesView.calculateAimGeometry(100f, 200f,
                        300f, 200f, 500f, 100f, 11f);

        assertNotNull(aim);
        float dx = 300f - aim.ghostX;
        float dy = 200f - aim.ghostY;
        assertEquals(22f, (float)Math.hypot(dx, dy), 0.02f);
        assertTrue(aim.objectDistance > 0f);
        assertTrue(aim.cueDistance > 0f);
        assertTrue(aim.cutAngleDegrees > 0f);
        assertTrue(aim.cutAngleDegrees < 90f);
    }

    @Test
    public void recommendedPowerIncreasesWithShotDistanceAndStaysBounded() {
        PrimeSportsGamesView.AimSolution shortShot =
                PrimeSportsGamesView.calculateAimGeometry(100f, 100f,
                        180f, 100f, 280f, 100f, 11f);
        PrimeSportsGamesView.AimSolution longShot =
                PrimeSportsGamesView.calculateAimGeometry(100f, 100f,
                        420f, 100f, 780f, 100f, 11f);

        assertNotNull(shortShot);
        assertNotNull(longShot);
        assertTrue(longShot.recommendedPower > shortShot.recommendedPower);
        assertTrue(shortShot.recommendedPower >= .30f);
        assertTrue(longShot.recommendedPower <= .72f);
    }

    @Test
    public void impossibleZeroLengthPocketPathIsRejected() {
        assertEquals(null, PrimeSportsGamesView.calculateAimGeometry(
                100f, 100f, 300f, 100f, 300f, 100f, 11f));
    }
}
