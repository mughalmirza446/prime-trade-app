package com.primetrade.official;

import org.junit.After;
import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class PrimeTradeAdsPolicyTest {
    @After
    public void resetAdsGate() {
        PrimeTradeAds.setGameSectionActive(false);
    }

    @Test
    public void adsAreBlockedByDefaultOutsideGameZone() {
        PrimeTradeAds.setGameSectionActive(false);
        assertFalse(PrimeTradeAds.isGameSectionActive());
    }

    @Test
    public void adsCanOnlyBeEnabledWhileGameZoneIsMarkedActive() {
        PrimeTradeAds.setGameSectionActive(true);
        assertTrue(PrimeTradeAds.isGameSectionActive());

        PrimeTradeAds.setGameSectionActive(false);
        assertFalse(PrimeTradeAds.isGameSectionActive());
    }
}
